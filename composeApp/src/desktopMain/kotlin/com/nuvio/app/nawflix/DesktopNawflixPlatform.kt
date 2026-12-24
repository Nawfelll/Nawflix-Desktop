package com.nuvio.app.nawflix

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.nawflix.disk.DiskCandidate
import com.nuvio.app.nawflix.disk.DiskCorrectionDialog
import com.nuvio.app.nawflix.disk.DiskNote
import com.nuvio.app.nawflix.disk.Disks
import com.nuvio.app.nawflix.disk.ShowFileDialog
import com.nuvio.app.nawflix.disk.correctionLabel
import com.nuvio.app.nawflix.disk.rememberDiskTreeContent
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.nawflix.disk.DiskOfferDialog
import com.nuvio.app.nawflix.disk.DiskSettingsPage

internal object DesktopNawflixPlatform : NawflixPlatform {
    private val store = DesktopStorage.store("nawflix")

    override fun load(key: String): String? = store.getString(key)
    override fun save(key: String, value: String) = store.putString(key, value)
    override fun play(cue: NawflixCue) = UiSounds.play(cue)
    override var soundsEnabled by UiSounds::enabled
    override suspend fun sendPlaylists(json: String, onStep: (ProjectorStep) -> Unit) = ProjectorSender.send(json, onStep)

    override val hasDisks = true

    @Composable
    override fun DiskPrompt() = DiskOfferDialog()

    @Composable
    override fun diskCorrectionLabel(type: String, id: String): String? {
        val state by Disks.state.collectAsState()
        return remember(state, type, id) { Disks.filesBehind(state, type, id).firstOrNull()?.let { correctionLabel(it.group) } }
    }

    @Composable
    override fun DiskCorrection(type: String, id: String, onDismiss: () -> Unit) {
        // Kept as it was when opened: the title changes as soon as it is corrected.
        val matches = remember(type, id) { Disks.filesBehind(Disks.state.value, type, id) }
        if (matches.isNotEmpty()) DiskCorrectionDialog(matches, onDismiss) { onDismiss() }
    }

    @Composable
    override fun DiskFile(type: String, id: String, onDismiss: () -> Unit) =
        ShowFileDialog(remember(type, id) { Disks.filesBehind(Disks.state.value, type, id) }, onDismiss)

    @Composable
    override fun rememberDiskTree(onOpen: (MetaPreview) -> Unit): (LazyListScope.() -> Unit)? {
        val state by Disks.state.collectAsState()
        return rememberDiskTreeContent(state, onOpen)
    }

    @Composable
    override fun DiskNote(type: String, id: String, imdb: String?, onCorrected: (MetaPreview) -> Unit) =
        DiskNote(type, id, imdb) { choice: DiskCandidate -> onCorrected(MetaPreview(choice.imdb, type, choice.name, choice.poster)) }

    @Composable
    override fun DiskSettings(isTablet: Boolean) = DiskSettingsPage(isTablet)
}
