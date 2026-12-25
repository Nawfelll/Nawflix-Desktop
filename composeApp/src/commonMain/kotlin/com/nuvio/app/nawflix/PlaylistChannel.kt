package com.nuvio.app.nawflix

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile

/** What the channel puts on next. */
data class ChannelPick(
    val title: PlaylistItem,
    val meta: MetaDetails,
    val videoId: String,
    val season: Int?,
    val episode: Int?,
    val episodeName: String?,
    val thumbnail: String?,
    /** A title the playlist did not hold, played in discovery mode. */
    val discovery: Boolean = false,
) {
    val episodeKey: String
        get() = if (episode == null) PlaylistDraw.MOVIE_KEY else PlaylistDraw.episodeKey(season, episode)
}

/**
 * Plays a playlist like a TV channel, one episode after another, until the user leaves. The series is always
 * random. Its episode is random too, or the next one of that series when the channel plays in order.
 * It keeps its own history: the regular watch progress of a series is never touched. In order, it shares with
 * the page of the series the episode that comes next ([SeriesPlaces]).
 */
object PlaylistChannel {
    private class Session(val playlistId: String, val inOrder: Boolean) {
        @Volatile var pick: ChannelPick? = null
        @Volatile var recorded = false
        @Volatile var failures = 0
        @Volatile var sinceDiscovery = 0

        /** Episodes given up for this session only: they could not play, or were left with nothing else to show. */
        @Volatile private var passed: Map<String, Set<String>> = emptyMap()

        fun pass(pick: ChannelPick) {
            passed = passed + (pick.title.key to passedOf(pick.title.key) + pick.episodeKey)
        }

        fun passedOf(titleKey: String): Set<String> = passed[titleKey].orEmpty()
    }

    private const val META_TIMEOUT_MS = 15_000L
    private const val MAX_FAILURES = 5
    private const val DISCOVERY_EVERY = 4

    /** Replaced by tests. */
    internal var readExtras: suspend (String) -> List<MetaPreview> = { PlaylistExtras.suggest(it) }

    @Volatile
    private var session: Session? = null

    /** Replaced by tests. */
    internal var readMeta: suspend (PlaylistItem) -> MetaDetails? = { MetaDetailsRepository.fetch(it.type, it.id) }

    /** Set by the app: opens what comes next. True when the current pick could not be played. */
    @Volatile
    var onAdvance: ((failed: Boolean) -> Unit)? = null

    val active: Boolean get() = session != null

    fun advance(failed: Boolean = false) {
        onAdvance?.invoke(failed)
    }

    fun isShowingVideo(videoId: String?): Boolean = videoId != null && session?.pick?.videoId == videoId

    /** True when the channel is showing this title now. */
    fun isShowing(parentMetaId: String?, season: Int?, episode: Int?): Boolean {
        val pick = session?.pick ?: return false
        return parentMetaId != null && pick.meta.id == parentMetaId && pick.season == season && pick.episode == episode
    }

    /** Starts the channel. Null when nothing in the playlist can be played, or when it was stopped meanwhile. */
    suspend fun start(playlistId: String, inOrder: Boolean = false): ChannelPick? {
        val started = Session(playlistId, inOrder)
        session = started
        return draw(started)
    }

    suspend fun next(): ChannelPick? = session?.let { draw(it) }

    /** The last pick could not be played. Null once too many in a row failed. */
    suspend fun nextAfterFailure(): ChannelPick? {
        val current = session ?: return null
        current.failures++
        current.pick?.let(current::pass)
        return if (current.failures >= MAX_FAILURES) null else draw(current)
    }

    /** The current pick was watched far enough to count: it will come back less often. */
    fun onWatched() {
        val current = session ?: return
        val pick = current.pick ?: return
        if (current.recorded) return
        current.recorded = true
        // A discovery watched to the end stays in the playlist.
        if (pick.discovery && PlaylistRepository.playlists.value.titlesOf(current.playlistId).none { it.key == pick.title.key }) {
            PlaylistRepository.toggle(current.playlistId, pick.title)
        }
        PlaylistRepository.recordWatched(pick.title.key, pick.episodeKey, WatchProgressClock.nowEpochMs())
        if (current.inOrder && pick.episode != null) moveOn(pick)
    }

    /**
     * The user does not want this one. In order it is passed for good and the series goes on after it; a film, or an
     * episode at random, comes back less often, as if watched. Leaving with [advance] alone changes nothing.
     */
    fun onZapped() {
        val current = session ?: return
        val pick = current.pick ?: return
        if (current.recorded) return
        if (pick.discovery) PlaylistExtras.refuse(pick.title.key)
        else if (current.inOrder && pick.episode != null) moveOn(pick)
        else PlaylistRepository.recordWatched(pick.title.key, pick.episodeKey, WatchProgressClock.nowEpochMs())
    }

    private fun moveOn(pick: ChannelPick) = SeriesPlaces.moveTo(pick.title.type, pick.meta.id, pick.episodeKey)

    /** The current pick really plays, so earlier failures no longer matter. */
    fun onPlaying() {
        session?.failures = 0
    }

    fun stop() {
        session = null
    }

    private suspend fun draw(current: Session): ChannelPick? = withContext(Dispatchers.Default) {
        PlaylistRepository.ensureLoaded()
        val history = PlaylistRepository.history()
        val now = WatchProgressClock.nowEpochMs()
        val last = current.pick
        // The film that was just on is left out unless nothing else plays. In order, so is a series the user
        // left before the end of its episode: it comes back later.
        val asideKey = last?.takeIf { it.episode == null || (current.inOrder && !current.recorded) }?.title?.key
        val (aside, others) = PlaylistRepository.playlists.value.titlesOf(current.playlistId).partition { it.key == asideKey }
        val discovery = PlaylistRepository.playlists.value.any { it.id == current.playlistId && it.discovery }
        if (discovery && current.sinceDiscovery >= DISCOVERY_EVERY) {
            val found = discover(current)
            if (session !== current) return@withContext null
            if (found != null) {
                current.sinceDiscovery = 0
                current.recorded = false
                current.pick = found
                return@withContext found
            }
        }
        for (titles in listOf(others, aside)) {
            if (titles === aside && last != null && !current.recorded) current.pass(last)
            val candidates = titles.toMutableList()
            while (candidates.isNotEmpty()) {
                val title = PlaylistDraw.title(candidates, history, now) ?: break
                val pick = meta(title)?.let { pickFrom(current, title, it, history[title.key].orEmpty(), now) }
                if (session !== current) return@withContext null
                if (pick != null) {
                    current.sinceDiscovery++
                    current.recorded = false
                    current.pick = pick
                    return@withContext pick
                }
                candidates.remove(title)
            }
        }
        null
    }

    /** A new title, from its beginning: the film, or the first episode of the series. */
    private suspend fun discover(current: Session): ChannelPick? {
        for (preview in readExtras(current.playlistId).shuffled().take(3)) {
            val title = preview.toPlaylistItem()
            if (current.passedOf(title.key).isNotEmpty()) continue
            val meta = meta(title) ?: continue
            if (title.isMovie) {
                return ChannelPick(title, meta, meta.defaultVideoId ?: meta.id, null, null, null, null, discovery = true)
            }
            val first = PlaylistDraw.nextInOrder(meta.videos, emptyList(), null) ?: continue
            return ChannelPick(title, meta, first.id, first.season, first.episode, first.title, first.thumbnail, discovery = true)
        }
        return null
    }

    private fun pickFrom(
        current: Session,
        title: PlaylistItem,
        meta: MetaDetails,
        plays: List<PlaylistPlay>,
        now: Long,
    ): ChannelPick? {
        if (title.isMovie) {
            return ChannelPick(title, meta, meta.defaultVideoId ?: meta.id, null, null, null, null)
        }
        val video = if (current.inOrder) {
            val last = SeriesPlaces.placeOf(title.type, meta.id, meta.videos)?.key
            PlaylistDraw.nextInOrder(meta.videos, title.hiddenSeasons, last, current.passedOf(title.key))
        } else {
            val justOn = current.pick?.takeIf { it.title.key == title.key }?.episodeKey
            PlaylistDraw.episode(meta.videos, plays, justOn, now, hiddenSeasons = title.hiddenSeasons)
        } ?: return null
        return ChannelPick(title, meta, video.id, video.season, video.episode, video.title, video.thumbnail)
    }

    /** Seasons of a series with their number of episodes, or null when the series cannot be read. */
    suspend fun seasons(title: PlaylistItem): Map<Int, Int>? = withContext(Dispatchers.Default) {
        meta(title)?.let { meta ->
            PlaylistDraw.pool(meta.videos).mapNotNull { it.season }.groupingBy { it }.eachCount().toList().sortedBy { it.first }.toMap()
        }
    }

    internal suspend fun meta(title: PlaylistItem): MetaDetails? = withTimeoutOrNull(META_TIMEOUT_MS) {
        try {
            readMeta(title)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            null
        }
    }
}
