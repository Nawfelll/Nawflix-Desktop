package com.nuvio.app.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import com.nuvio.app.core.ui.LocalPosterClickAnchor
import com.nuvio.app.core.ui.NuvioPosterCard
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.nawflix.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

/** Pictures of a poster growing into the page of its film, for the eye. Does nothing without GLASS_PICTURES and a data folder of its own. */
class FilmOpeningPictureTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun draw() {
        val folder = System.getenv("GLASS_PICTURES")
        assumeTrue(folder != null && System.getenv("APPDATA").orEmpty().contains("scratchpad"))
        val before = Nawflix.platform
        Nawflix.platform = object : NawflixPlatform {}
        val stack = mutableStateListOf<NavKey>(TabsRoute)
        val state = PosterNavigationState()
        val film = DetailRoute("movie", "tt1228705", "Iron Man 2")
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(.8f), LocalPosterClickAnchor provides state::prepare) {
                NuvioTheme {
                    Box(Modifier.requiredSize(1280.dp, 800.dp).background(Color(0xFF0D0D0D))) {
                        // Loads the big picture beforehand, as the home does.
                        if (stack.size == 1) FilmOpeningPicture(film.type, film.id)
                        NavDisplay(backStack = stack, entryProvider = { key ->
                            posterNavigationEntry(key, NavEntry(key) {
                                if (key == TabsRoute) {
                                    Row(Modifier.fillMaxSize().padding(start = 120.dp, top = 420.dp), Arrangement.spacedBy(16.dp)) {
                                        Sagas.of(film.id)!!.orders[0].films.take(6).forEach { each ->
                                            NuvioPosterCard(each.name, each.poster, Modifier.testTag(each.id), onClick = {
                                                state.navigate(TabsRoute, film)
                                                stack.add(film)
                                            })
                                        }
                                    }
                                } else {
                                    Box(Modifier.fillMaxSize()) { FilmOpeningPicture(film.type, film.id); FilmPageShapes() }
                                }
                            }, state)
                        })
                    }
                }
            }
        }
        compose.mainClock.autoAdvance = false
        repeat(15) { Thread.sleep(200); compose.mainClock.advanceTimeBy(100) }
        fun shoot(name: String) = ImageIO.write(compose.onRoot().captureToImage().toAwtImage(), "png", File(folder, "ouvre-$name.png"))
        shoot("000")
        compose.onNodeWithTag(film.id, useUnmergedTree = true).performClick()
        var time = 0
        for (stop in listOf(80, 160, 260, 400, 560, 1100)) {
            while (time < stop) { compose.mainClock.advanceTimeByFrame(); Thread.sleep(8); time += 16 }
            shoot(stop.toString().padStart(3, '0'))
        }
        assertEquals(null, state.active, "the opening ends")
        Nawflix.platform = before
    }
}
