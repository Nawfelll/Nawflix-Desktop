package com.nuvio.app.nawflix

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlaylistsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val saved = mutableMapOf<String, String>()
    private val sent = mutableListOf<String>()
    private val launched = mutableListOf<Boolean>()
    private var reply: ProjectorResult = ProjectorResult.Sent("Salon")
    private val previous = Nawflix.platform
    private val previousMeta = PlaylistChannel.readMeta

    @Before
    fun useMemory() {
        Nawflix.platform = object : NawflixPlatform {
            override fun load(key: String) = saved[key]
            override fun save(key: String, value: String) {
                saved[key] = value
            }
            override suspend fun sendPlaylists(json: String, onStep: (ProjectorStep) -> Unit): ProjectorResult {
                sent += json
                return reply
            }
        }
        clear()
    }

    @After
    fun restore() {
        clear()
        Nawflix.platform = previous
        PlaylistChannel.readMeta = previousMeta
    }

    private fun clear() = PlaylistRepository.playlists.value.forEach { PlaylistRepository.delete(it.id) }

    private val simpsons = PlaylistItem("tt0096697", "series", "Les Simpson")
    private val alien = PlaylistItem("tt0078748", "movie", "Alien")

    @Test
    fun aPlaylistIsCreatedRenamedAndDeleted() {
        show()
        compose.onNodeWithText("Envoyer les playlists").assertIsNotEnabled()
        capture("vide")

        compose.onNodeWithText("Nouvelle playlist").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Funnn")
        compose.onNodeWithText("Créer").performClick()
        compose.runOnIdle { assertEquals(listOf("Funnn"), PlaylistRepository.playlists.value.map { it.name }) }
        compose.onNodeWithText("Lancer au hasard").assertIsNotEnabled()
        compose.onNodeWithText("Changer les saisons").assertDoesNotExist()

        compose.runOnIdle {
            val id = PlaylistRepository.playlists.value.single().id
            PlaylistRepository.toggle(id, simpsons)
            PlaylistRepository.toggle(id, alien)
        }
        compose.onNodeWithText("Changer les saisons").assertExists()
        compose.onNodeWithText("Lancer au hasard").performClick()
        compose.onNodeWithText("Lancer dans l'ordre").performClick()
        compose.runOnIdle { assertEquals(listOf(false, true), launched) }
        compose.onNodeWithText("2 titres").assertExists()
        capture("detail")

        compose.onNodeWithText("Renommer").performClick()
        compose.onNode(hasSetTextAction()).performTextInput(" 2")
        compose.onAllNodesWithText("Renommer").onLast().performClick()
        compose.runOnIdle { assertTrue(PlaylistRepository.playlists.value.single().name.contains("2")) }

        compose.onNodeWithText("Supprimer").performClick()
        compose.onAllNodesWithText("Supprimer").onLast().performClick()
        compose.runOnIdle { assertTrue(PlaylistRepository.playlists.value.isEmpty()) }
        compose.onNodeWithText("Crée ta première playlist", substring = true).assertExists()
    }

    @Test
    fun theProjectorReceivesWhatIsOnScreen() {
        val inner = PlaylistRepository.create("Funnn", simpsons)
        PlaylistRepository.create("Soirée", PlaylistItem(inner, PlaylistItem.PLAYLIST_TYPE, "Funnn"))
        show()
        capture("liste")

        compose.onNodeWithText("Envoyer les playlists").performClick()
        compose.waitUntil(5_000) { sent.isNotEmpty() }
        compose.onNodeWithText("tes playlists sont sur Salon", substring = true).assertExists()
        assertTrue(sent.single().contains("tt0096697") && sent.single().contains("Soirée"))
    }

    @Test
    fun aMissingProjectorCanBeTriedAgain() {
        reply = ProjectorResult.NotFound
        PlaylistRepository.create("Funnn", simpsons)
        show()
        compose.onNodeWithText("Envoyer les playlists").performClick()
        compose.onNodeWithText("Aucun téléviseur trouvé", substring = true).assertExists()
        reply = ProjectorResult.Sent("Salon")
        compose.onNodeWithText("Réessayer").performClick()
        compose.onNodeWithText("tes playlists sont sur Salon", substring = true).assertExists()
    }

    @Test
    fun aPlaylistNeverContainsItself() {
        val a = PlaylistRepository.create("A", simpsons)
        val b = PlaylistRepository.create("B", PlaylistItem(a, PlaylistItem.PLAYLIST_TYPE, "A"))
        PlaylistRepository.toggle(a, PlaylistItem(b, PlaylistItem.PLAYLIST_TYPE, "B"))
        assertEquals(1, PlaylistRepository.playlists.value.first { it.id == a }.items.size)

        PlaylistRepository.rename(a, "C")
        assertEquals("C", PlaylistRepository.playlists.value.first { it.id == b }.items.single().name)
        PlaylistRepository.delete(a)
        assertTrue(PlaylistRepository.playlists.value.single().items.isEmpty())
    }

    @Test
    fun seasonsAreTakenOutOneByOneOrAllAtOnce() {
        PlaylistChannel.readMeta = { series(it, 1 to 2, 2 to 1) }
        val futurama = PlaylistItem("tt0149460", "series", "Futurama")
        val id = PlaylistRepository.create("Funnn", simpsons)
        PlaylistRepository.toggle(id, futurama)
        show()
        compose.onNodeWithText("Funnn").performClick()
        capture("detail")
        compose.onNodeWithText("Changer les saisons").performClick()
        compose.onAllNodesWithText("Futurama").onLast().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Saison 2").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Tout décocher").performClick()
        compose.onNodeWithText("Aucune saison", substring = true).assertExists()
        compose.onNodeWithText("Tout cocher").performClick()
        compose.onNodeWithText("Saison 2").performClick()
        compose.runOnIdle {
            val items = PlaylistRepository.playlists.value.single().items
            assertEquals(listOf(emptyList(), listOf(2)), items.map { it.hiddenSeasons })
        }
    }

    @Test
    fun inOrderAZappedEpisodeComesBackAndAWatchedOneMovesOn() = runBlocking {
        PlaylistChannel.readMeta = { series(it, 1 to 5) }
        val gumball = PlaylistItem("gumball", "series", "Gumball")
        val id = PlaylistRepository.create("Cartoon", gumball)
        PlaylistRepository.toggle(id, simpsons)

        suspend fun watch(pick: ChannelPick?): ChannelPick? {
            PlaylistChannel.onWatched()
            return PlaylistChannel.next()
        }
        val expected = mutableMapOf<String, Int>()
        var pick = PlaylistChannel.start(id, inOrder = true)
        repeat(6) {
            val key = pick!!.title.key
            assertEquals(expected.getOrElse(key) { 1 }, pick!!.episode)
            expected[key] = pick!!.episode!! % 5 + 1
            pick = watch(pick)
        }
        // Zapped: the other series comes on, then the same episode returns.
        val zapped = pick!!
        val other = PlaylistChannel.next()!!
        assertTrue(other.title.key != zapped.title.key)
        // The player of the zapped episode is still closing: what it reports must not count for the new pick.
        assertTrue(!PlaylistChannel.isShowing(zapped.meta.id, zapped.season, zapped.episode))
        assertTrue(PlaylistChannel.isShowing(other.meta.id, other.season, other.episode))
        val back = PlaylistChannel.next()!!
        assertEquals(zapped.title.key to zapped.episode, back.title.key to back.episode)
        // Left without watching: still there next time.
        PlaylistChannel.stop()
        assertEquals(expected.getOrElse(zapped.title.key) { 1 }, zapped.episode)
        repeat(10) {
            val again = PlaylistChannel.start(id, inOrder = true)!!
            assertEquals(expected.getOrElse(again.title.key) { 1 }, again.episode)
        }
        PlaylistChannel.stop()
    }

    @Test
    fun aPlaylistOfOneSeriesStillZapsForward() = runBlocking {
        PlaylistChannel.readMeta = { series(it, 1 to 5) }
        val id = PlaylistRepository.create("Seul", PlaylistItem("alone", "series", "Seule"))
        assertEquals(1, PlaylistChannel.start(id, inOrder = true)?.episode)
        assertEquals(2, PlaylistChannel.next()?.episode)
        assertEquals(3, PlaylistChannel.next()?.episode)
        PlaylistChannel.stop()
        assertEquals(1, PlaylistChannel.start(id, inOrder = true)?.episode)
        PlaylistChannel.stop()
    }

    private fun series(item: PlaylistItem, vararg seasons: Pair<Int, Int>) = MetaDetails(
        id = item.id,
        type = item.type,
        name = item.name,
        videos = seasons.flatMap { (season, count) ->
            (1..count).map { MetaVideo(id = "${item.id}:$season:$it", title = "", season = season, episode = it) }
        },
    )

    private fun show() = compose.setContent {
        NuvioTheme {
            Box(Modifier.fillMaxSize().testTag("screen")) {
                PlaylistsScreen(topPadding = 24.dp, onPlay = { _, inOrder -> launched += inOrder }, onTitleClick = null)
            }
        }
    }

    /** Pictures of the screen, only when NAWFLIX_SHOTS names a folder. */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun capture(name: String) {
        val folder = System.getenv("NAWFLIX_SHOTS")?.let(::File) ?: return
        compose.waitForIdle()
        ImageIO.write(compose.onNodeWithTag("screen").captureToImage().toAwtImage(), "png", File(folder, "test-$name.png"))
    }
}
