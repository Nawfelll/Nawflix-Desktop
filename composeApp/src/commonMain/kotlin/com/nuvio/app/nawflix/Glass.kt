package com.nuvio.app.nawflix

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.nuvio.app.isDesktop
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * One pane of glass, in pixels. The machine turns it into an effect that bends the picture behind it
 * along the edges, frosts it in the middle, and lights the rim.
 */
data class GlassSpec(
    val width: Float,
    val height: Float,
    /** Room kept around the pane for its shadow. */
    val margin: Float,
    val radius: Float,
    /** One dp. */
    val unit: Float,
    val tint: Color,
    /** What shows where the picture behind has nothing. */
    val base: Color,
    /** False when there is no picture to bend: the pane is then simply translucent. */
    val lens: Boolean,
    val shadow: Float,
    /** How much the rim shines; 1 for a button. */
    val light: Float = 1f,
)

/** The picture a pane of glass has behind it. */
@Stable
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)
}

/** The picture behind the page being drawn, for the glass buttons placed on it. */
val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBackdrop(layer) }
}

object Glass {
    private const val OLD_INTERFACE = "old_interface"
    private val saved by lazy { Nawflix.platform.load(OLD_INTERFACE) == "1" }
    private var chosen by mutableStateOf<Boolean?>(null)

    /** The interface from before the glass, kept for those who prefer it. It is frozen: new looks only go to the other one. */
    var old: Boolean
        get() = chosen ?: saved
        set(value) {
            chosen = value
            Nawflix.platform.save(OLD_INTERFACE, if (value) "1" else "0")
        }

    /** Turned off, the app looks exactly as before. */
    val on: Boolean get() = isDesktop && !old
    internal val Margin = 26.dp
}

/**
 * Makes this content the picture behind the glass.
 *
 * [gutter] is a strip on the left that the content leaves empty for the menu: the picture carries on
 * into it, mirrored and softened, so the menu floats over something.
 */
fun Modifier.glassSource(backdrop: GlassBackdrop, gutter: Dp = 0.dp): Modifier = if (!Glass.on) this else this
    .onGloballyPositioned { backdrop.origin = it.positionInWindow() }
    .drawWithCache {
        val strip = gutter.toPx()
        val content = obtainGraphicsLayer()
        val mirror = if (strip > 0f) {
            obtainGraphicsLayer().apply {
                renderEffect = BlurEffect(18.dp.toPx(), 18.dp.toPx(), TileMode.Clamp)
                compositingStrategy = CompositingStrategy.Offscreen
            }
        } else {
            null
        }
        val shown = obtainGraphicsLayer().apply { compositingStrategy = CompositingStrategy.Offscreen }
        val fade = Brush.horizontalGradient(0f to Color.Transparent, .55f to Color.Black.copy(alpha = .18f), 1f to Color.Black, endX = strip.coerceAtLeast(1f))
        onDrawWithContent {
            val whole = this
            content.record { whole.drawContent() }
            mirror?.record(size = IntSize(ceil(strip).toInt(), size.height.toInt().coerceAtLeast(1))) {
                translate(left = strip * 2 - size.width * 2) {
                    scale(-1f, 1f, pivot = Offset(size.width, 0f)) { drawLayer(content) }
                }
            }
            backdrop.layer.record {
                if (mirror != null) {
                    clipRect(right = strip) { drawLayer(mirror) }
                }
                drawLayer(content)
            }
            if (mirror != null) {
                // Around the menu the picture dies away towards the edge of the window.
                shown.record(size = IntSize(ceil(strip).toInt(), size.height.toInt().coerceAtLeast(1))) {
                    drawLayer(mirror)
                    drawRect(fade, blendMode = BlendMode.DstIn)
                }
                clipRect(right = strip) { drawLayer(shown) }
            }
            drawLayer(content)
        }
    }

/** A pane of liquid glass under this content. */
fun Modifier.liquidGlass(
    radius: Dp,
    backdrop: GlassBackdrop? = null,
    tint: Color = Color(0xFF4A4656).copy(alpha = .30f),
    base: Color = Color(0xFF0D0D0D),
    shadow: Float = .42f,
    light: Float = 1f,
): Modifier = composed {
    var place by remember { mutableStateOf(Offset.Zero) }
    val effects = remember { EffectCache() }
    onGloballyPositioned { place = it.positionInWindow() }
        .drawWithCache {
            val unit = 1.dp.toPx()
            val margin = Glass.Margin.toPx()
            val corner = radius.toPx().coerceAtMost(minOf(size.width, size.height) / 2)
            val effect = effects.of(
                GlassSpec(size.width, size.height, margin, corner, unit, tint, base, backdrop != null, shadow, light),
            )
            val pane = obtainGraphicsLayer()
            pane.renderEffect = effect
            onDrawBehind {
                if (size.minDimension <= 0f) return@onDrawBehind
                if (effect == null) {
                    // No such effect on this machine: a plain translucent pane.
                    drawRoundRect(tint.copy(alpha = tint.alpha.coerceAtLeast(.14f)), cornerRadius = CornerRadius(corner))
                    return@onDrawBehind
                }
                val full = IntSize((size.width + margin * 2).roundToInt(), (size.height + margin * 2).roundToInt())
                pane.record(size = full) {
                    // Something has to be drawn everywhere, or the effect stops where the picture does.
                    drawRect(Color.Black.copy(alpha = .004f))
                    if (backdrop != null) {
                        val shift = backdrop.origin - place
                        translate(shift.x + margin, shift.y + margin) { drawLayer(backdrop.layer) }
                    }
                }
                clipRect(-margin, -margin, size.width + margin, size.height + margin) {
                    translate(-margin, -margin) { drawLayer(pane) }
                }
            }
        }
}

private class EffectCache {
    private var spec: GlassSpec? = null
    private var effect: RenderEffect? = null
    fun of(wanted: GlassSpec): RenderEffect? {
        if (wanted != spec) {
            effect = Nawflix.platform.glassEffect(wanted)
            spec = wanted
        }
        return effect
    }
}

/** Glass swells a little under the pointer and gives under the click, like a drop. */
fun Modifier.liquidTouch(source: InteractionSource): Modifier = if (!Glass.on) this else composed {
    val hovered by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) .94f else if (hovered) 1.05f else 1f,
        animationSpec = spring(dampingRatio = .52f, stiffness = Spring.StiffnessMediumLow),
        label = "liquid_touch",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
