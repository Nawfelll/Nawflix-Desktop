package com.nuvio.app.features.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.nuvio.app.nawflix.NawflixWordmark

/** The drawn logo: always sharp, and it follows the colour chosen in Appearance. */
@Composable
internal fun AppBrandWordmark(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        NawflixWordmark(Modifier.fillMaxHeight())
    }
}