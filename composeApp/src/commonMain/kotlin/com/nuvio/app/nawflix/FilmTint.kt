package com.nuvio.app.nawflix

import androidx.compose.animation.Animatable
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import com.kmpalette.extensions.painter.rememberPainterDominantColorState

/** The colour the home takes from the film it shows. Read it while drawing only: it moves with every film. */
@Stable
internal class FilmTint(private val ground: Color) {
    private val shade = Animatable(ground)
    val color: Color get() = shade.value

    suspend fun follow(film: Color) = shade.animateTo(lerp(ground, film, .30f), soft(900))
}

internal val LocalFilmTint = staticCompositionLocalOf<FilmTint?> { null }

@Composable
internal fun rememberFilmTint(): FilmTint? {
    val ground = MaterialTheme.colorScheme.background
    return if (Glass.on) remember(ground) { FilmTint(ground) } else null
}

/** Gives the page the colour of [picture]. */
@Composable
internal fun FollowFilm(picture: Painter?) {
    val tint = LocalFilmTint.current ?: return
    val palette = rememberPainterDominantColorState(
        defaultColor = MaterialTheme.colorScheme.background,
        defaultOnColor = MaterialTheme.colorScheme.onBackground,
    )
    LaunchedEffect(tint, picture) {
        if (picture == null) return@LaunchedEffect
        if (runCatching { palette.updateFrom(picture) }.isSuccess) tint.follow(palette.color)
    }
}

/** A plain ground, in the colour of the film when there is one. */
internal fun Modifier.filmGround(tint: FilmTint?, ground: Color): Modifier =
    if (tint == null) background(ground) else drawBehind { drawRect(tint.color) }
