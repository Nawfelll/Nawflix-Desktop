package com.nuvio.app.nawflix

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.themePalette
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.homeSectionHorizontalPaddingForWidth

private val CardShape = RoundedCornerShape(14.dp)

/** Home-made channels: start one and Nawflix plays random episodes one after another, like a TV channel. */
@Composable
internal fun PlaylistsScreen(
    topPadding: Dp,
    onPlay: (id: String, inOrder: Boolean) -> Unit,
    onTitleClick: ((MetaPreview) -> Unit)?,
) {
    val playlists by remember {
        PlaylistRepository.ensureLoaded()
        PlaylistRepository.playlists
    }.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    val open = playlists.firstOrNull { it.id == openId }

    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.themePalette.background)) {
        val side = homeSectionHorizontalPaddingForWidth(maxWidth.value)
        val padding = PaddingValues(start = side, end = side, top = topPadding, bottom = 48.dp)
        if (open == null) {
            Overview(playlists, padding, { openId = it }, { onPlay(it, false) }, { creating = true }, { sending = true })
        } else {
            Detail(open, playlists, padding, { openId = null }, { openId = it }, onPlay, onTitleClick)
        }
    }

    if (creating) {
        NameDialog("Nouvelle playlist", "", "Créer", { creating = false }) { name ->
            openId = PlaylistRepository.create(name)
            creating = false
        }
    }
    if (sending) SendDialog { sending = false }
}

@Composable
private fun Overview(
    playlists: List<Playlist>,
    padding: PaddingValues,
    onOpen: (String) -> Unit,
    onPlay: (String) -> Unit,
    onCreate: () -> Unit,
    onSend: () -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(300.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Playlists", color = Color.White, style = MaterialTheme.typography.displayLarge)
                    Text(
                        "Lance une playlist : les épisodes s'enchaînent tout seuls, comme à la télé.",
                        color = Muted,
                        fontSize = 14.sp,
                    )
                }
                NawflixButton("Nouvelle playlist", onCreate, icon = Icons.Rounded.Add, primary = playlists.isEmpty())
                NawflixButton(
                    "Envoyer les playlists",
                    onSend,
                    icon = Icons.AutoMirrored.Rounded.Send,
                    enabled = playlists.isNotEmpty(),
                )
            }
        }
        if (playlists.isEmpty()) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Crée ta première playlist, puis ajoute-lui des films, des séries ou d'autres playlists.",
                    color = Muted,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
        }
        items(playlists, key = { it.id }) { playlist ->
            PlaylistCard(playlist, remember(playlists, playlist.id) { playlists.titlesOf(playlist.id) }, onOpen, onPlay)
        }
    }
}

@Composable
private fun PlaylistCard(playlist: Playlist, titles: List<PlaylistItem>, onOpen: (String) -> Unit, onPlay: (String) -> Unit) {
    val accent = MaterialTheme.themePalette.secondary
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Column(
        Modifier
            .softSurface(24.dp, Color.White.copy(alpha = if (hovered) .09f else .035f))
            .hoverable(source)
            .clickable(interactionSource = null, indication = null) {
                Nawflix.platform.play(NawflixCue.SELECT)
                onOpen(playlist.id)
            }
            .then(if (Glass.on) Modifier.padding(12.dp) else Modifier),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(CardShape)
                .background(MaterialTheme.themePalette.backgroundElevated)
                .then(if (hovered) Modifier.border(2.5.dp, accent, CardShape) else Modifier),
        ) {
            Row(Modifier.fillMaxSize()) {
                titles.take(3).forEach { item ->
                    AsyncImage(
                        item.poster ?: item.background,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
            if (titles.isEmpty()) {
                Icon(
                    Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = null,
                    tint = Muted,
                    modifier = Modifier.align(Alignment.Center).size(44.dp),
                )
            } else if (hovered) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .45f)))
                RoundIcon(Icons.Rounded.PlayArrow, "Lancer ${playlist.name}", Modifier.align(Alignment.Center), size = 58.dp) {
                    onPlay(playlist.id)
                }
            }
        }
        Text(
            playlist.name,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 10.dp),
        )
        Text(titleCount(playlist), color = Muted, fontSize = 13.sp)
    }
}

@Composable
private fun Detail(
    playlist: Playlist,
    playlists: List<Playlist>,
    padding: PaddingValues,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onPlay: (id: String, inOrder: Boolean) -> Unit,
    onTitleClick: ((MetaPreview) -> Unit)?,
) {
    var adding by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var choosingSeasons by remember { mutableStateOf(false) }
    val series = playlist.items.filter { !it.isPlaylist && !it.isMovie }
    val playable = remember(playlists, playlist.id) { playlists.titlesOf(playlist.id).isNotEmpty() }
    var extras by remember(playlist.id) { mutableStateOf(emptyList<MetaPreview>()) }
    // Loaded when the playlist opens: adding or refusing a title only removes its card.
    LaunchedEffect(playlist.id, playable) { extras = if (playable) PlaylistExtras.suggest(playlist.id) else emptyList() }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = padding,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    RoundIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour", quiet = true, cue = NawflixCue.BACK, onClick = onBack)
                    Column {
                        Text(
                            playlist.name,
                            color = Color.White,
                            style = MaterialTheme.typography.displayLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(titleCount(playlist), color = Muted, fontSize = 14.sp)
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NawflixButton(
                        "Lancer au hasard",
                        { onPlay(playlist.id, false) },
                        icon = Icons.Rounded.Shuffle,
                        primary = true,
                        enabled = playable,
                    )
                    NawflixButton(
                        "Lancer dans l'ordre",
                        { onPlay(playlist.id, true) },
                        icon = Icons.Rounded.PlayArrow,
                        enabled = playable,
                    )
                    if (series.isNotEmpty()) {
                        NawflixButton("Changer les saisons", { choosingSeasons = true }, icon = Icons.Rounded.Checklist)
                    }
                    NawflixButton(
                        if (playlist.discovery) "Découverte : oui" else "Découverte : non",
                        { PlaylistRepository.setDiscovery(playlist.id, !playlist.discovery) },
                        icon = Icons.Rounded.AutoAwesome,
                    )
                    NawflixButton("Ajouter", { adding = true }, icon = Icons.Rounded.Add)
                    NawflixButton("Renommer", { renaming = true }, icon = Icons.Rounded.Edit)
                    NawflixButton("Supprimer", { deleting = true }, icon = Icons.Rounded.Delete)
                }
            }
        }
        items(playlist.items, key = { it.key }) { item ->
            TitleCard(
                item = item,
                onOpen = {
                    if (item.isPlaylist) onOpen(item.id)
                    else onTitleClick?.invoke(MetaPreview(item.id, item.type, item.name, poster = item.poster, banner = item.background))
                },
                onRemove = { PlaylistRepository.toggle(playlist.id, item) },
            )
        }
        if (extras.isNotEmpty()) {
            item(key = "extras-title", span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = 28.dp)) {
                    Text("Petits plus", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text("Clique sur + pour l'ajouter à la playlist, sur × si ce n'est pas pour toi.", color = Muted, fontSize = 13.sp)
                }
            }
            items(extras, key = { "extra-" + it.type + ":" + it.id }) { preview ->
                val item = preview.toPlaylistItem()
                TitleCard(
                    item = item,
                    onOpen = { onTitleClick?.invoke(preview) },
                    onRemove = {
                        extras = extras - preview
                        PlaylistExtras.refuse(item.key)
                    },
                    onAdd = {
                        extras = extras - preview
                        PlaylistRepository.toggle(playlist.id, item)
                    },
                )
            }
        }
    }

    if (adding) AddTitlesDialog(playlist, playlists) { adding = false }
    if (choosingSeasons) SeasonsDialog(playlist.id, series) { choosingSeasons = false }
    if (renaming) {
        NameDialog("Renommer la playlist", playlist.name, "Renommer", { renaming = false }) { name ->
            PlaylistRepository.rename(playlist.id, name)
            renaming = false
        }
    }
    if (deleting) {
        Panel("Supprimer « ${playlist.name} » ?", { deleting = false }) {
            Text("Les films et séries restent dans Nawflix, seule la playlist disparaît de ce PC.", color = Muted, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NawflixButton("Supprimer", {
                    deleting = false
                    onBack()
                    PlaylistRepository.delete(playlist.id)
                }, primary = true)
                NawflixButton("Annuler", { deleting = false }, cue = NawflixCue.BACK)
            }
        }
    }
}

@Composable
private fun TitleCard(item: PlaylistItem, onOpen: () -> Unit, onRemove: () -> Unit, onAdd: (() -> Unit)? = null) {
    val palette = MaterialTheme.themePalette
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Column(Modifier.hoverable(source).clickable(interactionSource = null, indication = null, onClick = onOpen)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(CardShape)
                .background(palette.backgroundElevated)
                .then(if (hovered) Modifier.border(2.5.dp, palette.secondary, CardShape) else Modifier),
        ) {
            if (item.isPlaylist) {
                Icon(
                    Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = null,
                    tint = palette.secondary,
                    modifier = Modifier.align(Alignment.Center).size(48.dp),
                )
            } else {
                AsyncImage(item.poster ?: item.background, item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            if (hovered) {
                RoundIcon(
                    Icons.Rounded.Close,
                    "Retirer ${item.name}",
                    Modifier.align(Alignment.TopEnd).padding(8.dp),
                    size = 32.dp,
                    cue = NawflixCue.BACK,
                    onClick = onRemove,
                )
            }
            if (onAdd != null) {
                RoundIcon(
                    Icons.Rounded.Add,
                    "Ajouter ${item.name}",
                    Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    size = 36.dp,
                    onClick = onAdd,
                )
            }
        }
        Text(
            item.name,
            color = Color.White.copy(alpha = .85f),
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
private fun RoundIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    quiet: Boolean = false,
    cue: NawflixCue = NawflixCue.SELECT,
    onClick: () -> Unit,
) {
    val palette = MaterialTheme.themePalette
    Box(
        modifier
            .size(size)
            .then(if (quiet) Modifier.softSurface(size / 2, PaleGlass) else Modifier)
            .clip(CircleShape)
            .background(if (!quiet) palette.secondary else if (Glass.on) Color.Transparent else Color.White.copy(alpha = .12f))
            .clickable {
                Nawflix.platform.play(cue)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (quiet) Color.White else palette.onSecondary, modifier = Modifier.size(size * .55f))
    }
}

/** Finds the projector on the Wi-Fi and gives it the playlists of this computer. */
@Composable
private fun SendDialog(onDismiss: () -> Unit) {
    var attempt by remember { mutableStateOf(0) }
    var step by remember { mutableStateOf(ProjectorStep.SEARCHING) }
    var result by remember { mutableStateOf<ProjectorResult?>(null) }
    LaunchedEffect(attempt) {
        result = null
        step = ProjectorStep.SEARCHING
        result = Nawflix.platform.sendPlaylists(PlaylistRepository.export()) { step = it }
    }
    Panel("Envoyer les playlists", onDismiss) {
        val current = result
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (current == null) CircularProgressIndicator(Modifier.size(24.dp), color = MaterialTheme.themePalette.secondary)
            Text(
                when (current) {
                    null -> when (step) {
                        ProjectorStep.SEARCHING -> "Je cherche ton téléviseur sur le Wi-Fi…"
                        ProjectorStep.WAITING_FOR_APPROVAL -> "Téléviseur trouvé. Accepte ce PC sur l'écran du téléviseur."
                        ProjectorStep.SENDING -> "Envoi en cours…"
                    }
                    is ProjectorResult.Sent -> "C'est fait : tes playlists sont sur ${current.device}."
                    ProjectorResult.NotFound ->
                        "Aucun téléviseur trouvé. Ouvre Nawflix dessus et vérifie qu'il est sur le même Wi-Fi que ce PC."
                    ProjectorResult.Refused -> "Le téléviseur a refusé ce PC."
                    ProjectorResult.Failed -> "Le téléviseur a été trouvé, mais l'envoi a échoué."
                },
                color = Color.White,
                fontSize = 15.sp,
                lineHeight = 22.sp,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (current != null && current !is ProjectorResult.Sent) NawflixButton("Réessayer", { attempt++ }, primary = true)
            NawflixButton(if (current is ProjectorResult.Sent) "Terminé" else "Fermer", onDismiss, cue = NawflixCue.BACK)
        }
    }
}
