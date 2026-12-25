package com.nuvio.app.nawflix

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import com.nuvio.app.core.ui.SkeletonPoster

/** At the end of a wall of posters, while the next ones are on their way: their shapes, never a turning circle. */
@Composable
internal fun MoreComing(circle: Dp) {
    if (!Glass.on) {
        NuvioLoadingIndicator(Modifier.size(circle))
        return
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(7) { SkeletonPoster(Modifier.weight(1f), cornerRadius = 12.dp, showLabels = false) }
    }
}
