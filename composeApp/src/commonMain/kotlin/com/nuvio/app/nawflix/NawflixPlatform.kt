package com.nuvio.app.nawflix

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import com.nuvio.app.features.home.MetaPreview

/** What Nawflix needs from the machine it runs on. The desktop app installs its own at startup. */
interface NawflixPlatform {
    fun load(key: String): String? = null
    fun save(key: String, value: String) = Unit
    fun play(cue: NawflixCue) = Unit

    /** The liquid glass of [spec], or null where the machine cannot draw it. */
    fun glassEffect(spec: GlassSpec): androidx.compose.ui.graphics.RenderEffect? = null

    var soundsEnabled: Boolean
        get() = false
        set(value) = Unit

    /** Sends the playlists to a projector running Nawflix on the same network. */
    suspend fun sendPlaylists(json: String, onStep: (ProjectorStep) -> Unit): ProjectorResult = ProjectorResult.NotFound

    /** Where to save a download: a full path, [fallback] for the usual folder, null when cancelled. */
    fun chooseDownloadFile(suggestedName: String, fallback: String): String? = fallback

    /** The folder of the last chosen download, null while none was chosen. */
    fun downloadFolder(): String? = load("download_folder")?.takeIf { it.isNotBlank() }

    /** Lets the user choose a folder. Null when cancelled. */
    fun chooseFolder(): String? = null

    /** A notification of the system; clicking it opens [folder] when there is one. */
    fun notify(title: String, message: String, folder: String? = null) = Unit

    /** Lets the user choose a Letterboxd export (.zip or watched.csv) and reads it. Null when nothing was chosen. */
    suspend fun pickLetterboxdExport(): String? = null

    /** Whether films can be read from the disks of this machine. */
    val hasDisks: Boolean
        get() = false

    /** Offers to add a disk that was just plugged. */
    @Composable
    fun DiskPrompt() = Unit

    /** Whether a plugged disk holds this title. Null when not, else what the button to correct it says. */
    @Composable
    fun diskCorrectionLabel(type: String, id: String): String? = null

    /** Lets the user say what a file of the disk really is. */
    @Composable
    fun DiskCorrection(type: String, id: String, onDismiss: () -> Unit) = Unit

    /** Shows the file of a title in the file explorer of the computer. */
    @Composable
    fun DiskFile(type: String, id: String, onDismiss: () -> Unit) = Unit

    /** The folders and files of the plugged disks, to put in a list. Null without a disk. */
    @Composable
    fun rememberDiskTree(onOpen: (MetaPreview) -> Unit): (LazyListScope.() -> Unit)? = null

    /** On the page of a title: the file it comes from, with a button to correct it. [onCorrected] gets the right title. */
    @Composable
    fun DiskNote(type: String, id: String, imdb: String?, onCorrected: (MetaPreview) -> Unit) = Unit

    @Composable
    fun DiskSettings(isTablet: Boolean) = Unit
}

enum class NawflixCue { TAB, SELECT, BACK }

enum class ProjectorStep { SEARCHING, WAITING_FOR_APPROVAL, SENDING }

sealed interface ProjectorResult {
    data class Sent(val device: String) : ProjectorResult
    data object NotFound : ProjectorResult
    data object Refused : ProjectorResult
    data object Failed : ProjectorResult
}

object Nawflix {
    var platform: NawflixPlatform = object : NawflixPlatform {}
}
