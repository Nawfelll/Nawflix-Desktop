package com.nuvio.app.nawflix

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.downloads.DownloadEnqueueResult
import com.nuvio.app.features.downloads.DownloadStatus
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.player.PlayerStreamsRepository
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Downloads a season, one episode after the other. Goes on while the app stays open. */
object SeasonDownload {
    private const val SOURCES_TIMEOUT = 45_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _status = MutableStateFlow<String?>(null)
    val status = _status.asStateFlow()
    private var job: Job? = null

    val running: Boolean get() = job?.isActive == true

    fun stop() {
        job?.cancel()
        _status.value = "Saison arrêtée. L'épisode en cours continue dans Téléchargements."
    }

    fun start(meta: MetaDetails, season: Int, episodes: List<MetaVideo>) {
        if (running) return
        val folder = Nawflix.platform.chooseFolder() ?: return
        job = scope.launch {
            var done = 0
            var failed = 0
            var preferred: String? = null
            for (video in episodes) {
                val number = video.episode ?: continue
                _status.value = "Saison $season : épisode $number (${done + failed + 1} sur ${episodes.size})…"
                if (DownloadsRepository.findPlayableDownload(meta.id, season, number, video.id) != null) {
                    done++
                    continue
                }
                val stream = try {
                    source(meta.type, video, season, number, preferred)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    null
                }
                if (stream == null) {
                    failed++
                    continue
                }
                preferred = stream.addonId
                val result = DownloadsRepository.enqueueFromStream(
                    contentType = meta.type,
                    videoId = video.id,
                    parentMetaId = meta.id,
                    parentMetaType = meta.type,
                    title = meta.name,
                    logo = meta.logo,
                    poster = meta.poster,
                    background = meta.background,
                    seasonNumber = season,
                    episodeNumber = number,
                    episodeTitle = video.title,
                    episodeThumbnail = video.thumbnail,
                    stream = stream,
                    folder = folder,
                )
                if (result != DownloadEnqueueResult.Started && result != DownloadEnqueueResult.Replaced) {
                    failed++
                    continue
                }
                val ended = DownloadsRepository.uiState.first { state ->
                    state.items.firstOrNull { it.videoId == video.id }?.status != DownloadStatus.Downloading
                }
                if (ended.items.firstOrNull { it.videoId == video.id }?.status == DownloadStatus.Completed) done++
                else failed++
            }
            _status.value = "Saison $season : $done épisodes téléchargés, $failed en échec."
            Nawflix.platform.notify("Saison $season terminée", "${meta.name} : $done épisodes prêts.", folder)
        }
    }

    /** The first source of the episode that gives a file, from the same extension as the one before if it can. */
    private suspend fun source(type: String, video: MetaVideo, season: Int, episode: Int, preferred: String?): StreamItem? {
        PlayerStreamsRepository.loadDownloadStreams(type, video.id, season, episode)
        withTimeoutOrNull(SOURCES_TIMEOUT) {
            delay(500)
            PlayerStreamsRepository.downloadStreamsState.first { !it.isAnyLoading }
        }
        val streams = PlayerStreamsRepository.downloadStreamsState.value.groups.flatMap { it.streams }
        val ordered = streams.sortedByDescending { it.addonId == preferred }
        for (stream in ordered.take(8)) {
            if (DirectDebridPlaybackResolver.shouldResolveToPlayableStream(stream)) {
                val resolved = DirectDebridPlaybackResolver.resolveToPlayableStream(stream, season, episode)
                if (resolved is DirectDebridPlayableResult.Success && resolved.stream.playableDirectUrl != null) {
                    return resolved.stream
                }
            } else {
                val url = stream.playableDirectUrl
                // A list of small pieces (m3u8) cannot be saved as a file.
                if (url != null && url.startsWith("http") && !url.substringBefore('?').endsWith(".m3u8")) return stream
            }
        }
        return null
    }
}

@Composable
fun SeasonDownloadButton(meta: MetaDetails) {
    val today = CurrentDateProvider.todayIsoDate()
    val seasons = remember(meta.videos) {
        meta.videos
            .filter { (it.season ?: 0) > 0 && it.episode != null && (it.released?.take(10) ?: "") <= today }
            .groupBy { it.season!! }
            .entries.sortedBy { it.key }
            .map { (season, videos) -> season to videos.sortedBy { it.episode } }
    }
    if (seasons.isEmpty()) return
    val status by SeasonDownload.status.collectAsState()
    var choosing by remember { mutableStateOf(false) }
    Column(Modifier.padding(vertical = 8.dp)) {
        NawflixButton(
            if (SeasonDownload.running) "Arrêter le téléchargement de la saison" else "Télécharger une saison",
            { if (SeasonDownload.running) SeasonDownload.stop() else choosing = true },
        )
        status?.let { Text(it, color = Muted, fontSize = 13.sp) }
    }
    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text("Quelle saison ?") },
            text = {
                Column {
                    seasons.forEach { (season, videos) ->
                        TextButton(onClick = {
                            choosing = false
                            SeasonDownload.start(meta, season, videos)
                        }) { Text("Saison $season (${videos.size} épisodes)") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choosing = false }) { Text("Annuler") } },
        )
    }
}
