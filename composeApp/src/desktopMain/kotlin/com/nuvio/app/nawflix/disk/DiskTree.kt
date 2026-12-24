package com.nuvio.app.nawflix.disk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.nuvio
import com.nuvio.app.core.ui.secondaryClickAt
import com.nuvio.app.core.ui.themePalette
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.servers.ServerItemRef
import com.nuvio.app.features.servers.ServerMediaKind
import com.nuvio.app.nawflix.Muted
import com.nuvio.app.nawflix.NawflixButton

/** A folder of the disk with the videos below it. [path] is empty for the disk itself. */
internal class DiskFolder(val path: String, val folders: List<DiskFolder>, val files: List<DiskFile>) {
    val count: Int = files.size + folders.sumOf { it.count }
}

internal sealed interface TreeRow {
    val key: String
    val depth: Int

    data class Folder(val disk: DiskState, val folder: DiskFolder, val open: Boolean, override val depth: Int) : TreeRow {
        override val key = folderKey(disk, folder.path)
        val name = folder.path.substringAfterLast('/').ifEmpty { disk.connection.name }
    }

    data class File(val disk: DiskState, val file: DiskFile, override val depth: Int) : TreeRow {
        override val key = "file|${disk.connection.id}|${file.path}"
    }
}

private fun folderKey(disk: DiskState, path: String) = "folder|${disk.connection.id}|$path"

internal fun folderTree(files: List<DiskFile>, path: String = "", depth: Int = 0): DiskFolder {
    val (here, below) = files.partition { it.path.count { char -> char == '/' } == depth }
    val folders = below.groupBy { it.path.split('/', limit = depth + 2)[depth] }
        .map { (name, inside) -> folderTree(inside, if (path.isEmpty()) name else "$path/$name", depth + 1) }
    return DiskFolder(path, folders.sortedBy { sortKey(it.path) }, here.sortedBy { sortKey(it.path) })
}

/** "Episode 2" comes before "Episode 10", as in the file explorer. */
private fun sortKey(path: String): String =
    DiskNames.normalize(path.substringAfterLast('/')).replace(Regex("""\d+""")) { it.value.padStart(8, '0') }

/** The rows on screen. The disk itself is open at first, the folders are closed: [toggled] holds the ones that were clicked. */
internal fun treeRows(disk: DiskState, root: DiskFolder, toggled: Set<String>): List<TreeRow> = buildList {
    fun add(folder: DiskFolder, depth: Int) {
        val open = folder.path.isEmpty() != (folderKey(disk, folder.path) in toggled)
        add(TreeRow.Folder(disk, folder, open, depth))
        if (!open) return
        folder.folders.forEach { add(it, depth + 1) }
        folder.files.forEach { add(TreeRow.File(disk, it, depth + 1)) }
    }
    add(root, 0)
}

private fun DiskFolder.all(): List<DiskFolder> = listOf(this) + folders.flatMap { it.all() }

/** Kept while the app is open, so coming back from the page of a film finds the same folders open. */
private var toggled by mutableStateOf(emptySet<String>())

/** The folders and files of the plugged disks, as in a file explorer. Null when there is no disk. */
@Composable
internal fun rememberDiskTreeContent(state: DisksState, onOpen: (MetaPreview) -> Unit): (LazyListScope.() -> Unit)? {
    val disks = state.disks.filter { it.plugged }
    val trees = remember(disks) { disks.map { it to folderTree(it.index.files) } }
    var correcting by remember { mutableStateOf<DiskMatch?>(null) }
    correcting?.let { match -> DiskCorrectionDialog(listOf(match), onDismiss = { correcting = null }) { correcting = null } }
    if (disks.isEmpty()) return null
    val rows = remember(trees, toggled) { trees.flatMap { (disk, root) -> treeRows(disk, root, toggled) } }
    val folders = trees.flatMap { (disk, root) -> root.all().filter { it.path.isNotEmpty() }.map { folderKey(disk, it.path) } }
    val allOpen = folders.isNotEmpty() && toggled.containsAll(folders)
    return {
        item(key = "disk-tree-actions") {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                NawflixButton(if (allOpen) "Tout replier" else "Tout déplier", { toggled = if (allOpen) emptySet() else folders.toSet() })
            }
        }
        items(rows, key = { it.key }) { row ->
            when (row) {
                is TreeRow.Folder -> FolderRow(row)
                is TreeRow.File -> FileRow(row, onOpen) { correcting = it }
            }
        }
        item(key = "disk-tree-end") { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun FolderRow(row: TreeRow.Folder) = TreeLine(
    depth = row.depth,
    chevron = row.open,
    icon = when {
        row.folder.path.isEmpty() -> Icons.Rounded.Storage
        row.open -> Icons.Rounded.FolderOpen
        else -> Icons.Rounded.Folder
    },
    name = row.name,
    detail = null,
    end = count(row.folder.count, "vidéo"),
    actions = listOf("Ouvrir le dossier" to { Disks.showFile(row.disk.connection.remoteServerId, row.folder.path) }),
    onClick = { toggled = if (row.key in toggled) toggled - row.key else toggled + row.key },
)

@Composable
private fun FileRow(row: TreeRow.File, onOpen: (MetaPreview) -> Unit, onCorrect: (DiskMatch) -> Unit) {
    val group = remember(row.disk.index, row.file) {
        val key = row.disk.index.keyOf(row.file)
        row.disk.index.groups.first { it.key == key }
    }
    val diskId = row.disk.connection.remoteServerId
    TreeLine(
        depth = row.depth,
        chevron = null,
        icon = Icons.Rounded.Movie,
        name = row.file.name,
        detail = group.title?.let { title -> listOfNotNull(title.name, title.year?.let { "($it)" }).joinToString(" ") } ?: "À identifier",
        end = DiskProvider.sizeLabel(row.file.size),
        actions = listOf(
            "Ouvrir la fiche" to { onOpen(group.preview(row.disk)) },
            "Voir le fichier" to { Disks.showFile(diskId, row.file.path) },
            correctionLabel(group) to { onCorrect(DiskMatch(diskId, group)) },
        ),
        onClick = { onOpen(group.preview(row.disk)) },
    )
}

internal fun DiskGroup.preview(disk: DiskState): MetaPreview {
    val id = title?.imdb ?: ServerItemRef(disk.connection.id, DiskProvider.unknownId(this)).encode()
    return MetaPreview(id, kind.contentType, name, title?.poster)
}

/** The screen leaves [gap] between its items: made for posters, too wide for the lines of a list of files. */
private fun Modifier.closeUp(gap: Dp): Modifier = layout { measurable, constraints ->
    val line = measurable.measure(constraints)
    val extra = gap.roundToPx().coerceAtMost(line.height)
    layout(line.width, line.height - extra) { line.place(0, -extra / 2) }
}

@Composable
private fun TreeLine(
    depth: Int,
    chevron: Boolean?,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    name: String,
    detail: String?,
    end: String,
    actions: List<Pair<String, () -> Unit>>,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    var menuAt by remember { mutableStateOf<Offset?>(null) }
    val density = LocalDensity.current
    val gap = MaterialTheme.nuvio.spacing.listGap
    Box(Modifier.closeUp(gap).padding(horizontal = 16.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .hoverable(source)
                .background(if (hovered || menuAt != null) Color.White.copy(alpha = .1f) else Color.Transparent)
                .clickable(source, indication = null, onClick = onClick)
                .secondaryClickAt { menuAt = it }
                .padding(start = 8.dp + 24.dp * depth, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (chevron == null) {
                Spacer(Modifier.width(20.dp))
            } else {
                Icon(
                    if (chevron) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = if (chevron) "Replier" else "Déplier",
                    tint = Muted,
                    modifier = Modifier.size(20.dp),
                )
            }
            Icon(icon, null, tint = if (chevron != null) MaterialTheme.themePalette.secondary else Muted, modifier = Modifier.size(20.dp))
            Text(
                name,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = if (chevron != null) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (detail != null) {
                Text(detail, color = Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(.6f))
            }
            Text(end, color = Muted, fontSize = 13.sp, maxLines = 1)
        }
        menuAt?.let { at ->
            Box(Modifier.padding(start = with(density) { at.x.coerceAtLeast(0f).toDp() })) {
                DropdownMenu(expanded = true, onDismissRequest = { menuAt = null }, offset = DpOffset(0.dp, 0.dp)) {
                    actions.forEach { (label, action) ->
                        DropdownMenuItem(text = { Text(label, fontSize = 14.sp) }, onClick = {
                            menuAt = null
                            action()
                        })
                    }
                }
            }
        }
    }
}
