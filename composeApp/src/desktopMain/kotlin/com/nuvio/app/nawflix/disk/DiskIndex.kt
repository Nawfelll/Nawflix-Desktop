package com.nuvio.app.nawflix.disk

import com.nuvio.app.features.servers.ServerMediaKind
import kotlinx.serialization.Serializable

/** One video of the disk. [path] is relative to the disk, with `/` between folders. */
@Serializable
data class DiskFile(
    val path: String,
    val size: Long,
    val modified: Long,
    val kind: ServerMediaKind,
    val title: String,
    val year: Int? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val lastEpisode: Int? = null,
    val searchable: Boolean = true
) {
    val name: String get() = path.substringAfterLast('/')

    /** Files of the same film or series share it: they are recognised, or corrected, together. */
    val group: String get() = "${kind.contentType}|${DiskNames.normalize(title)}|${year ?: ""}"
}

@Serializable
data class DiskEpisode(
    val season: Int,
    val episode: Int,
    val name: String,
    val released: String? = null,
    val thumbnail: String? = null,
    val overview: String? = null
)

/** The film or series a group of files was recognised as. */
@Serializable
data class DiskTitle(
    val imdb: String,
    val kind: ServerMediaKind,
    val name: String,
    val year: Int? = null,
    val poster: String? = null,
    val background: String? = null,
    val logo: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val rating: String? = null,
    val runtime: String? = null,
    val episodes: List<DiskEpisode> = emptyList()
)

data class DiskGroup(val key: String, val files: List<DiskFile>, val title: DiskTitle?) {
    val kind: ServerMediaKind get() = files.first().kind
    val name: String get() = title?.name ?: files.first().title
}

/** What is known of a disk. Kept between two plug-ins, so its films show up at once the next time. */
@Serializable
data class DiskIndex(
    val files: List<DiskFile> = emptyList(),
    val titles: Map<String, DiskTitle> = emptyMap(),
    /** Groups that were looked up without success, so they are not looked up at every plug-in. */
    val missed: Set<String> = emptySet(),
    /** Paths of the files the user told apart from others with the same name, such as two films both called "Dune". */
    val separate: Set<String> = emptySet(),
    /** Groups whose title the user chose: never put in doubt again. */
    val picked: Set<String> = emptySet()
) {
    val groups: List<DiskGroup> by lazy {
        files.groupBy(::keyOf).map { (key, files) -> DiskGroup(key, files, titles[key]) }
    }

    fun keyOf(file: DiskFile): String = if (file.path in separate) separateKey(file) else file.group

    val unknown: List<DiskGroup>
        get() = groups.filter { it.title == null }.sortedBy { DiskNames.normalize(it.name) }

    fun recognised(kind: ServerMediaKind): List<DiskTitle> =
        groups.mapNotNull { it.title }.filter { it.kind == kind }.distinctBy { it.imdb }.sortedBy { DiskNames.normalize(it.name) }

    fun title(kind: ServerMediaKind, imdb: String): DiskTitle? =
        groups.firstNotNullOfOrNull { group -> group.title?.takeIf { it.kind == kind && it.imdb == imdb } }

    fun films(imdb: String): List<DiskFile> = filesOf(ServerMediaKind.MOVIE, imdb).sortedByDescending { it.size }

    fun episodes(imdb: String, season: Int, episode: Int): List<DiskFile> {
        val title = title(ServerMediaKind.SERIES, imdb) ?: return emptyList()
        return filesOf(ServerMediaKind.SERIES, imdb)
            .filter { file -> positions(file, title).any { it == season to episode } }
            .sortedByDescending { it.size }
    }

    private fun filesOf(kind: ServerMediaKind, imdb: String): List<DiskFile> =
        groups.filter { it.title?.kind == kind && it.title.imdb == imdb }.flatMap { it.files }

    companion object {
        fun separateKey(file: DiskFile): String = "file|${file.path}"

        /** Seasons and episodes [file] holds. A name that only counts episodes is spread over the seasons of [title]. */
        fun positions(file: DiskFile, title: DiskTitle?): List<Pair<Int, Int>> {
            val first = file.episode ?: return emptyList()
            val numbers = first..(file.lastEpisode ?: first)
            file.season?.let { season -> return numbers.map { season to it } }
            val inOrder = title?.episodes.orEmpty().filter { it.season > 0 }.sortedWith(compareBy({ it.season }, { it.episode }))
            return numbers.map { number -> inOrder.getOrNull(number - 1)?.let { it.season to it.episode } ?: (1 to number) }
        }
    }
}
