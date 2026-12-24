package com.nuvio.app.nawflix

import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.player.skip.PlayerNextEpisodeRules
import kotlin.random.Random

/**
 * Draws like a TV channel, with the same rules as Nawflix TV. An episode never watched, or skipped, has a
 * chance of 1. Watched to the end it drops to almost nothing, then climbs back up to a rerun, a bit likelier
 * than the others. Two things bring it back and add up: days going by, and other episodes being watched.
 */
object PlaylistDraw {
    const val JUST_WATCHED = 0.05
    const val RERUN = 2.5
    const val REST_MS = 14L * 24 * 60 * 60 * 1000

    const val MOVIE_KEY = "movie"

    fun episodeKey(season: Int?, episode: Int?): String = "$season:$episode"

    /** @param plays what was watched, oldest first, each key at most once. */
    fun weight(
        key: String,
        plays: List<PlaylistPlay>,
        poolSize: Int,
        now: Long,
        rerun: Double = RERUN,
    ): Double {
        val index = plays.indexOfLast { it.key == key }
        if (index < 0) return 1.0
        val days = (now - plays[index].at).coerceAtLeast(0L).toDouble() / REST_MS
        val others = (plays.size - 1 - index) / (poolSize / 2.0).coerceAtLeast(1.0)
        return JUST_WATCHED + (rerun - JUST_WATCHED) * (days + others).coerceAtMost(1.0)
    }

    /**
     * Every title has the same chance, so a series with 800 episodes does not hide the short ones.
     * A film just watched steps aside for a while, since drawing it again means the same film.
     */
    fun title(
        titles: List<PlaylistItem>,
        history: Map<String, List<PlaylistPlay>>,
        now: Long,
        random: Random = Random,
    ): PlaylistItem? {
        val watched = titles.filter { it.isMovie }.mapNotNull { movie ->
            history[movie.key]?.lastOrNull()?.let { PlaylistPlay(movie.key, it.at) }
        }.sortedBy { it.at }
        return pick(titles, random) { item ->
            if (item.isMovie) weight(item.key, watched, titles.size, now, rerun = 1.0) else 1.0
        }
    }

    /** @param lastKey the episode that was just on, left out unless it is the only one. */
    fun episode(
        videos: List<MetaVideo>,
        plays: List<PlaylistPlay>,
        lastKey: String?,
        now: Long,
        random: Random = Random,
        hiddenSeasons: List<Int> = emptyList(),
    ): MetaVideo? {
        val pool = pool(videos, hiddenSeasons)
        val others = pool.filter { episodeKey(it.season, it.episode) != lastKey }.ifEmpty { pool }
        return pick(others, random) { weight(episodeKey(it.season, it.episode), plays, pool.size, now) }
    }

    /** The episodes a series can show: already out, without the specials nor the [hiddenSeasons]. */
    fun pool(videos: List<MetaVideo>, hiddenSeasons: List<Int> = emptyList()): List<MetaVideo> {
        val aired = videos.filter {
            it.season != null && it.episode != null && it.available &&
                PlayerNextEpisodeRules.hasEpisodeAired(it.released)
        }
        return aired.filter { (it.season ?: 0) > 0 }.ifEmpty { aired }.filterNot { it.season in hiddenSeasons }
    }

    /**
     * The episode that follows [lastKey], the last one watched, in the order of the series. After the last
     * episode comes the first again. [passed] are left out unless nothing else is left.
     */
    fun nextInOrder(
        videos: List<MetaVideo>,
        hiddenSeasons: List<Int>,
        lastKey: String?,
        passed: Set<String> = emptySet(),
    ): MetaVideo? {
        val inOrder = pool(videos, hiddenSeasons).sortedWith(compareBy({ it.season }, { it.episode }))
        val last = lastKey?.split(':')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 2 }
        val (after, before) = inOrder.partition {
            val season = it.season ?: 0
            last == null || season > last[0] || (season == last[0] && (it.episode ?: 0) > last[1])
        }
        val upcoming = after + before
        return upcoming.firstOrNull { episodeKey(it.season, it.episode) !in passed } ?: upcoming.firstOrNull()
    }

    fun <T> pick(items: List<T>, random: Random, weightOf: (T) -> Double): T? {
        if (items.isEmpty()) return null
        val weights = items.map(weightOf)
        var target = random.nextDouble() * weights.sum()
        items.forEachIndexed { index, item ->
            target -= weights[index]
            if (target < 0) return item
        }
        return items.last()
    }
}
