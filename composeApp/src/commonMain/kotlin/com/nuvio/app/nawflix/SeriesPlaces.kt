package com.nuvio.app.nawflix

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.details.SeriesPrimaryAction
import com.nuvio.app.features.details.playLabel
import com.nuvio.app.features.details.resumeLabel
import com.nuvio.app.features.details.upNextLabel
import com.nuvio.app.features.player.skip.PlayerNextEpisodeRules
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watched.normalizeWatchedMarkedAtEpochMs
import com.nuvio.app.features.watchprogress.WatchProgressClock
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import com.nuvio.app.features.watchprogress.WatchProgressRepository

/** The last episode of a series finished or zapped while following it, and when. */
data class SeriesPlace(val key: String, val at: Long)

/**
 * Where a series stands, the same from its page and from a playlist played in order, with the same rules as
 * Nawflix TV. The place only moves when the episode that comes next is finished or zapped: watching a later one
 * for fun leaves it alone.
 */
object SeriesOrder {
    /** Every episode in order, without the specials. Those not out yet stay in: they are what comes next. */
    fun episodes(videos: List<MetaVideo>): List<MetaVideo> {
        val known = videos.filter { it.season != null && it.episode != null && it.available }
        return known.filter { (it.season ?: 0) > 0 }.ifEmpty { known }
            .distinctBy { it.season to it.episode }
            .sortedWith(compareBy({ it.season }, { it.episode }))
    }

    /** Position in [episodes] of what follows [lastKey]. After the last episode comes the first again. */
    fun nextIndex(episodes: List<MetaVideo>, lastKey: String?): Int {
        val last = lastKey?.split(':')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 } ?: return 0
        return episodes.indexOfFirst {
            val season = it.season ?: 0
            season > last[0] || (season == last[0] && (it.episode ?: 0) > last[1])
        }.coerceAtLeast(0)
    }

    /**
     * Moves [place] past the episodes [watched] since, one after another. An episode watched before the place got
     * to it plays again. Without a place yet, it starts from the longest run of episodes already watched.
     */
    fun catchUp(episodes: List<MetaVideo>, place: SeriesPlace?, watched: Map<String, Long>): SeriesPlace? {
        if (episodes.isEmpty()) return place
        var current = place ?: startingPlace(episodes, watched) ?: return null
        repeat(episodes.size) {
            val index = nextIndex(episodes, current.key)
            val key = episodes[index].orderKey
            val at = watched[key] ?: return current
            // Starting over takes a later date, or episodes ticked together would go round for ever.
            if (at < current.at || (index == 0 && at == current.at)) return current
            current = SeriesPlace(key, at)
        }
        return current
    }

    private fun startingPlace(episodes: List<MetaVideo>, watched: Map<String, Long>): SeriesPlace? {
        val runs = mutableListOf<MutableList<String>>()
        var open = false
        episodes.forEach { episode ->
            val seen = episode.orderKey in watched
            if (seen && !open) runs += mutableListOf<String>()
            if (seen) runs.last() += episode.orderKey
            open = seen
        }
        val run = runs.maxByOrNull { it.size } ?: return null
        return SeriesPlace(run.last(), run.maxOf { watched.getValue(it) })
    }

    private val MetaVideo.orderKey: String get() = PlaylistDraw.episodeKey(season, episode)
}

object SeriesPlaces {
    fun titleKey(type: String, id: String): String =
        "${type.lowercase().let { if (it in SERIES_TYPES) "series" else it }}:$id"

    /** Null when nothing of the series was watched yet. */
    fun placeOf(
        type: String,
        id: String,
        videos: List<MetaVideo>,
        saved: SeriesPlace? = PlaylistRepository.place(titleKey(type, id)),
        entries: List<WatchProgressEntry> = WatchProgressRepository.uiState.value.entries,
        watchedItems: List<WatchedItem> = WatchedRepository.uiState.value.items,
    ): SeriesPlace? = SeriesOrder.catchUp(SeriesOrder.episodes(videos), saved, watchedDates(id, entries, watchedItems))

    /** [season] and [episode] was zapped from the page of its series. Moves on only if it was the one coming next. */
    fun zap(type: String, id: String, videos: List<MetaVideo>, season: Int?, episode: Int?) {
        if (season == null || episode == null) return
        val place = placeOf(type, id, videos)
        val episodes = SeriesOrder.episodes(videos)
        val next = episodes.getOrNull(SeriesOrder.nextIndex(episodes, place?.key))
        if (place == null || (next?.season == season && next.episode == episode)) {
            moveTo(type, id, PlaylistDraw.episodeKey(season, episode))
        } else {
            PlaylistRepository.savePlace(titleKey(type, id), place)
        }
    }

    /** The series goes on from this very episode. */
    fun resumeFrom(type: String, id: String, season: Int, episode: Int) =
        moveTo(type, id, PlaylistDraw.episodeKey(season, episode - 1))

    fun moveTo(type: String, id: String, lastKey: String) =
        PlaylistRepository.savePlace(titleKey(type, id), SeriesPlace(lastKey, WatchProgressClock.nowEpochMs()))

    private fun watchedDates(
        id: String,
        entries: List<WatchProgressEntry>,
        watchedItems: List<WatchedItem>,
    ): Map<String, Long> {
        val dates = mutableMapOf<String, Long>()
        fun add(season: Int?, episode: Int?, at: Long) {
            if (season == null || episode == null) return
            val key = PlaylistDraw.episodeKey(season, episode)
            dates[key] = maxOf(dates[key] ?: 0L, at)
        }
        watchedItems.forEach { item ->
            if (item.id.equals(id, ignoreCase = true)) {
                add(item.season, item.episode, normalizeWatchedMarkedAtEpochMs(item.markedAtEpochMs))
            }
        }
        entries.forEach { entry ->
            if (entry.parentMetaId == id && entry.isEffectivelyCompleted) {
                add(entry.seasonNumber, entry.episodeNumber, entry.lastUpdatedEpochMs)
            }
        }
        return dates
    }

    private val SERIES_TYPES = setOf("series", "tv", "show", "tvshow")
}

/**
 * What the page of a series plays next once it has a [place]. An episode left halfway since then is offered first.
 * Null when the next episode is not out yet.
 */
internal fun MetaDetails.placePrimaryAction(place: SeriesPlace, entries: List<WatchProgressEntry>): SeriesPrimaryAction? {
    val episodes = SeriesOrder.episodes(videos)
    val index = SeriesOrder.nextIndex(episodes, place.key)
    val next = episodes.getOrNull(index) ?: return null
    val started = entries.filter {
        it.parentMetaId == id && it.seasonNumber != null && it.episodeNumber != null &&
            !it.isEffectivelyCompleted && it.lastPositionMs > 0L
    }
    val halfway = started
        .filter {
            it.lastUpdatedEpochMs > place.at && PlaylistDraw.episodeKey(it.seasonNumber, it.episodeNumber) != place.key
        }
        .maxByOrNull { it.lastUpdatedEpochMs }
        ?: started.firstOrNull { it.seasonNumber == next.season && it.episodeNumber == next.episode }
    if (halfway != null) {
        return SeriesPrimaryAction(
            label = halfway.resumeLabel(),
            videoId = halfway.videoId,
            seasonNumber = halfway.seasonNumber,
            episodeNumber = halfway.episodeNumber,
            episodeTitle = halfway.episodeTitle,
            episodeThumbnail = halfway.episodeThumbnail,
            resumePositionMs = halfway.lastPositionMs,
        )
    }
    if (!PlayerNextEpisodeRules.hasEpisodeAired(next.released)) return null
    return SeriesPrimaryAction(
        label = if (index == 0) next.playLabel() else next.upNextLabel(),
        videoId = "$id:${next.season}:${next.episode}",
        seasonNumber = next.season,
        episodeNumber = next.episode,
        episodeTitle = next.title,
        episodeThumbnail = next.thumbnail,
        resumePositionMs = null,
    )
}
