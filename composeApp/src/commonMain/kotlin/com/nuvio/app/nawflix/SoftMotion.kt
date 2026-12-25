package com.nuvio.app.nawflix

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import com.nuvio.app.core.ui.NuvioTokens

/** The one movement of the app: everything that opens, closes or lights up shares this speed and this softness. */
internal fun <T> soft(millis: Int = SOFT_MILLIS, delayMillis: Int = 0): TweenSpec<T> =
    tween(millis, delayMillis, NuvioTokens.Motion.standard)

internal const val SOFT_MILLIS = 240

/** From one page to the next: the new one settles over the old one. */
internal fun softPage(back: Boolean): ContentTransform =
    (fadeIn(soft()) + scaleIn(soft(), initialScale = if (back) 1.015f else .985f)) togetherWith
        (fadeOut(soft()) + scaleOut(soft(), targetScale = if (back) .985f else 1.015f))
