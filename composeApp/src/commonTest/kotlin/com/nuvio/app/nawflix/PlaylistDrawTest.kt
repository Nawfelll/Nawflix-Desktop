package com.nuvio.app.nawflix

import com.nuvio.app.features.details.MetaVideo
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaylistDrawTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 1_000L * day

    private fun series(id: String) = PlaylistItem(id, "series", id)
    private fun movie(id: String) = PlaylistItem(id, "movie", id)

    private fun video(season: Int, episode: Int, released: String? = null, available: Boolean = true) = MetaVideo(
        id = "x:$season:$episode", title = "", released = released, thumbnail = null,
        season = season, episode = episode, available = available
    )

    /** "One chance in N" for episode [key] in a pool of [size] episodes. */
    private fun oneIn(key: String, size: Int, plays: List<PlaylistPlay>, at: Long): Double {
        val weights = (1..size).associate { "1:$it" to PlaylistDraw.weight("1:$it", plays, size, at) }
        return weights.values.sum() / weights.getValue(key)
    }

    @Test
    fun `a never watched episode has one chance in a hundred`() {
        assertEquals(100.0, oneIn("1:1", 100, emptyList(), now), 0.001)
    }

    @Test
    fun `a watched episode almost disappears then comes back over two weeks`() {
        val plays = listOf(PlaylistPlay("1:1", now))
        assertTrue(oneIn("1:1", 100, plays, now) > 1000)
        assertTrue(oneIn("1:1", 100, plays, now + 3 * day) > 100)
        assertTrue(oneIn("1:1", 100, plays, now + 14 * day) in 40.0..50.0)
        assertEquals(
            oneIn("1:1", 100, plays, now + 14 * day),
            oneIn("1:1", 100, plays, now + 100 * day), 0.001
        )
    }

    @Test
    fun `watching other episodes brings it back sooner`() {
        val alone = listOf(PlaylistPlay("1:1", now))
        val afterFifty = (1..51).map { PlaylistPlay("1:$it", now) }
        assertTrue(oneIn("1:1", 100, afterFifty, now) in 40.0..50.0)
        assertTrue(
            PlaylistDraw.weight("1:1", afterFifty.take(20), 100, now + 3 * day) >
                PlaylistDraw.weight("1:1", alone, 100, now + 3 * day)
        )
    }

    @Test
    fun `a clock set back does not break the chances`() {
        val plays = listOf(PlaylistPlay("1:1", now))
        assertEquals(PlaylistDraw.JUST_WATCHED, PlaylistDraw.weight("1:1", plays, 100, now - day), 0.0001)
    }

    @Test
    fun `specials and episodes not out yet are never drawn`() {
        val videos = listOf(
            video(0, 1), video(1, 1), video(1, 2, released = "2999-01-01"), video(1, 3, available = false)
        )
        repeat(50) { seed ->
            assertEquals("x:1:1", PlaylistDraw.episode(videos, emptyList(), null, now, Random(seed))?.id)
        }
        assertNull(PlaylistDraw.episode(emptyList(), emptyList(), null, now))
    }

    @Test
    fun `the episode just on is not drawn twice in a row unless it is the only one`() {
        val videos = listOf(video(1, 1), video(1, 2))
        repeat(50) { seed ->
            assertEquals("x:1:2", PlaylistDraw.episode(videos, emptyList(), "1:1", now, Random(seed))?.id)
        }
        assertEquals("x:1:1", PlaylistDraw.episode(videos.take(1), emptyList(), "1:1", now)?.id)
    }

@Test
    fun `in order a series goes on after the last one watched and starts again at the end`() {
        val videos = listOf(video(2, 1), video(1, 2), video(1, 1), video(0, 1))
        fun after(last: String?) = PlaylistDraw.nextInOrder(videos, emptyList(), last)?.id
        assertEquals("x:1:1", after(null))
        assertEquals("x:1:2", after("1:1"))
        assertEquals("x:2:1", after("1:2"))
        assertEquals("x:1:1", after("2:1"))
    }

    @Test
    fun `a season taken out never plays at random or in order`() {
        val videos = listOf(video(1, 1), video(1, 2), video(2, 1), video(3, 1))
        repeat(50) { seed ->
            val drawn = PlaylistDraw.episode(videos, emptyList(), null, now, Random(seed), hiddenSeasons = listOf(2, 3))
            assertEquals(1, drawn?.season)
        }
        assertEquals("x:3:1", PlaylistDraw.nextInOrder(videos, listOf(2), "1:2")?.id)
        assertEquals("x:3:1", PlaylistDraw.nextInOrder(videos, listOf(1, 2), "1:2")?.id)
        assertNull(PlaylistDraw.nextInOrder(videos, listOf(1, 2, 3), null))
    }

    @Test
    fun `an episode given up is passed over unless it is the only one`() {
        val videos = listOf(video(1, 1), video(1, 2))
        assertEquals("x:1:2", PlaylistDraw.nextInOrder(videos, emptyList(), null, setOf("1:1"))?.id)
        assertEquals("x:1:1", PlaylistDraw.nextInOrder(videos.take(1), emptyList(), null, setOf("1:1"))?.id)
    }

    @Test
    fun `every series gets the same share and a film just seen steps aside`() {
        val titles = listOf(series("a"), series("b"), movie("m"))
        val history = mapOf(titles[2].key to listOf(PlaylistPlay(PlaylistDraw.MOVIE_KEY, now)))
        val random = Random(7)
        val counts = (1..20_000).groupingBy { PlaylistDraw.title(titles, history, now, random)!!.id }.eachCount()
        assertEquals(1.0, counts.getValue("a").toDouble() / counts.getValue("b"), 0.1)
        assertTrue(counts.getValue("m") < 1_000)
    }

    @Test
    fun `nested playlists are flattened once even when they point at each other`() {
        val gumball = series("gumball")
        val simpsons = series("simpsons")
        val cartoon = Playlist("c", "Cartoon", listOf(gumball, PlaylistItem("old", PlaylistItem.PLAYLIST_TYPE, "Old")))
        val old = Playlist("old", "Old", listOf(simpsons, gumball, PlaylistItem.of(cartoon)))
        assertEquals(listOf(gumball, simpsons), listOf(cartoon, old).titlesOf("c"))
    }

    @Test
    fun `a playlist cannot contain itself`() {
        val a = Playlist("a", "A", emptyList())
        val b = Playlist("b", "B", listOf(PlaylistItem.of(a)))
        val c = Playlist("c", "C", listOf(PlaylistItem.of(b)))
        val all = listOf(a, b, c)
        assertTrue(all.wouldLoop("a", "a"))
        assertTrue(all.wouldLoop("a", "c"))
        assertFalse(all.wouldLoop("c", "a"))
    }
}
