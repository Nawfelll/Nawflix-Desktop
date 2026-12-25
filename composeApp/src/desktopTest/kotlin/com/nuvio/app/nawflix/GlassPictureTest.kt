package com.nuvio.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.details.components.DetailActionButtons
import com.nuvio.app.features.details.components.DetailSecondaryAction
import com.nuvio.app.nawflix.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import org.junit.Assume.assumeTrue
import org.junit.Rule
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Draws the glass over real pictures, for the eye. Does nothing without GLASS_PICTURES. */
class GlassPictureTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun draw() {
        val folder = System.getenv("GLASS_PICTURES")
        assumeTrue(folder != null)
        val before = Nawflix.platform
        Nawflix.platform = object : NawflixPlatform {
            override fun glassEffect(spec: GlassSpec) = liquidGlassEffect(spec)
        }
        var film by mutableStateOf("tt0120737")
        var tab by mutableStateOf(AppScreenTab.Home)
        var wide by mutableStateOf(false)
        fun picture(name: String) = org.jetbrains.skia.Image.makeFromEncoded(File(folder, "$name.jpg").readBytes()).toComposeImageBitmap()
        compose.setContent {
            NuvioTheme {
                Box(Modifier.requiredSize(1000.dp, 700.dp).background(Color(0xFF0D0D0D))) {
                    val back = rememberGlassBackdrop()
                    val gutter = DesktopSidebarCollapsedWidth
                    Box(Modifier.fillMaxSize().glassSource(back, gutter).padding(start = gutter)) {
                        Column {
                            Box(Modifier.fillMaxWidth().height(470.dp)) {
                                Image(remember(film) { picture(film) }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0x660D0D0D), .08f to Color(0x9E0D0D0D), .16f to Color(0xA80D0D0D), .54f to Color.Transparent)))
                                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(180.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFF0D0D0D)))))
                            }
                            Row(Modifier.padding(start = 30.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                repeat(6) { Image(remember { picture("p" + listOf("tt0120737", "tt0816692", "tt0076759")[it % 3]) }, null, Modifier.size(130.dp, 195.dp), contentScale = ContentScale.Crop) }
                            }
                        }
                    }
                    CompositionLocalProvider(LocalGlassBackdrop provides back) {
                        Column(Modifier.padding(start = 130.dp, top = 300.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            DetailActionButtons(playLabel = "Lecture", isTablet = true, onSagaClick = {}, secondaryActions = listOf(DetailSecondaryAction("a", Icons.Default.Check)))
                            NawflixButton("Ajouter à ma liste", {})
                        }
                        Box(Modifier.align(Alignment.TopEnd).padding(24.dp).size(48.dp).liquidGlass(24.dp, back, Color.White.copy(alpha = .12f)))
                    }
                    DesktopHoverSidebar(
                        selectedTab = tab, onTabSelected = {}, onProfileSelected = {}, onAddProfileRequested = {},
                        sidebarExpanded = wide, sidebarWidth = if (wide) DesktopSidebarExpandedWidth else gutter,
                        modifier = Modifier.align(Alignment.CenterStart), backdrop = back,
                    )
                }
            }
        }
        fun shot(name: String) {
            val image = compose.onRoot().captureToImage().toAwtImage()
            ImageIO.write(image, "png", File(folder, "out-$name.png"))
            val close = java.awt.image.BufferedImage(1500, 1000, java.awt.image.BufferedImage.TYPE_INT_RGB)
            val pen = close.createGraphics()
            pen.drawImage(image.getSubimage(0, 140, 250, 200), 0, 0, 750, 600, null)
            pen.drawImage(image.getSubimage(0, 440, 250, 133), 0, 600, 750, 400, null)
            pen.drawImage(image.getSubimage(610, 280, 250, 100), 750, 0, 750, 300, null)
            pen.drawImage(image.getSubimage(110, 360, 250, 70), 750, 300, 750, 210, null)
            ImageIO.write(close, "png", File(folder, "out-$name-close.png"))
        }
        compose.waitForIdle(); shot("1")
        film = "tt0816692"; tab = AppScreenTab.Library; compose.waitForIdle(); shot("2")
        film = "tt0076759"; wide = true; compose.waitForIdle(); shot("3")
        Nawflix.platform = before
    }
}
