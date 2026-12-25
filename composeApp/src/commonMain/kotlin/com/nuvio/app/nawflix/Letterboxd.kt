package com.nuvio.app.nawflix

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.search.SearchRepository
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.WatchProgressClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LetterboxdFilm(val name: String, val year: String)

/** Reads the watched.csv of a Letterboxd export. No network, so it can be tested. */
object LetterboxdExport {
    fun films(csv: String): List<LetterboxdFilm> {
        val rows = rows(csv.removePrefix("\uFEFF"))
        val header = rows.firstOrNull() ?: return emptyList()
        val name = header.indexOf("Name")
        val year = header.indexOf("Year")
        if (name < 0 || year < 0) return emptyList()
        return rows.drop(1).mapNotNull { row ->
            val title = row.getOrNull(name)?.trim().orEmpty()
            if (title.isEmpty()) null else LetterboxdFilm(title, row.getOrNull(year)?.trim().orEmpty())
        }.distinct()
    }

    private fun rows(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var quoted = false
        var index = 0
        while (index < csv.length) {
            val char = csv[index]
            when {
                quoted && char == '"' && csv.getOrNull(index + 1) == '"' -> { cell.append('"'); index++ }
                char == '"' -> quoted = !quoted
                !quoted && char == ',' -> { row.add(cell.toString()); cell.clear() }
                !quoted && char == '\n' -> {
                    row.add(cell.toString().removeSuffix("\r"))
                    cell.clear()
                    rows.add(row)
                    row = mutableListOf()
                }
                else -> cell.append(char)
            }
            index++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) {
            row.add(cell.toString().removeSuffix("\r"))
            rows.add(row)
        }
        return rows
    }

    private fun plain(title: String) = title.lowercase().filter { it.isLetterOrDigit() }

    /** The film of the catalogs that is this one: same title and same year, never a guess. */
    fun match(film: LetterboxdFilm, found: List<MetaPreview>): MetaPreview? = found.firstOrNull {
        it.type.equals("movie", ignoreCase = true) && plain(it.name) == plain(film.name) &&
            (film.year.isEmpty() || it.releaseInfo?.startsWith(film.year) == true)
    }
}

/** Marks as watched the films of a Letterboxd account. Goes on if the settings page is left. */
object LetterboxdImport {
    private const val TOGETHER = 4
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _status = MutableStateFlow<String?>(null)
    val status = _status.asStateFlow()

    @kotlin.concurrent.Volatile
    private var running = false

    fun start() {
        if (running) return
        running = true
        scope.launch {
            try {
                val csv = Nawflix.platform.pickLetterboxdExport() ?: return@launch
                val films = LetterboxdExport.films(csv)
                if (films.isEmpty()) {
                    _status.value = "Ce fichier n'est pas un export Letterboxd."
                    return@launch
                }
                import(films)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                _status.value = "L'import n'a pas marché. Réessaie."
            } finally {
                running = false
            }
        }
    }

    private suspend fun import(films: List<LetterboxdFilm>) {
        WatchedRepository.ensureLoaded()
        var done = 0
        var marked = 0
        for (group in films.chunked(TOGETHER)) {
            val found = coroutineScope {
                group.map { film ->
                    async { LetterboxdExport.match(film, SearchRepository.searchTitles(film.name)) }
                }.awaitAll().filterNotNull()
            }
            if (found.isNotEmpty()) {
                val now = WatchProgressClock.nowEpochMs()
                WatchedRepository.markWatched(
                    found.map {
                        WatchedItem(it.id, it.type, it.name, poster = it.poster, releaseInfo = it.releaseInfo, markedAtEpochMs = now)
                    },
                )
            }
            done += group.size
            marked += found.size
            _status.value = "Import en cours : $done sur ${films.size} films…"
        }
        _status.value = "$marked films marqués comme déjà vus, ${films.size - marked} introuvables."
    }
}

@Composable
fun LetterboxdSettings() {
    val status by LetterboxdImport.status.collectAsState()
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Letterboxd", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text(
            "Sur letterboxd.com : Settings, Data, Export your data. Choisis ensuite ici le fichier .zip téléchargé.",
            color = Muted,
            fontSize = 13.sp,
        )
        NawflixButton("Letterboxd : importer mes films vus", { LetterboxdImport.start() })
        status?.let { Text(it, color = Muted, fontSize = 13.sp) }
    }
}
