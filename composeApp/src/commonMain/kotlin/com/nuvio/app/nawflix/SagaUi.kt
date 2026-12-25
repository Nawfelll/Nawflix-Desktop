package com.nuvio.app.nawflix

import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.features.watching.application.WatchingState
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.core.ui.themePalette
import coil3.compose.AsyncImage
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.library.LibraryRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Saves the films of a saga, and makes the playlist that plays them one after the other. */
private suspend fun addSaga(saga: Saga, order: SagaOrder) {
    LibraryRepository.ensureLoaded()
    // The library shows the last added first: added backwards, the first film leads.
    for (film in order.films.asReversed()) {
        LibraryRepository.save(
            LibraryItem(
                id = film.id,
                type = "movie",
                name = film.name,
                poster = film.poster,
                releaseInfo = film.year,
                savedAtEpochMs = 0L,
            ),
        )
        delay(3)
    }
    val name = if (saga.orders.size > 1) "${saga.name} : ${order.label}" else saga.name
    PlaylistRepository.ensureLoaded()
    if (PlaylistRepository.playlists.value.none { it.name == name }) {
        val id = PlaylistRepository.create(name)
        order.films.forEach {
            PlaylistRepository.toggle(id, PlaylistItem(it.id, "movie", it.name, poster = it.poster))
        }
    }
    NuvioToastController.show("Saga ajoutée à ta bibliothèque, et en playlist dans l'ordre.")
}

/**
 * For the page of a film that belongs to a saga: what its button does, null for the others.
 * The list of the saga is drawn from here once asked. [onOpen] opens the page of another film of the list.
 */
@Composable
fun rememberSagaOpener(metaId: String, imdbId: String? = null, onOpen: ((MetaPreview) -> Unit)? = null): (() -> Unit)? {
    // Some catalogues name films their own way: the IMDb number is then given apart.
    val here = remember(metaId, imdbId) { listOfNotNull(metaId, imdbId).firstOrNull { Sagas.of(it) != null } }
    val saga = Sagas.of(here) ?: return null
    val scope = rememberCoroutineScope()
    var open by remember(metaId) { mutableStateOf(false) }
    val opener = { open = true }
    if (!open) return opener
    Dialog({ open = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        SagaWindow(
            saga = saga,
            here = here,
            onClose = { open = false },
            onAdd = { order ->
                open = false
                // The window closes, the button stays: the work goes on with it.
                scope.launch { addSaga(saga, order) }
            },
            onOpen = onOpen?.let { openFilm ->
                { film ->
                    open = false
                    openFilm(MetaPreview(id = film.id, type = "movie", name = film.name, poster = film.poster, releaseInfo = film.year))
                }
            },
        )
    }
    return opener
}

/** The picture of the film on top, the order to choose, the films, and one button. */
@Composable
internal fun SagaWindow(saga: Saga, here: String?, onClose: () -> Unit, onAdd: (SagaOrder) -> Unit, onOpen: ((SagaFilm) -> Unit)?) {
    var chosen by remember { mutableStateOf(0) }
    val order = saga.orders[chosen.coerceIn(0, saga.orders.lastIndex)]
    val watched by remember {
        WatchedRepository.ensureLoaded()
        WatchedRepository.uiState
    }.collectAsStateWithLifecycle()
    val seen = remember(watched.watchedKeys, saga) {
        order.films.filter { WatchingState.isPosterWatched(watched.watchedKeys, MetaPreview(it.id, "movie", it.name)) }.map { it.id }.toSet()
    }
    val shape = RoundedCornerShape(28.dp)
    Column(Modifier.padding(24.dp).widthIn(max = 980.dp).clip(shape).softSurface(28.dp, DeepGlass)) {
        Box(Modifier.fillMaxWidth().height(190.dp)) {
            val picture = here ?: order.films.first().id
            AsyncImage(
                "https://images.metahub.space/background/medium/$picture/img",
                null,
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(0f, -.35f),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(DeepGlass.copy(alpha = .15f), DeepGlass.copy(alpha = .55f), DeepGlass))))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 32.dp, end = 96.dp, bottom = 8.dp)) {
                Text(saga.name, color = Color.White, fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val years = order.films.map { it.year }.filter { it.isNotBlank() }
                Text(
                    listOfNotNull(
                        "${order.films.size} films",
                        years.minOrNull()?.let { first -> if (first == years.max()) first else "$first à ${years.max()}" },
                        seen.size.takeIf { it > 0 }?.let { if (it == 1) "1 déjà vu" else "$it déjà vus" },
                    ).joinToString("  ·  "),
                    color = Color.White.copy(alpha = .72f),
                    fontSize = 15.sp,
                )
            }
            RoundClose(onClose, Modifier.align(Alignment.TopEnd).padding(20.dp))
        }
        Column(Modifier.padding(start = 32.dp, end = 32.dp, top = 16.dp, bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            if (saga.orders.size > 1) OrderChoice(saga.orders, chosen) { chosen = it }
            SagaPosters(order, here, seen, Modifier.weight(1f, fill = false), onOpen)
            NawflixButton("Ajouter à ma bibliothèque", { onAdd(order) }, icon = Icons.Rounded.Add, primary = true)
        }
    }
}

@Composable
private fun RoundClose(onClose: () -> Unit, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val ground by animateColorAsState(Color.Black.copy(alpha = if (hovered) .75f else .45f), soft())
    Box(
        modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(ground)
            .clickable(source, indication = null, role = Role.Button) {
                Nawflix.platform.play(NawflixCue.BACK)
                onClose()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.Close, "Fermer", tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** The orders side by side in one capsule, the chosen one lit. */
@Composable
private fun OrderChoice(orders: List<SagaOrder>, chosen: Int, onChoose: (Int) -> Unit) {
    val capsule = RoundedCornerShape(50)
    Row(Modifier.clip(capsule).background(Color.White.copy(alpha = .07f)).padding(4.dp)) {
        orders.forEachIndexed { index, order ->
            val ground by animateColorAsState(if (index == chosen) Color.White else Color.White.copy(alpha = 0f), soft())
            val ink by animateColorAsState(if (index == chosen) Color(0xFF17161B) else Color.White.copy(alpha = .8f), soft())
            Text(
                order.label,
                color = ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(capsule)
                    .background(ground)
                    .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) {
                        Nawflix.platform.play(NawflixCue.SELECT)
                        onChoose(index)
                    }
                    .padding(horizontal = 18.dp, vertical = 9.dp),
            )
        }
    }
}

/** The films in order, numbered; the one whose page is open is outlined. */
@Composable
internal fun SagaPosters(
    order: SagaOrder,
    here: String?,
    seen: Set<String> = emptySet(),
    modifier: Modifier = Modifier,
    onOpen: ((SagaFilm) -> Unit)? = null,
) {
    val accent = MaterialTheme.themePalette.secondary
    val shape = RoundedCornerShape(12.dp)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(126.dp),
        modifier = modifier.fillMaxWidth().heightIn(max = 470.dp),
        contentPadding = PaddingValues(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        itemsIndexed(order.films, key = { _, film -> film.id }) { index, film ->
            val source = remember { MutableInteractionSource() }
            val hovered by source.collectIsHoveredAsState()
            val light by animateFloatAsState(if (hovered) 1f else 0f, soft())
            Column(
                Modifier
                    .animateItem(placementSpec = soft(420))
                    .then(
                        if (onOpen == null || film.id == here) Modifier
                        else Modifier.clickable(source, indication = null, role = Role.Button) { onOpen(film) },
                    ),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(shape)
                        .background(Color.White.copy(alpha = .06f))
                        .then(if (film.id == here) Modifier.border(2.5.dp, accent, shape) else Modifier.border(2.dp, Color.White.copy(alpha = .85f * light), shape)),
                ) {
                    AsyncImage(film.poster, film.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Row(Modifier.padding(7.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        SagaMark { Text("${index + 1}", color = Color.White, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold) }
                        if (film.id in seen) SagaMark { Icon(Icons.Rounded.Check, "Déjà vu", tint = Color.White, modifier = Modifier.size(15.dp)) }
                    }
                }
                Text(
                    film.name,
                    color = Color.White.copy(alpha = .92f),
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    minLines = 2,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Text(film.year, color = Muted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun SagaMark(content: @Composable () -> Unit) = Box(
    Modifier
        .height(24.dp)
        .widthIn(min = 24.dp)
        .background(Color.Black.copy(alpha = .68f), RoundedCornerShape(50))
        .padding(horizontal = 7.dp),
    contentAlignment = Alignment.Center,
) { content() }
