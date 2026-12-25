package com.nuvio.app

import com.nuvio.app.features.player.OpeningOverlay
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.library.LibraryScreen
import com.nuvio.app.features.party.PartyScreen
import com.nuvio.app.features.search.SearchScreen
import com.nuvio.app.features.settings.SettingsScreen
import com.nuvio.app.nawflix.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Pictures of the glass screens, for the eye. Does nothing without GLASS_PICTURES and a data folder of its own. */
class GlassScreensTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun draw() {
        val folder = System.getenv("GLASS_PICTURES")
        assumeTrue(folder != null && System.getenv("APPDATA").orEmpty().contains("scratchpad"))
        val before = Nawflix.platform
        Nawflix.platform = object : NawflixPlatform {
            override fun glassEffect(spec: GlassSpec) = liquidGlassEffect(spec)
        }
        PlaylistRepository.playlists.value.forEach { PlaylistRepository.delete(it.id) }
        Sagas.all.take(5).forEach { saga ->
            val id = PlaylistRepository.create(saga.name)
            saga.orders[0].films.take(5).forEach { PlaylistRepository.toggle(id, PlaylistItem(it.id, "movie", it.name, poster = it.poster)) }
        }
        var screen by mutableStateOf("reglages")
        val failed = StringBuilder()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(.8f)) {
                NuvioTheme {
                    Box(Modifier.requiredSize(1280.dp, 800.dp).background(Color(0xFF0D0D0D))) {
                        val back = rememberGlassBackdrop()
                        val gutter = DesktopSidebarCollapsedWidth
                        Box(Modifier.fillMaxSize().glassSource(back, gutter).padding(start = gutter)) {
                            when (screen) {
                                "reglages" -> SettingsScreen()
                                "apparence" -> key(screen) { SettingsScreen(initialPageName = "PosterCustomization") }
                                "biblio" -> LibraryScreen()
                                "recherche" -> SearchScreen()
                                "party" -> PartyScreen("", {}, {})
                                "playlists" -> PlaylistsScreen(topPadding = 24.dp, onPlay = { _, _ -> }, onTitleClick = null)
                                "decouvrir" -> SearchScreen(discoverOnly = true)
                                "fiche" -> { FilmOpeningPicture("movie", "tt1228705"); FilmPageShapes() }
                                "lancement" -> OpeningOverlay(
                                    "https://images.metahub.space/background/medium/tt1228705/img",
                                    "https://images.metahub.space/logo/medium/tt1228705/img", "Iron Man 2", {}, 0.dp, message = "Préparation de la vidéo",
                                )
                                "saga" -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    SagaWindow(Sagas.all.first(), "tt1228705", {}, {}, {})
                                }
                            }
                        }
                        DesktopHoverSidebar(
                            selectedTab = AppScreenTab.Settings, onTabSelected = {}, onProfileSelected = {}, onAddProfileRequested = {},
                            sidebarWidth = gutter, modifier = Modifier.align(Alignment.CenterStart), backdrop = back,
                        )
                    }
                }
            }
        }
        for (name in listOf("reglages", "apparence", "biblio", "recherche", "party", "playlists", "saga", "decouvrir", "fiche", "lancement")) {
            runCatching {
                screen = name
                // Pictures come from the network and some screens never stop moving: a fixed while is enough.
                compose.mainClock.autoAdvance = false
                repeat(12) {
                    Thread.sleep(200)
                    compose.mainClock.advanceTimeBy(200)
                }
                ImageIO.write(compose.onRoot().captureToImage().toAwtImage(), "png", File(folder, "ecran-$name.png"))
            }.onFailure { failed.appendLine("$name: $it") }
        }
        Nawflix.platform = before
        if (failed.isNotEmpty()) error(failed)
    }
}
