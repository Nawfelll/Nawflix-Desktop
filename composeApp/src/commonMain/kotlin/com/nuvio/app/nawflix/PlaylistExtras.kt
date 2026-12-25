package com.nuvio.app.nawflix

import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.enabledAddons
import com.nuvio.app.features.catalog.fetchCatalogPage
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** A title the playlist does not hold yet, and how much it looks like what it holds. */
data class ExtraCandidate(val preview: MetaPreview, val recommendedBy: Int = 0)

/** Chooses the extras of a playlist. No network here, so it can be tested. */
object ExtraRules {
    private const val ANIMATION = "animation"

    /**
     * @param taste the genres of each title of the playlist, with how much that title is watched.
     * The extras stay in the theme: a genre shared by most of the playlist is required, and cartoons
     * only come to a playlist that already has some.
     */
    fun rank(
        candidates: List<ExtraCandidate>,
        taste: List<Pair<List<String>, Double>>,
        excluded: Set<String>,
        limit: Int,
    ): List<MetaPreview> {
        val known = taste.map { (genres, weight) -> genres.map { it.lowercase() }.toSet() to weight }
            .filter { it.first.isNotEmpty() }
        val total = known.sumOf { it.second }
        val share = mutableMapOf<String, Double>()
        known.forEach { (genres, weight) ->
            genres.forEach { share[it] = (share[it] ?: 0.0) + weight / total }
        }
        val required = share.filterValues { it >= .7 }.keys
        val cartoons = share[ANIMATION] ?: 0.0
        return candidates
            .groupBy { it.preview.type.lowercase() + ":" + it.preview.id }
            .filterKeys { it !in excluded }
            .values
            .mapNotNull { same ->
                val preview = same.maxBy { it.preview.genres.size }.preview
                if (preview.name.lowercase() in excluded || preview.poster == null) return@mapNotNull null
                val genres = same.flatMap { it.preview.genres }.map { it.lowercase() }.toSet()
                val recommended = same.sumOf { it.recommendedBy }
                val fit = genres.sumOf { share[it] ?: 0.0 }
                if (known.isNotEmpty()) {
                    if (genres.isEmpty() && recommended == 0) return@mapNotNull null
                    if (genres.isNotEmpty() && required.any { it !in genres }) return@mapNotNull null
                    if (ANIMATION in genres && cartoons < .2) return@mapNotNull null
                    if (fit == 0.0 && recommended == 0) return@mapNotNull null
                }
                val rating = preview.imdbRating?.toDoubleOrNull() ?: 5.0
                preview to recommended * 2.0 + fit + rating / 10
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.name.lowercase() }
            .take(limit)
    }
}

/** The "petits plus" shown under a playlist, and drawn now and then in discovery mode. */
object PlaylistExtras {
    private const val TIMEOUT_MS = 12_000L
    private const val TITLES_READ = 12
    private const val CATALOGS_READ = 8
    private const val LIMIT = 12

    private val json = Json { ignoreUnknownKeys = true }
    private val _refused = MutableStateFlow(0)

    /** Changes every time the user refuses a title. */
    val refusals: StateFlow<Int> = _refused.asStateFlow()

    private fun key(): String = "extras_refused_${ProfileRepository.activeProfileId}"

    internal fun refused(): Set<String> =
        Nawflix.platform.load(key())?.let { runCatching { json.decodeFromString<Set<String>>(it) }.getOrNull() }.orEmpty()

    /** "Not for me": this title is never proposed again. */
    fun refuse(titleKey: String) {
        Nawflix.platform.save(key(), json.encodeToString(refused() + titleKey.lowercase()))
        _refused.value++
    }

    /** Null playlist or nothing to compare with: no extras. */
    suspend fun suggest(playlistId: String, limit: Int = LIMIT): List<MetaPreview> = withContext(Dispatchers.Default) {
        PlaylistRepository.ensureLoaded()
        val titles = PlaylistRepository.playlists.value.titlesOf(playlistId)
        if (titles.isEmpty()) return@withContext emptyList()
        val history = PlaylistRepository.history()
        // The most watched titles speak first, the rest of the playlist after.
        val read = titles.shuffled().sortedByDescending { history[it.key].orEmpty().size }.take(TITLES_READ)
        val metas: List<Pair<PlaylistItem, MetaDetails>> = coroutineScope {
            read.map { title -> async { PlaylistChannel.meta(title)?.let { title to it } } }.awaitAll().filterNotNull()
        }
        val taste = metas.map { (title, meta) -> meta.genres to 1.0 + history[title.key].orEmpty().size.coerceAtMost(10) * .2 }
        val similar = metas.flatMap { (_, meta) -> meta.moreLikeThis.map { ExtraCandidate(it, recommendedBy = 1) } }
        val wanted = taste.flatMap { it.first }.groupingBy { it.lowercase() }.eachCount()
            .entries.sortedByDescending { it.value }.take(3).map { it.key }
        val types = titles.map { it.type.lowercase() }.toSet()
        val excluded = titles.flatMap { listOf(it.key.lowercase(), it.name.lowercase()) }.toSet() + refused()
        ExtraRules.rank(similar + fromCatalogs(types, wanted), taste, excluded, limit)
    }

    /** What the catalogs of the installed add-ons show, asked by genre when they can. */
    internal suspend fun fromCatalogs(
        types: Set<String>,
        wanted: List<String>,
        pages: Int = 1,
        limit: Int = CATALOGS_READ,
    ): List<ExtraCandidate> = coroutineScope {
        val requests = AddonRepository.uiState.value.addons.enabledAddons().flatMap { addon ->
            addon.manifest?.catalogs.orEmpty()
                .filter { catalog ->
                    catalog.type.lowercase() in types &&
                        catalog.extra.none { it.isRequired && !it.name.equals("genre", ignoreCase = true) }
                }
                .flatMap { catalog ->
                    val genre = catalog.extra.firstOrNull { it.name.equals("genre", ignoreCase = true) }
                    val asked: List<String?> = genre?.options.orEmpty().filter { it.lowercase() in wanted }
                    asked.ifEmpty { if (genre?.isRequired == true) emptyList() else listOf(null) }
                        .map { Triple(addon.manifestUrl, catalog, it) }
                }
        }.sortedByDescending { it.third != null }.take(limit)
        val paged = requests.flatMap { request ->
            val count = if (request.second.extra.any { it.name.equals("skip", ignoreCase = true) }) pages else 1
            (0 until count).map { request to it * 100 }
        }
        paged.map { (request, skip) ->
            val (url, catalog, genre) = request
            async {
                val items = withTimeoutOrNull(TIMEOUT_MS) {
                    try {
                        fetchCatalogPage(url, catalog.type, catalog.id, genre = genre, skip = skip.takeIf { it > 0 }, maxItems = 100).items
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Throwable) {
                        null
                    }
                }.orEmpty()
                items.map { item ->
                    val genres = if (genre != null && item.genres.none { it.equals(genre, true) }) item.genres + genre else item.genres
                    ExtraCandidate(item.copy(genres = genres))
                }
            }
        }.awaitAll().flatten()
    }
}
