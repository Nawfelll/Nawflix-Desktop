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
    override fun glassEffect(spec: GlassSpec) = liquidGlassEffect(spec)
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

    override fun chooseDownloadFile(suggestedName: String, fallback: String): String? {
        val dialog = java.awt.FileDialog(null as java.awt.Frame?, "Enregistrer sous", java.awt.FileDialog.SAVE)
        downloadFolder()?.let { dialog.directory = it }
        dialog.file = suggestedName
        dialog.isVisible = true
        val name = dialog.file ?: return null
        val folder = dialog.directory ?: return null
        save("download_folder", folder)
        // A name typed without its extension still has to open in a player.
        val extension = "." + suggestedName.substringAfterLast('.')
        val complete = if (name.contains('.')) name else name + extension
        return java.io.File(folder, complete).absolutePath
    }

    override fun chooseFolder(): String? {
        val chooser = javax.swing.JFileChooser(downloadFolder()).apply {
            dialogTitle = "Choisir le dossier"
            fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY
        }
        if (chooser.showSaveDialog(null) != javax.swing.JFileChooser.APPROVE_OPTION) return null
        return chooser.selectedFile.absolutePath.also { save("download_folder", it) }
    }

    private var trayIcon: java.awt.TrayIcon? = null
    private var notifiedFolder: String? = null

    override fun notify(title: String, message: String, folder: String?) {
        if (!java.awt.SystemTray.isSupported()) return
        runCatching {
            val icon = trayIcon ?: java.awt.TrayIcon(trayImage(), "Nawflix").also { created ->
                created.isImageAutoSize = true
                created.addActionListener {
                    notifiedFolder?.let { runCatching { java.awt.Desktop.getDesktop().open(java.io.File(it)) } }
                }
                java.awt.SystemTray.getSystemTray().add(created)
                trayIcon = created
            }
            notifiedFolder = folder
            icon.displayMessage(title, message, java.awt.TrayIcon.MessageType.INFO)
        }
    }

    /** A pink dot, so that the notification is recognised. */
    private fun trayImage(): java.awt.Image {
        val image = java.awt.image.BufferedImage(32, 32, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        graphics.color = java.awt.Color(0xF4A6C6)
        graphics.fillOval(2, 2, 28, 28)
        graphics.dispose()
        return image
    }

    override suspend fun pickLetterboxdExport(): String? {
        var chosen: java.io.File? = null
        javax.swing.SwingUtilities.invokeAndWait {
            val dialog = java.awt.FileDialog(null as java.awt.Frame?, "Export Letterboxd", java.awt.FileDialog.LOAD)
            dialog.isVisible = true
            chosen = dialog.file?.let { java.io.File(dialog.directory, it) }
        }
        val file = chosen ?: return null
        if (!file.name.endsWith(".zip", ignoreCase = true)) return file.readText()
        return java.util.zip.ZipFile(file).use { zip ->
            zip.getEntry("watched.csv")?.let { entry -> zip.getInputStream(entry).bufferedReader().readText() }.orEmpty()
        }
    }
}
