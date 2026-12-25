package com.nuvio.app.nawflix

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.themePalette
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.stableKey
import com.nuvio.app.features.search.SearchRepository
import kotlinx.coroutines.delay

internal val Muted = Color.White.copy(alpha = .62f)
private val PanelShape = RoundedCornerShape(20.dp)
private val RowShape = RoundedCornerShape(12.dp)

fun MetaPreview.toPlaylistItem() = PlaylistItem(
    id = id,
    type = type,
    name = name,
    poster = poster,
    background = landscapePoster ?: banner,
    logo = logo,
)

/** Playlists hold films and series only: nothing else can be drawn at random. */
val MetaPreview.fitsPlaylist: Boolean
    get() = type.equals("movie", ignoreCase = true) || type.equals("series", ignoreCase = true)

@Composable
internal fun Panel(
    title: String,
    onDismiss: () -> Unit,
    width: Dp = 460.dp,
    content: @Composable () -> Unit,
) {
    val palette = MaterialTheme.themePalette
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .width(width)
                .then(
                    if (Glass.on) {
                        Modifier.softSurface(26.dp, DeepGlass)
                    } else {
                        Modifier
                            .clip(PanelShape)
                            .background(palette.backgroundElevated)
                            .border(1.dp, Color.White.copy(alpha = .08f), PanelShape)
                    },
                )
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
internal fun Field(value: String, onChange: (String) -> Unit, hint: String, onDone: () -> Unit = {}) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 15.sp),
        cursorBrush = SolidColor(MaterialTheme.themePalette.secondary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        decorationBox = { input ->
            Box(
                Modifier.clip(RowShape).background(Color.White.copy(alpha = .08f)).padding(horizontal = 16.dp, vertical = 13.dp),
            ) {
                if (value.isEmpty()) Text(hint, color = Muted, fontSize = 15.sp)
                input()
            }
        },
    )
}

/** Creates or renames a playlist. */
@Composable
internal fun NameDialog(title: String, initial: String, action: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val submit = { if (name.isNotBlank()) onConfirm(name.trim()) }
    Panel(title, onDismiss) {
        Field(name, { name = it.take(60) }, "Nom de la playlist", submit)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NawflixButton(action, submit, primary = true, enabled = name.isNotBlank())
            NawflixButton("Annuler", onDismiss, cue = NawflixCue.BACK)
        }
    }
}

@Composable
internal fun ChoiceRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    image: String? = null,
    elsewhere: Boolean = false,
    onClick: () -> Unit,
) = ListRow(
    title, subtitle, image,
    icon = if (checked) Icons.Rounded.Check else Icons.Rounded.Add,
    iconLabel = if (checked) "Déjà dans la playlist" else "Ajouter",
    lit = checked,
    alsoChecked = elsewhere && !checked,
    onClick = onClick,
)

/** « Dans Comédies », « Dans Soirée et Comédies », « Dans 3 playlists ». Null when no playlist holds the title. */
internal fun heldLabel(holders: List<Playlist>): String? = when (holders.size) {
    0 -> null
    1 -> "Dans ${holders[0].name}"
    2 -> "Dans ${holders[0].name} et ${holders[1].name}"
    else -> "Dans ${holders.size} playlists"
}

/** The « add to a playlist » action of a title: it keeps a check as long as one playlist holds the title. */
class PlaylistMark(val held: Boolean, val label: String) {
    val icon: ImageVector
        get() = if (held) Icons.AutoMirrored.Rounded.PlaylistAddCheck else Icons.AutoMirrored.Rounded.PlaylistAdd
}

@Composable
fun rememberPlaylistMark(itemKey: String): PlaylistMark {
    val playlists by remember {
        PlaylistRepository.ensureLoaded()
        PlaylistRepository.playlists
    }.collectAsStateWithLifecycle()
    return remember(playlists, itemKey) {
        val label = heldLabel(playlists.holding(itemKey))
        PlaylistMark(label != null, label ?: "Ajouter à une playlist")
    }
}

@Composable
private fun SeasonRow(title: String, subtitle: String, checked: Boolean, onClick: () -> Unit) = ListRow(
    title, subtitle, image = null,
    icon = if (checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
    iconLabel = if (checked) "Cochée" else "Décochée",
    lit = checked,
    onClick = onClick,
)

@Composable
internal fun PickRow(title: String, subtitle: String, image: String?, onClick: () -> Unit) = ListRow(
    title, subtitle, image,
    icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
    iconLabel = "Choisir",
    lit = false,
    onClick = onClick,
)

@Composable
private fun ListRow(
    title: String,
    subtitle: String?,
    image: String?,
    icon: ImageVector,
    iconLabel: String,
    lit: Boolean,
    alsoChecked: Boolean = false,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RowShape)
            .hoverable(source)
            .background(if (hovered) Color.White.copy(alpha = .1f) else Color.Transparent)
            .clickable(source, indication = null) {
                Nawflix.platform.play(NawflixCue.TAB)
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (image != null) {
            AsyncImage(
                image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 40.dp, height = 58.dp).clip(RoundedCornerShape(6.dp)),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!subtitle.isNullOrBlank()) Text(subtitle, color = Muted, fontSize = 12.sp, maxLines = 1)
        }
        if (alsoChecked) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = "Déjà dans une autre playlist",
                tint = MaterialTheme.themePalette.secondary,
                modifier = Modifier.size(22.dp),
            )
        }
        Icon(
            icon,
            contentDescription = iconLabel,
            tint = if (lit) MaterialTheme.themePalette.secondary else Muted,
            modifier = Modifier.size(22.dp),
        )
    }
}

/** From a film or a series: tick the playlists it belongs to. */
@Composable
fun AddToPlaylistDialog(item: PlaylistItem, onDismiss: () -> Unit) {
    val playlists by remember {
        PlaylistRepository.ensureLoaded()
        PlaylistRepository.playlists
    }.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    if (creating) {
        NameDialog("Nouvelle playlist", "", "Créer", { creating = false }) { name ->
            PlaylistRepository.create(name, item)
            creating = false
        }
        return
    }
    Panel("Ajouter « ${item.name} »", onDismiss) {
        if (playlists.isEmpty()) Text("Tu n'as pas encore de playlist.", color = Muted, fontSize = 14.sp)
        LazyColumn(Modifier.heightIn(max = 340.dp)) {
            items(playlists, key = { it.id }) { playlist ->
                ChoiceRow(
                    title = playlist.name,
                    subtitle = titleCount(playlist),
                    checked = playlist.items.any { it.key == item.key },
                ) { PlaylistRepository.toggle(playlist.id, item) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NawflixButton("Nouvelle playlist", { creating = true }, icon = Icons.Rounded.Add)
            NawflixButton("Terminé", onDismiss, primary = true)
        }
    }
}

/** From a playlist: search films and series, or tick other playlists to nest them. */
@Composable
internal fun AddTitlesDialog(playlist: Playlist, playlists: List<Playlist>, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MetaPreview>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        val text = query.trim()
        if (text.length < 2) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        searching = true
        delay(350)
        results = SearchRepository.searchTitles(text).filter { it.fitsPlaylist }
        searching = false
    }
    val nestable = remember(playlists, playlist.id) { playlists.filter { !playlists.wouldLoop(playlist.id, it.id) } }
    Panel("Ajouter à « ${playlist.name} »", onDismiss, width = 560.dp) {
        Field(query, { query = it }, "Chercher un film ou une série")
        Box(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 420.dp)) {
            LazyColumn {
                if (query.isBlank()) {
                    items(nestable, key = { it.id }) { other ->
                        val item = PlaylistItem.of(other)
                        ChoiceRow("Playlist ${other.name}", titleCount(other), playlist.items.any { it.key == item.key }) {
                            PlaylistRepository.toggle(playlist.id, item)
                        }
                    }
                } else {
                    items(results, key = { it.stableKey() }) { result ->
                        val item = result.toPlaylistItem()
                        val holders = playlists.holding(item.key, first = playlist.id)
                        ChoiceRow(
                            title = result.name,
                            subtitle = listOfNotNull(
                                if (item.isMovie) "Film" else "Série",
                                result.releaseInfo,
                                heldLabel(holders),
                            ).joinToString(" · "),
                            checked = holders.firstOrNull()?.id == playlist.id,
                            image = result.poster,
                            elsewhere = holders.isNotEmpty(),
                        ) { PlaylistRepository.toggle(playlist.id, item) }
                    }
                }
            }
            if (searching && results.isEmpty()) {
                CircularProgressIndicator(Modifier.align(Alignment.Center).size(28.dp), color = MaterialTheme.themePalette.secondary)
            } else if (query.trim().length >= 2 && results.isEmpty()) {
                Text("Aucun résultat", color = Muted, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center))
            }
        }
        NawflixButton("Terminé", onDismiss, primary = true)
    }
}

/** Choose a series of the playlist, then untick the seasons that should not play. */
@Composable
internal fun SeasonsDialog(playlistId: String, series: List<PlaylistItem>, onDismiss: () -> Unit) {
    var chosen by remember { mutableStateOf(series.singleOrNull()?.key) }
    val item = series.firstOrNull { it.key == chosen }
    if (item == null) {
        Panel("De quelle série ?", onDismiss) {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(series, key = { it.key }) { other ->
                    PickRow(other.name, hiddenSeasonsLabel(other), other.poster) { chosen = other.key }
                }
            }
            NawflixButton("Fermer", onDismiss, cue = NawflixCue.BACK)
        }
        return
    }
    var loading by remember(item.key) { mutableStateOf(true) }
    var seasons by remember(item.key) { mutableStateOf<Map<Int, Int>?>(null) }
    LaunchedEffect(item.key) {
        seasons = PlaylistChannel.seasons(item)
        loading = false
    }
    Panel("Saisons de ${item.name}", onDismiss) {
        val known = seasons.orEmpty()
        fun hide(hidden: List<Int>) = PlaylistRepository.setHiddenSeasons(playlistId, item.key, hidden.sorted())
        when {
            loading -> CircularProgressIndicator(Modifier.size(28.dp), color = MaterialTheme.themePalette.secondary)
            known.isEmpty() -> Text("Impossible de lire les saisons pour le moment.", color = Muted, fontSize = 14.sp)
            else -> {
                Text(
                    if (known.keys.all { it in item.hiddenSeasons }) "Aucune saison cochée : cette série ne passera pas."
                    else "Une saison décochée ne passe plus dans cette playlist.",
                    color = Muted,
                    fontSize = 14.sp,
                )
                if (known.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        NawflixButton("Tout cocher", { hide(emptyList()) })
                        NawflixButton("Tout décocher", { hide(known.keys.toList()) })
                    }
                }
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    items(known.toList(), key = { it.first }) { (season, episodes) ->
                        val shown = season !in item.hiddenSeasons
                        SeasonRow("Saison $season", if (episodes == 1) "1 épisode" else "$episodes épisodes", shown) {
                            hide(if (shown) item.hiddenSeasons + season else item.hiddenSeasons - season)
                        }
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (series.size > 1) NawflixButton("Autre série", { chosen = null }, cue = NawflixCue.BACK)
            NawflixButton("Terminé", onDismiss, primary = true)
        }
    }
}

private fun hiddenSeasonsLabel(item: PlaylistItem): String = when (val count = item.hiddenSeasons.size) {
    0 -> "Toutes les saisons"
    1 -> "1 saison retirée"
    else -> "$count saisons retirées"
}

internal fun titleCount(playlist: Playlist): String = when (val count = playlist.items.size) {
    0 -> "Vide"
    1 -> "1 titre"
    else -> "$count titres"
}
