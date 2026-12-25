package com.nuvio.app.nawflix

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.themePalette

private val ButtonRadius get() = if (Glass.on) 23.dp else 12.dp
private val ButtonShape get() = RoundedCornerShape(ButtonRadius)
private val Ink = Color(0xFF111216)

/** A clear pane, for the buttons. */
internal val PaleGlass = Color.White.copy(alpha = .12f)

/** White means "under the pointer" and nothing else. At rest: the theme colour, or a quiet translucent block. */
@Composable
fun NawflixButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
    cue: NawflixCue = NawflixCue.SELECT,
) {
    val palette = MaterialTheme.themePalette
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val lit = enabled && (hovered || focused)
    val background = when {
        lit -> Color.White
        primary -> palette.secondary
        Glass.on -> Color.Transparent
        else -> Color.White.copy(alpha = .14f)
    }
    val content = when {
        lit -> Ink
        primary -> palette.onSecondary
        else -> Color.White
    }
    Row(
        modifier
            .alpha(if (enabled) 1f else .45f)
            .height(46.dp)
            .liquidTouch(source)
            .then(
                if (Glass.on && !lit && !primary) {
                    Modifier.liquidGlass(ButtonRadius, LocalGlassBackdrop.current, PaleGlass, shadow = .2f)
                } else {
                    Modifier
                },
            )
            .clip(ButtonShape)
            .hoverable(source)
            .background(background)
            .then(if (lit) Modifier.border(3.dp, palette.secondary.copy(alpha = .5f), ButtonShape) else Modifier)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) {
                Nawflix.platform.play(cue)
                onClick()
            }
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
        Text(
            label,
            color = content,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
