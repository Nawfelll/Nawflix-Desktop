package com.nuvio.app.nawflix

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/**
 * The name of a button that only has a picture, over it while the mouse or the keyboard is on it.
 * To put inside the button.
 */
@Composable
internal fun ButtonName(name: String, source: InteractionSource) {
    if (!Glass.on || name.isBlank()) return
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val wanted = hovered || focused
    val shown by animateFloatAsState(if (wanted) 1f else 0f, soft(delayMillis = if (wanted) 120 else 0), label = "button_name")
    if (shown <= .01f) return
    val gap = with(LocalDensity.current) { 8.dp.roundToPx() }
    Popup(remember(gap) { AbovePosition(gap) }, properties = PopupProperties(focusable = false)) {
        Text(
            text = name,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier
                .graphicsLayer {
                    alpha = shown
                    translationY = (1f - shown) * 4.dp.toPx()
                }
                .background(DeepGlass, RoundedCornerShape(50))
                .softSurface(20.dp)
                .padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

/** Centred above the button, under it when the window ends there. */
private class AbovePosition(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2
        val above = anchorBounds.top - gap - popupContentSize.height
        return IntOffset(
            x.coerceIn(gap, (windowSize.width - popupContentSize.width - gap).coerceAtLeast(gap)),
            if (above >= gap) above else anchorBounds.bottom + gap,
        )
    }
}
