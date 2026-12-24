package com.nuvio.app.nawflix

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.MaterialTheme
import com.nuvio.app.core.ui.themePalette
import kotlin.math.pow

/*
 * "Duo" logo: a white "naw" next to a block in the theme colour holding "flix". Letter outlines are Outfit Bold (OFL)
 * converted to paths at size 100, so no font file ships. Keep in sync with scripts/build_brand_assets.ps1.
 */
private const val NAW = "M52.8 0L37.5 0L37.5-27.7Q37.5-31.5 35.1-33.9Q32.8-36.2 29.2-36.2L29.2-36.2Q26.7-36.2 24.8-35.1Q22.9-34.1 21.8-32.1Q20.7-30.2 20.7-27.7L20.7-27.7L20.7 0L5.4 0L5.4-48.6L20.7-48.6L20.7-44.8Q22.3-46.2 24.3-47.3L24.3-47.3Q28.7-49.6 34.3-49.6L34.3-49.6Q39.7-49.6 43.9-47.1Q48-44.5 50.4-40.3Q52.8-36.1 52.8-31.1L52.8-31.1L52.8 0ZM82.9 1L82.9 1Q76.2 1 71.0-2.3Q65.7-5.6 62.7-11.3Q59.6-17 59.6-24.3Q59.6-31.6 62.7-37.3Q65.7-43 71.0-46.3Q76.2-49.6 82.9-49.6L82.9-49.6Q87.8-49.6 91.8-47.7L91.8-47.7Q94.3-46.5 96.3-44.6L96.3-44.6L96.3-48.6L111.3-48.6L111.3 0L96.3 0L96.3-3.9Q94.4-2.1 91.8-0.9L91.8-0.9Q87.8 1 82.9 1ZM86-12.8L86-12.8Q90.9-12.8 93.9-16.1Q96.9-19.3 96.9-24.3L96.9-24.3Q96.9-27.7 95.6-30.3Q94.2-32.9 91.8-34.4Q89.3-35.8 86.1-35.8Q82.9-35.8 80.5-34.4Q78-32.9 76.6-30.3Q75.1-27.7 75.1-24.3L75.1-24.3Q75.1-21 76.5-18.4Q77.9-15.8 80.4-14.3Q82.9-12.8 86-12.8ZM146.4 0L134 0L117.2-48.6L132.2-48.6L140.5-20.4L149.7-48.6L162.1-48.6L171.3-20.4L179.7-48.6L194.7-48.6L177.9 0L165.4 0L156-28L146.4 0Z"
private const val FLIX = "M26.9 0L11.6 0L11.6-35.6L0.9-35.6L0.9-48.6L11.6-48.6L11.6-52.8Q11.6-58.7 14.3-63.5Q16.9-68.2 21.7-71.0Q26.5-73.7 33.1-73.7L33.1-73.7Q38.1-73.7 41.9-72.0Q45.6-70.4 48.4-67.5L48.4-67.5L38.8-57.9Q37.8-58.9 36.6-59.5Q35.3-60 33.6-60L33.6-60Q30.5-60 28.7-58.2Q26.9-56.4 26.9-53.3L26.9-53.3L26.9-48.6L40.9-48.6L40.9-35.6L26.9-35.6L26.9 0ZM66.7 0L51.4 0L51.4-72.6L66.7-72.6L66.7 0ZM92.8 0L77.5 0L77.5-48.6L92.8-48.6L92.8 0ZM85.2-55.3L85.2-55.3Q81.6-55.3 79.3-57.8Q76.9-60.2 76.9-63.7L76.9-63.7Q76.9-67.3 79.3-69.7Q81.6-72.1 85.2-72.1L85.2-72.1Q88.8-72.1 91.1-69.7Q93.4-67.3 93.4-63.7L93.4-63.7Q93.4-60.2 91.1-57.8Q88.8-55.3 85.2-55.3ZM151.4 0L133.7 0L124.7-14.5L115.4 0L98.7 0L116.1-24.8L99.6-48.6L117.5-48.6L125.6-35.4L133.8-48.6L150.4-48.6L134.2-25.1L151.4 0Z"

private val White = Color(0xFFF5F2F3)
private val IntroBackground = Color(0xFF0E0E10)

// Layout in path units.
private const val WIDTH = 393f
private const val HEIGHT = 124f
private const val BASELINE = 95f
private const val BLOCK_X = 207.2f
private const val BLOCK_WIDTH = 185.8f
private const val BLOCK_PADDING = 17f
private const val BLOCK_RADIUS = 14f

private const val INTRO_SECONDS = 1.6f

private fun parse(data: String): Path = PathParser().parsePathString(data).toPath()

/** The intro plays once per launch, not every time the app comes back to its front door. */
private var introPlayed = false

private const val INTRO_MIN_MS = 1_750L
private const val INTRO_MAX_WAIT_MS = 8_000L

/** Covers the app with the intro and its sound, then fades out once the app behind is [ready]. */
@Composable
fun NawflixStartup(ready: Boolean, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(!introPlayed) }
    if (!visible) return
    val opacity = remember { Animatable(1f) }
    val isReady by rememberUpdatedState(ready)
    LaunchedEffect(Unit) {
        introPlayed = true
        Nawflix.platform.play(NawflixCue.INTRO)
        delay(INTRO_MIN_MS)
        withTimeoutOrNull(INTRO_MAX_WAIT_MS) { snapshotFlow { isReady }.first { it } }
        opacity.animateTo(0f, tween(260))
        visible = false
    }
    val palette = MaterialTheme.themePalette
    NawflixIntro(
        accent = palette.secondary,
        onAccent = palette.onSecondary,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = opacity.value }
            // Nothing behind can be clicked by mistake.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    )
}

/** Static wordmark; give it a height, the width follows. */
@Composable
fun NawflixWordmark(modifier: Modifier = Modifier) {
    val naw = remember { parse(NAW) }
    val flix = remember { parse(FLIX) }
    // The block follows the colour chosen in Appearance; its letters stay readable on it.
    val accent = MaterialTheme.themePalette.secondary
    val onAccent = MaterialTheme.themePalette.onSecondary
    Canvas(modifier.aspectRatio(WIDTH / HEIGHT).semantics { contentDescription = "Nawflix" }) {
        val k = minOf(size.width / WIDTH, size.height / HEIGHT)
        withTransform({
            translate((size.width - WIDTH * k) / 2f, (size.height - HEIGHT * k) / 2f)
            scale(k, k, Offset.Zero)
        }) {
            translate(0f, BASELINE) { drawPath(naw, White) }
            drawRoundRect(accent, Offset(BLOCK_X, 0f), Size(BLOCK_WIDTH, HEIGHT), CornerRadius(BLOCK_RADIUS))
            translate(BLOCK_X + BLOCK_PADDING, BASELINE) { drawPath(flix, onAccent) }
        }
    }
}

/**
 * Startup motion "Ouverture": a bar of coloured light rises in the middle, opens into the block and pushes
 * "naw" into place. Time is only read while drawing, so the animation never recomposes.
 */
@Composable
fun NawflixIntro(accent: Color, onAccent: Color, modifier: Modifier = Modifier) {
    val naw = remember { parse(NAW) }
    val flix = remember { parse(FLIX) }
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(INTRO_SECONDS, tween((INTRO_SECONDS * 1000).toInt(), easing = LinearEasing))
    }
    Canvas(modifier.semantics { contentDescription = "Nawflix" }) {
        drawRect(IntroBackground)
        val k = size.width * .46f / WIDTH
        withTransform({
            translate((size.width - WIDTH * k) / 2f, (size.height - HEIGHT * k) / 2f)
            scale(k, k, Offset.Zero)
        }) { drawIntroFrame(time.value, naw, flix, accent, onAccent) }
    }
}

private fun DrawScope.drawIntroFrame(t: Float, naw: Path, flix: Path, accent: Color, onAccent: Color) {
    val rise = easeOut(segment(t, .05f, .5f))
    if (rise <= 0f) return
    val open = easeInOut(segment(t, .7f, 1.45f))
    val slide = easeInOut(segment(t, .75f, 1.5f))

    val center = WIDTH / 2f
    val x = lerp(center - 3f, BLOCK_X, open)
    val width = lerp(6f, BLOCK_WIDTH, open)
    val height = HEIGHT * rise
    val y = (HEIGHT - height) / 2f
    val radius = CornerRadius(lerp(3f, BLOCK_RADIUS, open))

    if (slide > 0f) {
        clipRect(left = -WIDTH, top = -HEIGHT, right = x - 3f, bottom = HEIGHT * 2f) {
            translate(lerp(center, 0f, slide), BASELINE) { drawPath(naw, White) }
        }
    }

    // Cheap glow (no blur): a few widening translucent layers that vanish as the block opens.
    val glow = 1f - open
    if (glow > 0f) {
        for (i in 1..3) {
            val spread = i * 7f
            drawRoundRect(
                accent.copy(alpha = .13f * glow),
                Offset(x - spread, y - spread),
                Size(width + spread * 2f, height + spread * 2f),
                CornerRadius(radius.x + spread)
            )
        }
    }
    drawRoundRect(accent, Offset(x, y), Size(width, height), radius)
    clipRect(left = x, top = y, right = x + width, bottom = y + height) {
        translate(BLOCK_X + BLOCK_PADDING, BASELINE) { drawPath(flix, onAccent) }
    }
}

private fun segment(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f
private fun easeOut(x: Float) = 1f - (1f - x).pow(3)
private fun easeInOut(x: Float) = if (x < .5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
