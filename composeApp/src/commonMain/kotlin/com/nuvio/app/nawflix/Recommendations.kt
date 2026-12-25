package com.nuvio.app.nawflix

import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watched.WatchedItem
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import com.nuvio.app.features.watchprogress.WatchProgressEntry
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** What the home page shows: nothing but titles never watched, chosen from what was. */
data class RecommendedHome(
    val hero: List<MetaPreview> = emptyList(),
    val sections: List<HomeCatalogSection> = emptyList(),
)

object Recommendations {
    private const val TITLES_READ = 60
    private const val ROW = 30

    private val _home = MutableStateFlow<RecommendedHome?>(null)

    /** Null while nothing was watched yet: the home page then keeps its usual rows. */
    val home: StateFlow<RecommendedHome?> = _home.asStateFlow()
    private var builtFor: String? = null
    private var reasons: Map<String, String> = emptyMap()

    /** Why a title of the home page is there, null if it is not a recommendation. */
    fun reason(preview: MetaPreview): String? = reasons[preview.type.lowercase() + ":" + preview.id]

    /** Never proposed again, and gone from the page at once. */
    fun refuse(preview: MetaPreview) {
        PlaylistExtras.refuse(preview.type + ":" + preview.id)
        _home.value = _home.value?.let { home ->
            RecommendedHome(
                hero = home.hero.filterNot { it.id == preview.id },
                sections = home.sections
                    .map { section -> section.copy(items = section.items.filterNot { it.id == preview.id }) }
                    .filter { it.items.isNotEmpty() },
            )
        }
    }

    /** The preview asked "why", shown by [WhyDialog]. */
    var asked by mutableStateOf<MetaPreview?>(null)

    private data class Seen(val type: String, val id: String, val name: String, val at: Long)

    /** Whether half the episodes already out of one season were seen. */
    private fun halfASeason(meta: MetaDetails, seen: Set<Pair<Int, Int>>): Boolean {
        val today = CurrentDateProvider.todayIsoDate()
        return meta.videos
            .filter { (it.season ?: 0) > 0 && it.episode != null && (it.released?.take(10) ?: "") <= today }
            .groupBy { it.season!! }
            .any { (season, videos) -> videos.count { (season to it.episode!!) in seen } * 2 >= videos.size }
    }

    suspend fun refresh(
        watched: List<WatchedItem>,
        progress: List<WatchProgressEntry>,
        addons: Int,
    ) = withContext(Dispatchers.Default) {
        // What was liked: films seen to the end (a film dropped half way was not),
        // series of which half a season was seen.
        val liked = progress.filter { it.isEffectivelyCompleted }
        val episodes = (
            watched.mapNotNull { item -> item.season?.let { s -> item.episode?.let { e -> item.id to (s to e) } } } +
                liked.mapNotNull { entry ->
                    entry.seasonNumber?.let { s -> entry.episodeNumber?.let { e -> entry.parentMetaId to (s to e) } }
                }
            ).groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() }
        val wholeSeries = watched.filter { it.season == null && it.episode == null }.map { it.id }.toSet()
        // Never recommended again, finished or not.
        val started = progress.flatMap {
            listOf("${it.parentMetaType}:${it.parentMetaId}".lowercase(), it.title.lowercase())
        }
        val seen = (
            watched.map { Seen(it.type.lowercase(), it.id, it.name, it.markedAtEpochMs) } +
                liked.map { Seen(it.parentMetaType.lowercase(), it.parentMetaId, it.title, it.lastUpdatedEpochMs) }
            )
            .filter { it.type == "movie" || it.type == "series" }
            .sortedByDescending { it.at }
            .distinctBy { it.type + ":" + it.id }
        val signature = "${ProfileRepository.activeProfileId}|$addons|${seen.size}|${episodes.values.sumOf { it.size }}|" +
            seen.take(5).joinToString { it.id }
        if (signature == builtFor) return@withContext
        if (seen.isEmpty() || addons == 0) {
            _home.value = null
            builtFor = signature
            return@withContext
        }
        if (_home.value == null) _home.value = RecommendedHome()

        // The latest titles, and a few older ones so that one evening does not decide everything.
        val read = seen.take(TITLES_READ / 2) + seen.drop(TITLES_READ / 2).shuffled().take(TITLES_READ / 2)
        val metas: List<Pair<Seen, MetaDetails>> = coroutineScope {
            read.map { title ->
                async {
                    PlaylistChannel.meta(PlaylistItem(title.id, title.type, title.name))?.let { title to it }
                }
            }.awaitAll().filterNotNull()
        }
        // Nothing could be read (no network): try again next time.
        if (metas.isEmpty()) {
            _home.value = null
            return@withContext
        }
        val tasted = metas.filter { (title, meta) ->
            title.type == "movie" || title.id in wholeSeries || halfASeason(meta, episodes[title.id].orEmpty())
        }
        if (tasted.isEmpty()) {
            _home.value = null
            builtFor = signature
            return@withContext
        }
        val excluded = seen.flatMap { listOf("${it.type}:${it.id}".lowercase(), it.name.lowercase()) }.toSet() +
            started +
            PlaylistExtras.refused()

        val sections = mutableListOf<HomeCatalogSection>()
        val shown = mutableSetOf<String>()
        fun add(key: String, title: String, type: String, items: List<MetaPreview>) {
            val fresh = items.filter { it.id !in shown }.take(ROW)
            if (fresh.size < 4) return
            shown += fresh.map { it.id }
            sections += HomeCatalogSection(
                key = "reco_$key",
                title = title,
                subtitle = "",
                addonName = "",
                target = CatalogTarget.Addon("", type, ""),
                items = fresh,
                availableItemCount = 0,
            )
        }

        val pools = mutableMapOf<String, List<ExtraCandidate>>()
        for (type in listOf("movie", "series")) {
            val own = tasted.filter { it.first.type == type }.ifEmpty { tasted }
            val taste = own.map { it.second.genres to 1.0 }
            val wanted = own.flatMap { it.second.genres }.groupingBy { it.lowercase() }.eachCount()
                .entries.sortedByDescending { it.value }.take(4).map { it.key }
            val similar = own.flatMap { (_, meta) -> meta.moreLikeThis }
                .filter { it.type.equals(type, ignoreCase = true) }
                .map { ExtraCandidate(it, recommendedBy = 1) }
            val pool = similar + PlaylistExtras.fromCatalogs(setOf(type), wanted, pages = 2, limit = 16)
            pools[type] = pool
            add(
                type,
                if (type == "movie") "Films pour toi" else "Séries pour toi",
                type,
                ExtraRules.rank(pool, taste, excluded, ROW),
            )
        }
        tasted.filter { it.second.genres.isNotEmpty() }.take(4).forEach { (title, meta) ->
            val pool = pools[title.type].orEmpty()
            add(
                "like_${title.id}",
                "Parce que tu as regardé ${meta.name}",
                title.type,
                ExtraRules.rank(pool, listOf(meta.genres to 1.0), excluded + shown.map { "${title.type}:$it" }, ROW * 2),
            )
        }

        val why = mutableMapOf<String, String>()
        sections.forEach { section ->
            section.items.forEach { item ->
                val genres = item.genres.map { it.lowercase() }.toSet()
                val source = section.key.removePrefix("reco_like_").let { id -> tasted.firstOrNull { it.first.id == id } }
                    ?: tasted.maxByOrNull { (_, meta) -> meta.genres.count { it.lowercase() in genres } }
                val shared = source?.second?.genres.orEmpty().filter { it.lowercase() in genres }
                why[item.type.lowercase() + ":" + item.id] = buildString {
                    source?.let { append("Parce que tu as regardé « ${it.second.name} ».") }
                    if (shared.isNotEmpty()) append("\n\nEn commun : ${shared.joinToString(", ")}.")
                    item.imdbRating?.let { append("\n\nNote : $it sur 10.") }
                }
            }
        }
        reasons = why
        val hero = sections.take(2).flatMap { it.items.take(4) }.filter { it.banner != null }
        _home.value = if (sections.isEmpty()) null else RecommendedHome(hero, sections)
        builtFor = signature
    }
}

@Composable
fun WhyDialog() {
    val preview = Recommendations.asked ?: return
    AlertDialog(
        onDismissRequest = { Recommendations.asked = null },
        title = { Text(preview.name) },
        text = { Text(Recommendations.reason(preview).orEmpty()) },
        confirmButton = { TextButton(onClick = { Recommendations.asked = null }) { Text("OK") } },
    )
}
