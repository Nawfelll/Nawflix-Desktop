package com.nuvio.app.nawflix

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioTokens
import com.nuvio.app.core.ui.SkeletonBlock
import com.nuvio.app.core.ui.desktopPageHorizontalPaddingForWidth
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.components.DesktopDetailBackdrop
import com.nuvio.app.features.home.MetaPreview

/** The big picture of the films met on the way, so a film page has something to show before it is loaded. */
internal object FilmOpening {
    private const val KEPT = 300
    private val pictures = LinkedHashMap<String, String>()

    val enabled: Boolean get() = Glass.on

    fun remember(film: MetaPreview) {
        val picture = film.banner?.takeIf { it.isNotBlank() } ?: return
        val key = key(film.type, film.id)
        pictures.remove(key)
        pictures[key] = picture
        if (pictures.size > KEPT) pictures.remove(pictures.keys.first())
    }

    fun picture(type: String, id: String): String? = pictures[key(type, id)]
        ?: id.takeIf { imdbId.matches(it) }?.let { "https://images.metahub.space/background/medium/$it/img" }

    private val imdbId = Regex("tt\\d+")
    private fun key(type: String, id: String) = "${type.lowercase()}:$id"
}

/** The picture of a film, framed exactly as on its page. */
@Composable
internal fun FilmOpeningPicture(type: String, id: String, modifier: Modifier = Modifier) {
    val picture = remember(type, id) { FilmOpening.picture(type, id) } ?: return
    val film = remember(type, id, picture) { MetaDetails(id = id, type = type, name = "", background = picture) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        DesktopDetailBackdrop(
            meta = film,
            viewportHeight = maxHeight,
            heroTrailerSourceUrl = null,
            heroTrailerSourceAudioUrl = null,
            heroTrailerReady = false,
            heroTrailerPlayWhenReady = false,
            heroTrailerMuted = true,
            onHeroTrailerReady = {},
            onHeroTrailerEnded = {},
            onHeroTrailerError = {},
        )
    }
}

/** Where the title, the text and the buttons of a film page will be. Shown only when the page takes its time. */
@Composable
internal fun FilmPageShapes(modifier: Modifier = Modifier) {
    val visible = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        visible.animateTo(1f, tween(NuvioTokens.Motion.slowMillis, delayMillis = 200))
    }
    BoxWithConstraints(modifier.fillMaxSize().graphicsLayer { alpha = visible.value }) {
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = desktopPageHorizontalPaddingForWidth(maxWidth.value), bottom = 60.dp),
        ) {
            SkeletonBlock(width = 380.dp, height = 104.dp, cornerRadius = NuvioTokens.Radius.card)
            Spacer(Modifier.height(24.dp))
            SkeletonBlock(width = 240.dp, height = 18.dp)
            Spacer(Modifier.height(20.dp))
            SkeletonBlock(width = 620.dp, height = 16.dp)
            Spacer(Modifier.height(10.dp))
            SkeletonBlock(width = 580.dp, height = 16.dp)
            Spacer(Modifier.height(10.dp))
            SkeletonBlock(width = 420.dp, height = 16.dp)
            Spacer(Modifier.height(30.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SkeletonBlock(width = 190.dp, height = 52.dp, cornerRadius = 26.dp)
                repeat(3) { SkeletonBlock(width = 52.dp, height = 52.dp, cornerRadius = 26.dp) }
            }
            Box(Modifier.height(1.dp))
        }
    }
}
