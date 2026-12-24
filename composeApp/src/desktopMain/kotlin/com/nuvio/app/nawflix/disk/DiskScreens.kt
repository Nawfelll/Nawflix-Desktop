package com.nuvio.app.nawflix.disk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.servers.ServerConnection
import com.nuvio.app.features.servers.ServerMediaKind
import com.nuvio.app.features.settings.SettingsGroup
import com.nuvio.app.features.settings.SettingsGroupDivider
import com.nuvio.app.features.settings.SettingsNavigationRow
import com.nuvio.app.features.settings.SettingsSection
import com.nuvio.app.nawflix.Field
import com.nuvio.app.nawflix.Muted
import com.nuvio.app.nawflix.NawflixButton
import com.nuvio.app.nawflix.NawflixCue
import com.nuvio.app.nawflix.Panel
import com.nuvio.app.nawflix.PickRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.KeyboardFocusManager
import java.io.File
import javax.swing.JFileChooser
import javax.swing.SwingUtilities

/** Offers to add a disk the first time it is plugged. */
@Composable
internal fun DiskOfferDialog() {
    val volume = Disks.offer.collectAsState().value ?: return
    DiskOfferDialog(volume)
}

@Composable
internal fun DiskOfferDialog(volume: DiskVolume) {
    Panel("Disque dur détecté", onDismiss = { Disks.postpone(volume) }) {
        Text(
            "Ajouter « ${volume.name} » à Nawflix ? Ses films et séries s'afficheront dans l'accueil tant qu'il est branché. " +
                "Rien n'est modifié sur le disque.",
            color = Muted,
            fontSize = 14.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NawflixButton("Ajouter", { Disks.accept(volume) }, primary = true)
            NawflixButton("Non merci", { Disks.refuse(volume) }, cue = NawflixCue.BACK)
        }
    }
}

@Composable
internal fun DiskSettingsPage(isTablet: Boolean) {
    val state by Disks.state.collectAsState()
    DiskSettingsPage(state, isTablet)
}

@Composable
internal fun DiskSettingsPage(state: DisksState, isTablet: Boolean) {
    var titlesOf by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<ServerConnection?>(null) }
    Column {
        state.disks.forEach { disk ->
            val connection = disk.connection
            SettingsSection(title = "${connection.name} · ${disk.status()}", isTablet = isTablet) {
                SettingsGroup(isTablet = isTablet) {
                    val unknown = disk.index.unknown.size
                    SettingsNavigationRow(
                        title = "Titres du disque",
                        description = if (unknown == 0) "Voir ce qui a été reconnu et corriger une erreur"
                        else count(unknown, "titre") + " à identifier",
                        icon = Icons.Rounded.Movie,
                        isTablet = isTablet,
                        onClick = { titlesOf = connection.id },
                    )
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = "Relire le disque",
                        description = "Après avoir ajouté des fichiers, ou pour rechercher les titres inconnus",
                        icon = Icons.Rounded.Sync,
                        enabled = disk.plugged && disk.reading == null,
                        isTablet = isTablet,
                        onClick = { Disks.readAgain(connection.remoteServerId) },
                    )
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = "Retirer de Nawflix",
                        description = "Les fichiers restent sur le disque. Seul Nawflix l'oublie.",
                        icon = Icons.Rounded.Delete,
                        isTablet = isTablet,
                        onClick = { removing = connection },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        SettingsSection(title = "Ajouter", isTablet = isTablet) {
            SettingsGroup(isTablet = isTablet) {
                state.others.forEach { volume ->
                    SettingsNavigationRow(
                        title = "Ajouter « ${volume.name} »",
                        description = "Afficher ses films et séries dans l'accueil (${volume.root.path.take(2)})",
                        icon = Icons.Rounded.Storage,
                        isTablet = isTablet,
                        onClick = { Disks.accept(volume) },
                    )
                    SettingsGroupDivider(isTablet = isTablet)
                }
                SettingsNavigationRow(
                    title = "Choisir un dossier",
                    description = "Si ton disque n'apparaît pas, ou si tes films sont dans un dossier de cet ordinateur",
                    icon = Icons.Rounded.CreateNewFolder,
                    isTablet = isTablet,
                    onClick = { chooseFolder(Disks::addFolder) },
                )
            }
        }
    }

    state.disks.firstOrNull { it.connection.id == titlesOf }?.let { disk -> DiskTitlesDialog(disk) { titlesOf = null } }
    removing?.let { connection ->
        Panel("Retirer « ${connection.name} » ?", onDismiss = { removing = null }) {
            Text("Les fichiers restent sur le disque. Seul Nawflix l'oublie.", color = Muted, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NawflixButton("Retirer", {
                    removing = null
                    Disks.remove(connection)
                }, primary = true)
                NawflixButton("Annuler", { removing = null }, cue = NawflixCue.BACK)
            }
        }
    }
}

/** Every title of the disk, the ones to identify first. Choosing one lets the user say what it is. */
@Composable
internal fun DiskTitlesDialog(disk: DiskState, onDismiss: () -> Unit) {
    var correcting by remember { mutableStateOf<DiskGroup?>(null) }
    val group = correcting
    if (group != null) {
        DiskCorrectionDialog(listOf(DiskMatch(disk.connection.remoteServerId, group)), onDismiss = { correcting = null }) { correcting = null }
        return
    }
    var filter by remember { mutableStateOf("") }
    val wanted = DiskNames.normalize(filter)
    fun List<DiskGroup>.matching() = filter { group ->
        wanted.isEmpty() || wanted in DiskNames.normalize(group.name) || wanted in DiskNames.normalize(group.files.first().name)
    }
    val unknown = remember(disk.index, wanted) { disk.index.unknown.matching() }
    val known = remember(disk.index, wanted) {
        disk.index.groups.filter { it.title != null }.sortedBy { DiskNames.normalize(it.name) }.matching()
    }
    Panel("Titres de « ${disk.connection.name} »", onDismiss, width = 640.dp) {
        Text("Choisis un titre pour dire de quel film ou de quelle série il s'agit.", color = Muted, fontSize = 14.sp)
        Field(filter, { filter = it }, "Chercher sur le disque")
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            section("À identifier", unknown) { correcting = it }
            section("Reconnus", known) { correcting = it }
            if (unknown.isEmpty() && known.isEmpty()) item { Text("Aucun titre", color = Muted, fontSize = 14.sp) }
        }
        NawflixButton("Fermer", onDismiss, primary = true)
    }
}

private fun LazyListScope.section(title: String, groups: List<DiskGroup>, onClick: (DiskGroup) -> Unit) {
    if (groups.isEmpty()) return
    item(key = title) { Text(title, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(12.dp)) }
    items(groups, key = { "$title|${it.key}" }) { group ->
        val files = group.files
        PickRow(
            title = listOfNotNull(group.name, group.title?.year?.let { "($it)" }).joinToString(" "),
            subtitle = files.first().name + if (files.size > 1) " · ${files.size} fichiers" else "",
            image = group.title?.poster,
        ) { onClick(group) }
    }
}

/** Every film or series with that name: the user picks the one on the disk by its picture and year. */
@Composable
private fun IdentifyDialog(
    match: DiskMatch,
    onDismiss: () -> Unit,
    file: DiskFile? = null,
    onCorrected: (DiskCandidate) -> Unit,
) {
    val group = match.group
    val scope = rememberCoroutineScope()
    var text by remember(group.key) { mutableStateOf(group.files.first().title) }
    var results by remember(group.key) { mutableStateOf<List<DiskCandidate>>(emptyList()) }
    var message by remember(group.key) { mutableStateOf<String?>("Recherche…") }
    LaunchedEffect(group.key, text) {
        val wanted = text.trim()
        if (wanted.isEmpty()) return@LaunchedEffect
        delay(350)
        message = "Recherche…"
        try {
            results = namesakesFirst(Disks.search(group.kind, wanted), listOfNotNull(wanted, group.title?.name)).take(MAX_RESULTS)
            message = if (results.isEmpty()) "Rien trouvé. Essaie un autre nom." else null
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            results = emptyList()
            message = "La recherche n'a pas marché. Vérifie la connexion Internet."
        }
    }
    Panel(if (group.title == null) "C'est quoi ?" else "Choisis le bon titre", onDismiss, width = 600.dp) {
        Text("Fichier : ${(file ?: group.files.first()).name}", color = Muted, fontSize = 14.sp)
        Field(text, { text = it }, "Nom, avec l'année si tu la connais")
        message?.let { Text(it, color = Muted, fontSize = 14.sp) }
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(results, key = { it.imdb }) { choice ->
                val current = choice.imdb == group.title?.imdb
                PickRow(
                    choice.name,
                    listOfNotNull(choice.year?.toString() ?: "Année inconnue", "choisi actuellement".takeIf { current }).joinToString(" · "),
                    choice.poster,
                ) {
                    if (current) onDismiss() else scope.launch {
                        Disks.identify(match.diskId, group, choice, file)
                        onCorrected(choice)
                    }
                }
            }
        }
        NawflixButton("Annuler", onDismiss, cue = NawflixCue.BACK)
    }
}

/** The search order, except that titles called exactly like the file come first. */
internal fun namesakesFirst(results: List<DiskCandidate>, names: List<String>): List<DiskCandidate> {
    val wanted = names.mapTo(hashSetOf(), DiskNames::normalize)
    return results.distinctBy { it.imdb }.sortedByDescending { DiskNames.normalize(it.name) in wanted }
}

/** Asks which file is wrong when there are several, then what it really is. */
@Composable
internal fun DiskCorrectionDialog(matches: List<DiskMatch>, onDismiss: () -> Unit, onCorrected: (DiskCandidate) -> Unit) {
    var chosen by remember { mutableStateOf(matches.singleOrNull { it.files.size == 1 }?.let { it to null as DiskFile? }) }
    chosen?.let { (match, file) ->
        IdentifyDialog(match, onDismiss, file, onCorrected)
        return
    }
    Panel("Quel fichier est mal reconnu ?", onDismiss, width = 600.dp) {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            matches.forEach { match ->
                val all = match.group.files
                if (match.files.size != 1) {
                    item { PickRow("Les ${all.size} fichiers", all.joinToString(", ") { it.name }, null) { chosen = match to null } }
                }
                items(match.files) { file ->
                    val whole = match.files.size == 1
                    PickRow(
                        if (whole && all.size > 1) match.group.files.first().title else file.name,
                        if (whole && all.size > 1) "${all.size} fichiers" else file.path.substringBeforeLast('/', ""),
                        null,
                    ) { chosen = match to file.takeUnless { whole } }
                }
            }
        }
        NawflixButton("Annuler", onDismiss, cue = NawflixCue.BACK)
    }
}

/** What can be corrected apart: each film, but a series only as a whole. */
private val DiskMatch.files: List<DiskFile>
    get() = if (group.kind == ServerMediaKind.MOVIE) group.files else group.files.take(1)

/** On the page of a title that is on a disk: the file it comes from, and the way out when it is the wrong title. */
@Composable
internal fun DiskNote(type: String, id: String, imdb: String?, onCorrected: (DiskCandidate) -> Unit) {
    val state by Disks.state.collectAsState()
    DiskNote(remember(state, type, id, imdb) { Disks.filesBehind(state, type, id, imdb) }, onCorrected)
}

@Composable
internal fun DiskNote(matches: List<DiskMatch>, onCorrected: (DiskCandidate) -> Unit) {
    var correcting by remember { mutableStateOf<List<DiskMatch>?>(null) }
    // Kept as it was when opened: the title leaves this page as soon as it is corrected.
    correcting?.let { opened ->
        DiskCorrectionDialog(opened, onDismiss = { correcting = null }) { choice ->
            correcting = null
            onCorrected(choice)
        }
    }
    var showing by remember { mutableStateOf<List<DiskMatch>?>(null) }
    showing?.let { opened -> ShowFileDialog(opened) { showing = null } }
    val first = matches.firstOrNull() ?: return
    val count = matches.sumOf { it.group.files.size }
    Row(
        Modifier.padding(top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Sur ton disque : " + if (count == 1) first.group.files.first().name else "$count fichiers",
            color = Muted,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        NawflixButton("Voir le fichier", { showing = matches })
        NawflixButton(correctionLabel(first.group), { correcting = matches })
    }
}

/** Opens the file explorer on the file of a title. Asks which one first when a film has several. */
@Composable
internal fun ShowFileDialog(matches: List<DiskMatch>, onDismiss: () -> Unit) {
    val places = remember(matches) {
        matches.flatMap { match ->
            val files = match.group.files
            val paths = if (match.group.kind == ServerMediaKind.MOVIE) files.map { it.path } else listOf(placeOf(files))
            paths.map { match.diskId to it }
        }
    }
    val only = places.singleOrNull()
    if (only != null || places.isEmpty()) {
        LaunchedEffect(Unit) {
            only?.let { (diskId, path) -> Disks.showFile(diskId, path) }
            onDismiss()
        }
        return
    }
    Panel("Quel fichier ?", onDismiss, width = 600.dp) {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(places) { (diskId, path) ->
                PickRow(path.substringAfterLast('/'), path.substringBeforeLast('/', ""), null) {
                    onDismiss()
                    Disks.showFile(diskId, path)
                }
            }
        }
        NawflixButton("Annuler", onDismiss, cue = NawflixCue.BACK)
    }
}

internal fun correctionLabel(group: DiskGroup): String = when {
    group.title == null -> "C'est quoi ?"
    group.kind == ServerMediaKind.SERIES -> "Mauvaise série ?"
    else -> "Mauvais film ?"
}

private fun DiskState.status(): String = when {
    !plugged -> "non branché"
    reading != null && reading.total > 0 -> "recherche des titres : ${reading.done} sur ${reading.total}"
    reading != null -> "lecture en cours…"
    else -> count(films, "film") + ", " + count(series, "série")
}

private fun chooseFolder(onChosen: (File) -> Unit) = SwingUtilities.invokeLater {
    val chooser = JFileChooser().apply {
        dialogTitle = "Où sont tes films ?"
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        approveButtonText = "Choisir"
    }
    val window = KeyboardFocusManager.getCurrentKeyboardFocusManager().activeWindow
    if (chooser.showOpenDialog(window) == JFileChooser.APPROVE_OPTION) onChosen(chooser.selectedFile)
}

private const val MAX_RESULTS = 20
