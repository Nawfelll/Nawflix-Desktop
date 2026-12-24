package com.nuvio.app.nawflix.disk

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaVideo
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.servers.DISK_PROVIDER_ID
import com.nuvio.app.features.servers.ServerCandidate
import com.nuvio.app.features.servers.ServerCapability
import com.nuvio.app.features.servers.ServerConnection
import com.nuvio.app.features.servers.ServerEpisode
import com.nuvio.app.features.servers.ServerException
import com.nuvio.app.features.servers.ServerFailure
import com.nuvio.app.features.servers.ServerIndexEntry
import com.nuvio.app.features.servers.ServerItemDetails
import com.nuvio.app.features.servers.ServerItemRef
import com.nuvio.app.features.servers.ServerLibrary
import com.nuvio.app.features.servers.ServerMediaKind
import com.nuvio.app.features.servers.ServerPage
import com.nuvio.app.features.servers.ServerPlayMethod
import com.nuvio.app.features.servers.ServerPlaybackRequest
import com.nuvio.app.features.servers.ServerPlaybackSession
import com.nuvio.app.features.servers.ServerPlaybackTarget
import com.nuvio.app.features.servers.ServerProvider
import com.nuvio.app.features.servers.ServerSession
import com.nuvio.app.features.servers.ServerTitle
import com.nuvio.app.features.servers.ServerTitleQuery
import com.nuvio.app.features.servers.UNKNOWN_FILES_ID
import com.nuvio.app.features.streams.StreamSubtitle
import com.nuvio.app.features.tracking.TrackingExternalIds
import java.io.File
import java.util.Locale

/** Shows a plugged disk to the rest of the app as if it were a media server, without any server. */
internal class DiskProvider(private val library: DiskLibrary) : ServerProvider {
    override val id: String = DISK_PROVIDER_ID
    override val displayName: String = "Disque dur"
    override val minimumVersion: String = ""
    override val capabilities: Set<ServerCapability> = setOf(ServerCapability.SEARCH, ServerCapability.EXTERNAL_ID_LOOKUP)

    /** Changes with the content of the disk, so Home knows when to load its rows again. */
    override fun contentVersion(connection: ServerConnection): String =
        library.index(connection.remoteServerId).let { "${it.files.hashCode()}.${it.titles.hashCode()}" }

    override suspend fun libraries(session: ServerSession): List<ServerLibrary> {
        val index = session.index()
        return listOfNotNull(
            ServerLibrary(MOVIES_ID, "Films du disque", ServerMediaKind.MOVIE)
                .takeIf { index.recognised(ServerMediaKind.MOVIE).isNotEmpty() },
            ServerLibrary(SERIES_ID, "Séries du disque", ServerMediaKind.SERIES)
                .takeIf { index.recognised(ServerMediaKind.SERIES).isNotEmpty() },
            ServerLibrary(UNKNOWN_FILES_ID, "À identifier", ServerMediaKind.MIXED)
                .takeIf { index.unknown.isNotEmpty() }
        )
    }

    override suspend fun libraryPage(session: ServerSession, library: ServerLibrary, start: Int, limit: Int): ServerPage<ServerTitle> {
        val index = session.index()
        val all = if (library.id == UNKNOWN_FILES_ID) {
            index.unknown.map { session.unknownTitle(it) }
        } else {
            index.recognised(library.kind).map { session.title(it) }
        }
        return ServerPage(all.drop(start).take(limit), all.size)
    }

    override suspend fun search(
        session: ServerSession,
        kind: ServerMediaKind,
        libraries: List<ServerLibrary>,
        query: String,
        limit: Int
    ): List<ServerTitle> {
        val wanted = DiskNames.normalize(query)
        if (wanted.isEmpty()) return emptyList()
        // The name written on the file counts too: it is often the French one.
        return session.index().groups
            .filter { it.kind == kind }
            .filter { group -> wanted in DiskNames.normalize(group.name) || group.files.any { wanted in DiskNames.normalize(it.title) } }
            .distinctBy { it.title?.imdb ?: it.key }
            .sortedBy { DiskNames.normalize(it.name) }
            .take(limit)
            .map { group -> group.title?.let { session.title(it) } ?: session.unknownTitle(group) }
    }

    override suspend fun lookupTitle(session: ServerSession, library: ServerLibrary, query: ServerTitleQuery): List<ServerIndexEntry> {
        val imdb = query.ids.imdb ?: return emptyList()
        if (library.id == UNKNOWN_FILES_ID) return emptyList()
        val title = session.index().title(library.kind, imdb) ?: return emptyList()
        return listOf(ServerIndexEntry(titleId(title), TrackingExternalIds(imdb = imdb), title.year))
    }

    override suspend fun findEpisode(session: ServerSession, seriesItemId: String, season: Int, episode: Int): ServerEpisode? {
        val imdb = seriesItemId.removePrefix(SERIES_PREFIX)
        return ServerEpisode("$EPISODE_PREFIX$imdb:$season:$episode", premiereDate = null)
            .takeIf { session.index().episodes(imdb, season, episode).isNotEmpty() }
    }

    override suspend fun details(session: ServerSession, itemId: String): ServerItemDetails {
        val index = session.index()
        val title = when {
            itemId.startsWith(MOVIE_PREFIX) -> index.title(ServerMediaKind.MOVIE, itemId.removePrefix(MOVIE_PREFIX))
            itemId.startsWith(SERIES_PREFIX) -> index.title(ServerMediaKind.SERIES, itemId.removePrefix(SERIES_PREFIX))
            else -> null
        }
        if (title != null) {
            val meta = title.toMeta(session.ref(itemId)) { season, episode -> session.ref("$EPISODE_PREFIX${title.imdb}:$season:$episode") }
            return ServerItemDetails(meta.withFilesOf(index, title), TrackingExternalIds(imdb = title.imdb))
        }
        val group = index.unknown.firstOrNull { unknownId(it) == itemId } ?: throw ServerException(ServerFailure.NOT_FOUND)
        return ServerItemDetails(unknownMeta(session, group), TrackingExternalIds())
    }

    /** The page of a title of the disk for when the network cannot give it. */
    override suspend fun storedMeta(session: ServerSession, kind: ServerMediaKind, imdb: String): MetaDetails? =
        session.index().title(kind, imdb)?.toMeta(imdb) { season, episode -> "$imdb:$season:$episode" }

    override suspend fun candidates(session: ServerSession, itemId: String): List<ServerCandidate> =
        files(session, itemId).map { file ->
            ServerCandidate(
                target = ServerPlaybackTarget(ServerItemRef(session.connection.id, itemId), file.path),
                title = DiskNames.quality(file.name) ?: displayName,
                description = listOfNotNull(
                    DiskNames.language(file.name),
                    file.name.substringAfterLast('.').uppercase(Locale.ROOT),
                    sizeLabel(file.size)
                ).joinToString(" • "),
                filename = file.name,
                sizeBytes = file.size
            )
        }

    override suspend fun preparePlayback(session: ServerSession, request: ServerPlaybackRequest): ServerPlaybackSession {
        // The file is all there is: no other version can be made on the fly.
        if (!request.capabilities.allowDirectPlay) throw ServerException(ServerFailure.UNSUPPORTED)
        val path = request.target.mediaSourceId ?: throw ServerException(ServerFailure.NOT_FOUND)
        // Only a file of the list, never a path made up by a link.
        if (session.index().files.none { it.path == path }) throw ServerException(ServerFailure.NOT_FOUND)
        val root = library.root(session.connection.remoteServerId) ?: throw ServerException(ServerFailure.UNREACHABLE)
        val file = File(root, path)
        if (!file.canRead()) throw ServerException(ServerFailure.NOT_FOUND)
        return ServerPlaybackSession(
            target = request.target,
            mediaSourceId = path,
            url = file.toURI().toString(),
            headers = emptyMap(),
            subtitles = subtitles(file),
            playSessionId = null,
            playMethod = ServerPlayMethod.DIRECT_PLAY
        )
    }

    private fun files(session: ServerSession, itemId: String): List<DiskFile> {
        val index = session.index()
        return when {
            itemId.startsWith(MOVIE_PREFIX) -> index.films(itemId.removePrefix(MOVIE_PREFIX))
            itemId.startsWith(EPISODE_PREFIX) -> itemId.position()?.let { (imdb, season, episode) -> index.episodes(imdb, season, episode) }.orEmpty()
            itemId.startsWith(UNKNOWN_EPISODE_PREFIX) -> itemId.position()?.let { (hash, season, episode) ->
                index.unknown.firstOrNull { hash(it) == hash }?.files.orEmpty()
                    .filter { file -> DiskIndex.positions(file, null).any { it == season to episode } }
            }.orEmpty()
            else -> index.unknown.firstOrNull { unknownId(it) == itemId }?.files.orEmpty()
        }
    }

    private fun String.position(): Triple<String, Int, Int>? {
        val parts = split(':')
        if (parts.size != 4) return null
        return Triple(parts[1], parts[2].toIntOrNull() ?: return null, parts[3].toIntOrNull() ?: return null)
    }

    /** Subtitle files next to the video: "Shrek.fr.srt" for "Shrek.mkv", or anything in its "Subs" folder. */
    private fun subtitles(video: File): List<StreamSubtitle> {
        val base = video.nameWithoutExtension
        val beside = video.parentFile?.listFiles().orEmpty()
        val folder = beside.filter { it.isDirectory && it.name.lowercase(Locale.ROOT) in SUBTITLE_FOLDERS }
        val files = beside.filter { it.nameWithoutExtension.startsWith(base, ignoreCase = true) } +
            folder.flatMap { it.listFiles().orEmpty().toList() }
                .filter { it.nameWithoutExtension.startsWith(base, ignoreCase = true) || beside.count { file -> DiskNames.isVideo(file.name) } == 1 }
        return files
            .filter { it.isFile && !it.name.startsWith(".") && it.extension.lowercase(Locale.ROOT) in SUBTITLES }
            .map { file ->
                val words = file.nameWithoutExtension.removePrefix(base).lowercase(Locale.ROOT).split('.', '-', '_', ' ', '(', ')', '[', ']')
                StreamSubtitle(
                    url = file.toURI().toString(),
                    language = LANGUAGES.entries.firstOrNull { (_, names) -> words.any { it in names } }?.key ?: "fr",
                    name = file.name,
                )
            }
    }

    private fun ServerSession.index(): DiskIndex {
        if (library.root(connection.remoteServerId) == null) throw ServerException(ServerFailure.UNREACHABLE)
        return library.index(connection.remoteServerId)
    }

    private fun ServerSession.ref(itemId: String): String = ServerItemRef(connection.id, itemId).encode()

    private fun ServerSession.title(title: DiskTitle) = ServerTitle(
        preview = MetaPreview(
            id = ref(titleId(title)),
            type = title.kind.contentType,
            name = title.name,
            poster = title.poster,
            banner = title.background,
            logo = title.logo,
            description = title.description,
            releaseInfo = title.year?.toString(),
            imdbRating = title.rating,
            genres = title.genres,
            runtime = title.runtime
        ),
        externalIds = TrackingExternalIds(imdb = title.imdb)
    )

    private fun ServerSession.unknownTitle(group: DiskGroup) = ServerTitle(
        MetaPreview(
            id = ref(unknownId(group)),
            type = group.kind.contentType,
            name = group.name,
            description = UNKNOWN_HINT,
            releaseInfo = group.files.first().year?.toString(),
        )
    )

    private fun unknownMeta(session: ServerSession, group: DiskGroup): MetaDetails {
        val hash = hash(group)
        val episodes = group.files.flatMap { DiskIndex.positions(it, null) }.distinct().sortedWith(compareBy({ it.first }, { it.second }))
        return DiskTitle(
            imdb = "",
            kind = group.kind,
            name = group.name,
            year = group.files.first().year,
            description = UNKNOWN_HINT,
            episodes = episodes.map { (season, episode) -> DiskEpisode(season, episode, "Épisode $episode") }
        ).toMeta(session.ref(unknownId(group))) { season, episode -> session.ref("$UNKNOWN_EPISODE_PREFIX$hash:$season:$episode") }
    }

    private fun MetaDetails.withFilesOf(index: DiskIndex, title: DiskTitle): MetaDetails =
        if (title.kind != ServerMediaKind.SERIES) this
        else copy(videos = videos.filter { index.episodes(title.imdb, it.season ?: 0, it.episode ?: 0).isNotEmpty() })

    private fun DiskTitle.toMeta(metaId: String, episodeId: (Int, Int) -> String) = MetaDetails(
        id = metaId,
        type = kind.contentType,
        name = name,
        poster = poster,
        background = background,
        logo = logo,
        description = description,
        releaseInfo = year?.toString(),
        imdbRating = rating,
        genres = genres,
        runtime = runtime,
        videos = if (kind != ServerMediaKind.SERIES) emptyList() else episodes.map {
            MetaVideo(
                id = episodeId(it.season, it.episode),
                title = it.name,
                released = it.released,
                thumbnail = it.thumbnail,
                season = it.season,
                episode = it.episode,
                overview = it.overview
            )
        },
        imdbId = imdb.ifEmpty { null }
    )

    companion object {
        private const val UNKNOWN_HINT =
            "Nawflix n'a pas reconnu ce fichier. Tu peux le lire, ou cliquer sur « C'est quoi ? » pour choisir le bon titre."
        private const val MOVIES_ID = "disk.movies"
        private const val SERIES_ID = "disk.series"
        const val MOVIE_PREFIX = "movie:"
        const val SERIES_PREFIX = "series:"
        private const val EPISODE_PREFIX = "episode:"
        private const val UNKNOWN_PREFIX = "file:"
        private const val UNKNOWN_EPISODE_PREFIX = "fileepisode:"
        private val SUBTITLES = setOf("srt", "ass", "ssa", "vtt")
        private val SUBTITLE_FOLDERS = setOf("subs", "sub", "subtitles", "sous-titres", "soustitres")
        private val LANGUAGES = mapOf(
            "en" to setOf("en", "eng", "english", "anglais", "vo"),
            "es" to setOf("es", "spa", "spanish", "espagnol"),
            "de" to setOf("de", "ger", "deu", "german", "allemand"),
            "it" to setOf("it", "ita", "italian", "italien"),
            "ar" to setOf("ar", "ara", "arabic", "arabe"),
            "fr" to setOf("fr", "fre", "fra", "french", "francais", "français", "vf", "vostfr", "forced")
        )

        fun sizeLabel(bytes: Long): String =
            if (bytes >= 1L shl 30) String.format(Locale.FRANCE, "%.1f Go", bytes / (1L shl 30).toDouble()) else "${bytes shr 20} Mo"

        private fun titleId(title: DiskTitle): String = (if (title.kind == ServerMediaKind.SERIES) SERIES_PREFIX else MOVIE_PREFIX) + title.imdb

        private fun hash(group: DiskGroup): String =
            java.util.UUID.nameUUIDFromBytes(group.key.toByteArray()).toString().take(18)

        fun unknownId(group: DiskGroup): String = UNKNOWN_PREFIX + hash(group)
    }
}
