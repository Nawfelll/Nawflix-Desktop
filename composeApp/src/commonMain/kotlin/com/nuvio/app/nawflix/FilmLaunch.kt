package com.nuvio.app.nawflix

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.nuvioTypeScale
import com.nuvio.app.features.downloads.DownloadsClock
import kotlin.math.exp

/**
 * One launch goes through two screens, the search for the video then the player. They share this
 * clock so the logo fills in one go.
 */
internal object LaunchClock {
    private const val FORGOTTEN_AFTER_MS = 2_000L
    private var startedAt = 0L
    private var seenAt = 0L

    /** When the launch on screen began. */
    fun join(now: Long = DownloadsClock.nowEpochMs()): Long {
        if (now - seenAt > FORGOTTEN_AFTER_MS) startedAt = now
        seenAt = now
        return startedAt
    }

    /** How far the logo is filled: quick at first, then ever slower, never full before the film is there. */
    fun fill(elapsedMs: Long): Float = .92f * (1f - exp(-elapsedMs.coerceAtLeast(0) / 3_500f))

    /** The picture comes closer, very slowly. */
    fun zoom(elapsedMs: Long): Float = 1f + .06f * (1f - exp(-elapsedMs.coerceAtLeast(0) / 9_000f))
}

/** The picture of the film, its logo filling gently. The player continues it in `player-ui/controls.js`: same sizes, same curves. */
@Composable
internal fun FilmLaunch(
    artwork: String?,
    logo: String?,
    title: String?,
    message: String?,
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    val startedAt = remember { LaunchClock.join() }
    var elapsed by remember { mutableLongStateOf(DownloadsClock.nowEpochMs() - startedAt) }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos {
            val now = DownloadsClock.nowEpochMs()
            LaunchClock.join(now)
            elapsed = now - startedAt
        }
    }
    val fill = { progress?.coerceIn(0f, 1f) ?: LaunchClock.fill(elapsed) }
    var logoMissing by remember(logo) { mutableStateOf(false) }

    BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
        AsyncImage(
            model = artwork,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val zoom = LaunchClock.zoom(elapsed)
                scaleX = zoom
                scaleY = zoom
            },
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopEnd,
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(LaunchShade)))
        val logoWidth = minOf(320.dp, maxWidth - 48.dp)
        Box(Modifier.align(Alignment.Center), contentAlignment = Alignment.Center) {
            val logoUrl = logo?.takeIf { it.isNotBlank() && !logoMissing }
            if (logoUrl != null) {
                val size = Modifier.size(logoWidth, 180.dp)
                AsyncImage(logoUrl, null, size.graphicsLayer { alpha = .25f }, contentScale = ContentScale.Fit, onError = { logoMissing = true })
                AsyncImage(logoUrl, null, size.filledTo(fill), contentScale = ContentScale.Fit)
            } else if (!title.isNullOrBlank()) {
                LaunchTitle(title, Modifier.graphicsLayer { alpha = .25f })
                LaunchTitle(title, Modifier.filledTo(fill))
            }
        }
        Crossfade(
            targetState = message?.takeIf { it.isNotBlank() },
            animationSpec = tween(260),
            modifier = Modifier.align(Alignment.Center).offset(y = 126.dp),
        ) { text ->
            Text(
                text = text.orEmpty(),
                color = Color.White.copy(alpha = .6f),
                textAlign = TextAlign.Center,
                maxLines = 2,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.widthIn(max = 620.dp).padding(horizontal = 24.dp),
            )
        }
    }
}

private val LaunchShade = listOf(
    Color.Black.copy(alpha = .3f),
    Color.Black.copy(alpha = .5f),
    Color.Black.copy(alpha = .65f),
    Color.Black.copy(alpha = .85f),
)

private fun Modifier.filledTo(fill: () -> Float) = drawWithContent {
    clipRect(right = size.width * fill()) { this@drawWithContent.drawContent() }
}

@Composable
private fun LaunchTitle(title: String, modifier: Modifier) = Text(
    text = title,
    color = Color.White,
    textAlign = TextAlign.Center,
    maxLines = 2,
    style = MaterialTheme.nuvioTypeScale.displayMd.copy(fontSize = 42.sp, fontWeight = FontWeight.ExtraBold),
    modifier = modifier.widthIn(max = 680.dp),
)
