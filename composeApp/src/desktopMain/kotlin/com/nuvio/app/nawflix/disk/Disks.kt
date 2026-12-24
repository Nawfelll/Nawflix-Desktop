package com.nuvio.app.nawflix.disk

import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.servers.DISK_PROVIDER_ID
import com.nuvio.app.features.servers.ServerConnection
import com.nuvio.app.features.servers.ServerItemRef
import com.nuvio.app.features.servers.ServerMediaKind
import com.nuvio.app.features.servers.ServerProviders
import com.nuvio.app.features.servers.ServerRepository
import com.nuvio.app.features.servers.diskConnectionId
import com.nuvio.app.features.servers.isDisk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/** Titles looked up so far while a disk is being read. */
internal data class DiskReading(val done: Int = 0, val total: Int = 0)

/** A disk or folder that was added, plugged or not. */
internal data class DiskState(
    val connection: ServerConnection,
    val plugged: Boolean,
    val reading: DiskReading?,
    val index: DiskIndex,
) {
    val films = index.recognised(ServerMediaKind.MOVIE).size
    val series = index.recognised(ServerMediaKind.SERIES).size
}

internal data class DisksState(
    val disks: List<DiskState> = emptyList(),
    /** Plugged but not added. */
    val others: List<DiskVolume> = emptyList(),
)

/** Files of the disk [diskId] shown as one title. */
internal data class DiskMatch(val diskId: String, val group: DiskGroup)

/** A folder chosen by hand. [path] starts at the drive numbered [drive], so it is found again under another letter. */
@Serializable
internal data class ChosenFolder(val id: String, val name: String, val drive: String? = null, val path: String)

/** Follows the disks that are plugged and unplugged, and keeps their films in the app while they are there. */
internal object Disks {
    private val log = Logger.withTag("Disks")
    private val json = Json { ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = DesktopStorage.store("disks")
    private val library = DiskLibrary(DesktopStorage.rootDir.resolve("disks").toFile())
    private val readings = mutableMapOf<String, Job>()
    private val looking = Mutex()
    private var started = false

    /** Drives by letter. Null for a letter without a readable disk, such as an empty card reader. */
    private var drives = emptyMap<String, Drive?>()

    /** Letters of network drives that never answered: they are left alone until they disappear. */
    private val silent = mutableSetOf<String>()

    /** Drives that were plugged while the app was open, so certainly not part of the computer. */
    private val arrived = mutableSetOf<String>()

    private val volumes = MutableStateFlow<List<DiskVolume>>(emptyList())
    private val reading = MutableStateFlow<Map<String, DiskReading>>(emptyMap())
    private val refused = MutableStateFlow(store.getStringSet(REFUSED).orEmpty())

    /** Disks already answered about, until they are unplugged. */
    private val answered = MutableStateFlow<Set<String>>(emptySet())

    /** A new disk the user has not answered about yet. */
    val offer: StateFlow<DiskVolume?> = combine(volumes, refused, answered, ServerRepository.uiState) { volumes, refused, answered, servers ->
        // Revision 0: the disks accepted by this profile are not read yet.
        if (servers.revision == 0) return@combine null
        volumes.firstOrNull { volume ->
            volume.external && volume.id !in refused && volume.id !in answered &&
                servers.connections.none { it.isDisk && it.remoteServerId == volume.id }
        }
    }.stateIn(scope, SharingStarted.Eagerly, null)

    /** Always current: the menu of a poster is drawn once, with what is known at that moment. */
    val state: StateFlow<DisksState> = combine(ServerRepository.uiState, volumes, reading) { servers, volumes, reading ->
        val connections = servers.connections.filter { it.isDisk }
        val plugged = volumes.mapTo(hashSetOf()) { it.id }
        DisksState(
            disks = connections.map { connection ->
                val diskId = connection.remoteServerId
                DiskState(connection, diskId in plugged, reading[diskId], library.index(diskId))
            },
            others = volumes.filter { volume -> connections.none { it.remoteServerId == volume.id } },
        )
    }.stateIn(scope, SharingStarted.Eagerly, DisksState())

    /** Call before the media servers are read, or the disks accepted earlier would not find their provider. */
    fun start() {
        if (started) return
        started = true
        ServerProviders.registered += DiskProvider(library)
        scope.launch {
            var first = true
            while (true) {
                runCatching { look(first) }.onFailure {
                    if (it is CancellationException) throw it
                    log.w(it) { "Looking at the disks failed" }
                }
                first = false
                delay(LOOK_EVERY_MS)
            }
        }
        // Another profile may have accepted other disks.
        scope.launch {
            ServerRepository.uiState
                .map { state -> state.enabledConnections.filter { it.isDisk }.map { it.remoteServerId } }
                .distinctUntilChanged()
                .collect { accepted ->
                    accepted.filter { synchronized(readings) { it !in readings } }.forEach { read(it, retryMissed = false) }
                }
        }
    }

    /** Looks at what is plugged right now. */
    private suspend fun look(first: Boolean = false): Unit = looking.withLock {
        val roots = DiskVolumes.roots().associateBy { it.path.take(2).uppercase() }
        silent.retainAll(roots.keys)
        arrived.retainAll(roots.keys)
        if (!first) arrived += roots.keys - drives.keys
        drives = roots.mapValues { (letter, root) ->
            val known = drives[letter]
            if (known != null && !known.changeable) known else describe(letter, root)
        }
        val mounted = drives.filterKeys { it != DiskVolumes.systemLetter }.mapNotNull { (letter, drive) ->
            drive?.let {
                val external = it.kind == Drive.Kind.EXTERNAL || (letter in arrived && it.kind == Drive.Kind.INTERNAL)
                DiskVolume(it.id, it.name, it.root, external)
            }
        }.distinctBy { it.id } + folders().mapNotNull { folder -> locate(folder)?.let { DiskVolume(folder.id, folder.name, it) } }
        if (mounted == volumes.value) return@withLock

        val gone = volumes.value.map { it.id } - mounted.mapTo(hashSetOf()) { it.id }
        library.attach(mounted)
        synchronized(readings) { gone.mapNotNull(readings::remove) }.forEach { it.cancel() }
        answered.update { it - gone.toSet() }
        volumes.value = mounted
        ServerRepository.setAttachedDisks(mounted.mapTo(hashSetOf()) { it.id })
    }

    private suspend fun describe(letter: String, root: File): Drive? {
        if (letter in silent) return null
        // In its own job: a network drive that is gone can keep a thread waiting for a minute.
        val answer = scope.async { runCatching { DiskVolumes.describe(root) } }
        val network = DiskVolumes.isNetwork(root)
        // A hard drive that was just plugged takes a few seconds to start turning.
        val result = withTimeoutOrNull(if (network) NETWORK_TIMEOUT_MS else DISK_TIMEOUT_MS) { answer.await() }
        if (result == null && network) silent += letter
        return result?.getOrNull()
    }

    private fun locate(folder: ChosenFolder): File? {
        val root = if (folder.drive == null) {
            File(folder.path)
        } else {
            File(drives.values.firstOrNull { it?.id == folder.drive }?.root ?: return null, folder.path)
        }
        return root.takeIf { it.isDirectory }
    }

    fun accept(volume: DiskVolume) {
        scope.launch {
            if (volume.root.listFiles() == null) {
                say("Impossible de lire ce disque.")
                return@launch
            }
            setRefused(volume.id, false)
            ServerRepository.store(
                ServerConnection(
                    id = diskConnectionId(volume.id),
                    providerId = DISK_PROVIDER_ID,
                    name = volume.name,
                    address = "",
                    remoteServerId = volume.id,
                    remoteUserId = "",
                    userName = "",
                    credentialRef = diskConnectionId(volume.id),
                    useCatalogMetadata = true,
                ),
                token = "disk",
            )
            say("Lecture de « ${volume.name} »… Les films vont apparaître au fur et à mesure.")
        }
    }

    fun refuse(volume: DiskVolume) = setRefused(volume.id, true)

    /** Not now: the question comes back the next time the disk is plugged. */
    fun postpone(volume: DiskVolume) = answered.update { it + volume.id }

    /** Adds a folder, or a whole drive when [chosen] is its root. */
    fun addFolder(chosen: File) {
        scope.launch {
            look()
            val file = chosen.absoluteFile.normalize()
            val letter = file.path.take(2).uppercase()
            val drive = drives[letter]
            if (file.parentFile == null && file.path.startsWith(letter, ignoreCase = true) && letter.endsWith(":")) {
                val volume = volumes.value.firstOrNull { it.root.path.take(2).uppercase() == letter }
                when {
                    letter == DiskVolumes.systemLetter -> say("Choisis plutôt le dossier où sont tes films : tout le disque de Windows, c'est trop.")
                    volume == null -> say("Impossible de lire ce disque.")
                    else -> accept(volume)
                }
                return@launch
            }
            val path = if (drive != null) file.path.drop(3) else file.path
            val id = "dossier-" + UUID.nameUUIDFromBytes("${drive?.id}|${path.lowercase()}".toByteArray()).toString().take(13)
            if (folders().none { it.id == id }) saveFolders(folders() + ChosenFolder(id, file.name, drive?.id, path))
            look()
            volumes.value.firstOrNull { it.id == id }?.let(::accept) ?: say("Impossible de lire ce dossier.")
        }
    }

    fun remove(connection: ServerConnection) {
        val diskId = connection.remoteServerId
        // Otherwise the app would offer it again at once.
        setRefused(diskId, true)
        synchronized(readings) { readings.remove(diskId) }?.cancel()
        ServerRepository.remove(connection.id)
        scope.launch {
            library.forget(diskId)
            if (folders().any { it.id == diskId }) {
                saveFolders(folders().filterNot { it.id == diskId })
                look()
            }
        }
    }

    /** Reads the disk again, and looks up once more the titles that were not found. */
    fun readAgain(diskId: String) = read(diskId, retryMissed = true)

    suspend fun search(kind: ServerMediaKind, text: String): List<DiskCandidate> = library.search(kind, text)

    /** Returns as soon as the file belongs to [choice]; its summary and pictures follow. */
    suspend fun identify(diskId: String, group: DiskGroup, choice: DiskCandidate, file: DiskFile? = null) {
        library.identify(diskId, group, choice, file)
        say("C'est noté : ${choice.name}" + choice.year?.let { " ($it)." }.orEmpty())
        scope.launch {
            publish(diskId)
            runCatching { library.complete(diskId, group.kind, choice) }.onFailure { if (it is CancellationException) throw it }
            publish(diskId)
        }
    }

    /** The files behind a page of the app, on the plugged disks. [id] is the one of the page, [imdb] what else is known of it. */
    fun filesBehind(state: DisksState, type: String, id: String, imdb: String? = null): List<DiskMatch> {
        val kind = ServerMediaKind.fromContentType(type) ?: return emptyList()
        return matches(state, kind, id, imdb)
    }

    /** Opens the file explorer on a file or folder of the disk. [path] is empty for the disk itself. */
    fun showFile(diskId: String, path: String) {
        val root = library.root(diskId)
        if (root == null || !DiskExplorer.show(if (path.isEmpty()) root else File(root, path))) {
            say("Ce fichier n'est plus sur le disque.")
        }
    }

    internal fun matches(state: DisksState, kind: ServerMediaKind, id: String, imdb: String?): List<DiskMatch> {
        val ref = ServerItemRef.parse(id)
        val item = ref?.itemId.orEmpty()
        val wanted = listOfNotNull(item.removePrefix(DiskProvider.MOVIE_PREFIX).removePrefix(DiskProvider.SERIES_PREFIX), id, imdb)
            .firstOrNull { it.startsWith("tt") }
        return state.disks.filter { it.plugged }.flatMap { disk ->
            disk.index.groups
                .filter { group ->
                    group.kind == kind && if (wanted != null) {
                        group.title?.imdb == wanted
                    } else {
                        ref?.connectionId == disk.connection.id && group.title == null && DiskProvider.unknownId(group) == item
                    }
                }
                .map { DiskMatch(disk.connection.remoteServerId, it) }
        }
    }

    private fun read(diskId: String, retryMissed: Boolean) {
        synchronized(readings) {
            if (readings[diskId]?.isActive == true) return
            readings[diskId] = scope.launch {
                val before = library.index(diskId)
                reading.update { it + (diskId to DiskReading()) }
                try {
                    val done = library.scan(
                        diskId = diskId,
                        retryMissed = retryMissed,
                        onProgress = { done, total -> reading.update { it + (diskId to DiskReading(done, total)) } },
                        onSaved = { publish(diskId) },
                    )
                    if (!done) return@launch
                    val after = library.index(diskId)
                    // Home loads its rows again only when there is something new.
                    if (after != before || ServerRepository.connection(diskConnectionId(diskId))?.libraries.isNullOrEmpty()) publish(diskId)
                    if (after != before || retryMissed) say(summary(after))
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    log.w(error) { "Reading a disk failed" }
                } finally {
                    reading.update { it - diskId }
                }
            }
        }
    }

    private suspend fun publish(diskId: String) {
        runCatching { ServerRepository.refreshLibraries(diskConnectionId(diskId)) }
            .onFailure { if (it is CancellationException) throw it }
    }

    private fun summary(index: DiskIndex): String {
        if (index.files.isEmpty()) return "Aucune vidéo trouvée."
        val found = "Prêt : ${count(index.recognised(ServerMediaKind.MOVIE).size, "film")}, " +
            count(index.recognised(ServerMediaKind.SERIES).size, "série")
        val unknown = index.unknown.size
        return if (unknown == 0) "$found." else "$found, $unknown à identifier dans les paramètres."
    }

    private fun say(message: String) = NuvioToastController.show(message, 5_000L)

    private fun setRefused(diskId: String, value: Boolean) {
        refused.update { if (value) it + diskId else it - diskId }
        store.putStringSet(REFUSED, refused.value)
    }

    private fun folders(): List<ChosenFolder> = store.getString(FOLDERS)
        ?.let { runCatching { json.decodeFromString(ListSerializer(ChosenFolder.serializer()), it) }.getOrNull() }
        .orEmpty()

    private fun saveFolders(folders: List<ChosenFolder>) =
        store.putString(FOLDERS, json.encodeToString(ListSerializer(ChosenFolder.serializer()), folders))

    private const val REFUSED = "refused"
    private const val FOLDERS = "folders"
    private const val LOOK_EVERY_MS = 3_000L
    private const val NETWORK_TIMEOUT_MS = 4_000L
    private const val DISK_TIMEOUT_MS = 20_000L
}

internal fun count(number: Int, word: String): String = if (number > 1) "$number ${word}s" else "$number $word"
