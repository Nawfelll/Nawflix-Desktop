package com.nuvio.app.features.player

import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.streams.StreamAutoPlayMode
import com.nuvio.app.features.streams.StreamAutoPlaySelector
import com.nuvio.app.features.streams.StreamAutoPlaySource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val MaxOtherSources = 3
private const val OtherSourcesWaitMs = 15_000L

/** The version the app picked by itself. One the viewer picked is never replaced behind their back. */
internal object AutomaticSource {
    var url: String? = null
}

/** What was already tried for the video on screen. */
internal class OtherSources {
    var automatic: Boolean? = null
    var video: String? = null
    var tries = 0
    val urls = mutableSetOf<String>()
    val keys = mutableSetOf<String>()
}

/**
 * The version picked by the app does not start: play the next one instead of showing an error.
 * Returns false when there is nothing to try, and the error is then shown.
 */
internal fun PlayerScreenRuntime.tryNextSourceAfterError(message: String?): Boolean {
    val tried = otherSources
    val automatic = tried.automatic ?: (args.sourceUrl == AutomaticSource.url).also { tried.automatic = it }
    val started = initialLoadCompleted && playbackSnapshot.durationMs > 0L
    if (!automatic || started || isPartyControlLocked) return false
    if (nextSourceJob?.isActive == true) return true
    val video = activeVideoId ?: return false
    if (tried.video != video) {
        tried.video = video
        tried.tries = 0
        tried.urls.clear()
        tried.keys.clear()
    }
    if (tried.tries >= MaxOtherSources || !tried.urls.add(activeSourceUrl)) return false
    tried.tries++
    activeStream?.playerSourceIdentityKey()?.let(tried.keys::add)
    removeFailedStreamFromCache()
    errorMessage = null

    nextSourceJob = scope.launch {
        PlayerStreamsRepository.loadSources(
            type = contentType ?: parentMetaType,
            videoId = video,
            season = activeSeasonNumber,
            episode = activeEpisodeNumber,
        )
        withTimeoutOrNull(OtherSourcesWaitMs) {
            PlayerStreamsRepository.sourceState.first {
                it.emptyStateReason != null || (!it.isAnyLoading && it.groups.isNotEmpty())
            }
        }
        val debrid = DebridSettingsRepository.snapshot()
        val next = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = PlayerStreamsRepository.sourceState.value.groups.flatMap { it.streams }.filter {
                it.playableDirectUrl !in tried.urls && it.playerSourceIdentityKey() !in tried.keys
            },
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = emptySet(),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            debridEnabled = debrid.canResolvePlayableLinks,
            activeResolverProviderId = debrid.activeResolverProviderId,
        )
        if (next == null) {
            PlayerStreamsRepository.stopSourcesLoading()
            errorMessage = message
            controlsVisible = !playerControlsLocked
        } else {
            next.playerSourceIdentityKey()?.let(tried.keys::add)
            switchToSource(next)
        }
    }
    return true
}
