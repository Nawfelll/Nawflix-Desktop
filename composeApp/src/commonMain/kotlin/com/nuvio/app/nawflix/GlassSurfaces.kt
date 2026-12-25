package com.nuvio.app.nawflix

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The surface of cards and fields: smooth and even, a thin line around it, no shine and no grain.
 * Real glass is kept for what floats over the page: the menu, the chosen tab, buttons on a picture.
 * Draws nothing where the glass is off.
 */
fun Modifier.softSurface(radius: Dp, tint: Color = Color.White.copy(alpha = .045f)): Modifier =
    if (!Glass.on) this else drawBehind {
        val corner = radius.toPx().coerceAtMost(size.minDimension / 2)
        drawRoundRect(tint, cornerRadius = CornerRadius(corner))
        val line = 1.dp.toPx()
        drawRoundRect(
            Color.White.copy(alpha = .06f),
            topLeft = Offset(line / 2, line / 2),
            size = Size(size.width - line, size.height - line),
            cornerRadius = CornerRadius((corner - line / 2).coerceAtLeast(0f)),
            style = Stroke(line),
        )
    }

/** The panel of a dialog. */
internal val DeepGlass = Color(0xFF17161B)

/** The line around a chip. */
fun glassBorder(): BorderStroke = BorderStroke(1.dp, Color.White.copy(alpha = .08f))
