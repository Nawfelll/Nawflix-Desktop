package com.nuvio.app.nawflix

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nuvio.app.features.party.PartyRepository
import com.nuvio.app.features.player.PlayerLaunchStore
import com.nuvio.app.features.trailer.TrailerPlaybackResolver
import com.nuvio.app.features.trailer.TrailerPlaybackSource
import com.nuvio.app.features.trailer.TrailerPlaybackState
import com.nuvio.app.features.trailer.TrailerPlayer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Like at the cinema: the trailer of a film never seen, before a film starts. Off unless turned on. */
object CinemaTrailers {
    private const val KEY = "trailers_before_film"
    private val shown = mutableSetOf<Long>()

    var enabled: Boolean
        get() = Nawflix.platform.load(KEY) == "true"
        set(value) = Nawflix.platform.save(KEY, value.toString())

    /** Only for a film that starts from its beginning, and never in a watch party. */
    internal fun wanted(launchId: Long): Boolean {
        val launch = PlayerLaunchStore.get(launchId) ?: return false
        return enabled && launchId !in shown && launch.contentType.equals("movie", ignoreCase = true) &&
            launch.initialPositionMs <= 0L && (launch.initialProgressFraction ?: 0f) <= 0f &&
            PartyRepository.state.value.party == null
    }

    internal fun done(launchId: Long) {
        shown.add(launchId)
    }

    /** A trailer of one of the recommended films, so of one that was not seen. */
    internal suspend fun pick(playingId: String?): Pair<String, TrailerPlaybackSource>? {
        val films = Recommendations.home.value?.sections.orEmpty()
            .flatMap { it.items }
            .filter { it.type.equals("movie", ignoreCase = true) && it.id != playingId }
            .shuffled()
        for (film in films.take(4)) {
            val meta = PlaylistChannel.meta(PlaylistItem(film.id, film.type, film.name)) ?: continue
            val trailer = meta.trailers.firstOrNull { it.site.equals("YouTube", ignoreCase = true) } ?: continue
            val source = TrailerPlaybackResolver.resolveFromYouTubeUrl("https://www.youtube.com/watch?v=${trailer.key}")
                ?: continue
            return film.name to source
        }
        return null
    }
}

@Composable
fun CinemaPreShow(launchId: Long, film: @Composable () -> Unit) {
    var playing by remember(launchId) { mutableStateOf(CinemaTrailers.wanted(launchId)) }
    if (!playing) {
        film()
        return
    }
    var trailer by remember(launchId) { mutableStateOf<Pair<String, TrailerPlaybackSource>?>(null) }
    val state = remember(launchId) { TrailerPlaybackState() }
    var leaving by remember(launchId) { mutableStateOf(false) }

    // The trailer's player has to be released before the film's one opens.
    val start: () -> Unit = start@{
        if (leaving) return@start
        leaving = true
        CinemaTrailers.done(launchId)
        val controller = state.controller
        if (controller == null) {
            playing = false
        } else {
            controller.pause()
            controller.releaseBeforeNavigation(
                onReleased = { playing = false },
                onReleaseFailed = { playing = false },
            )
        }
    }

    LaunchedEffect(launchId) {
        // A trailer that takes too long to find is not worth waiting for.
        trailer = withTimeoutOrNull(8_000L) { CinemaTrailers.pick(PlayerLaunchStore.get(launchId)?.parentMetaId) }
        if (trailer == null) start()
    }
    LaunchedEffect(state.snapshot.isEnded, state.error) {
        if (state.snapshot.isEnded || state.error != null) start()
    }

    TrailerPlayer(
        source = trailer?.second,
        state = state,
        isLoading = trailer == null,
        errorMessage = null,
        onRetry = null,
        modifier = Modifier.fillMaxSize(),
        title = trailer?.let { "Bientôt : ${it.first} (flèche retour pour passer)" }.orEmpty(),
        onExitFullscreen = start,
        onBack = start,
    )
}

@Composable
fun CinemaTrailersSetting() {
    var on by remember { mutableStateOf(CinemaTrailers.enabled) }
    NawflixButton(
        if (on) "Bandes-annonces avant un film : oui" else "Bandes-annonces avant un film : non",
        {
            on = !on
            CinemaTrailers.enabled = on
        },
    )
}
