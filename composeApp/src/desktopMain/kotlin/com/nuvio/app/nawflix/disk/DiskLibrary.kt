package com.nuvio.app.nawflix.disk

import co.touchlab.kermit.Logger
import com.nuvio.app.features.servers.ServerMediaKind
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** The films and series of the disks, by disk. Only ever reads the disks: what it learns is kept on the computer. */
internal class DiskLibrary(
    private val folder: File,
    private val finder: DiskTitleFinder = DiskTitleFinder(),
) {
    private val log = Logger.withTag("DiskLibrary")
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Any()
    private val indexes = ConcurrentHashMap<String, DiskIndex>()
    private val roots = ConcurrentHashMap<String, File>()

    fun attach(volumes: List<DiskVolume>) {
        roots.keys.retainAll(volumes.mapTo(hashSetOf()) { it.id })
        volumes.forEach { roots[it.id] = it.root }
    }

    /** Where the disk is, or null when it is not plugged. */
    fun root(diskId: String): File? = roots[diskId]

    fun index(diskId: String): DiskIndex = indexes[diskId] ?: synchronized(lock) {
        indexes.getOrPut(diskId) {
            runCatching { json.decodeFromString(DiskIndex.serializer(), store(diskId).readText()) }.getOrDefault(DiskIndex())
        }
    }

    /**
     * Reads the disk again, then looks up the titles it does not know yet. [onProgress] gets the titles done and to do,
     * [onSaved] is called now and then so a big disk fills the screen little by little.
     * Returns false when the disk could not be read.
     */
    suspend fun scan(
        diskId: String,
        retryMissed: Boolean,
        onProgress: (Int, Int) -> Unit,
        onSaved: suspend () -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val root = roots[diskId] ?: return@withContext false
        val files = DiskVolumes.files(root) ?: return@withContext false
        val index = update(diskId) { before ->
            val groups = files.groupBy(before::keyOf)
            before.copy(
                files = files,
                // Also forgets what an earlier version guessed for a file that should not have been looked up.
                titles = before.titles.filterKeys { key -> groups[key]?.let { key in before.picked || it.first().searchable } == true },
                missed = if (retryMissed) emptySet() else before.missed.filterTo(hashSetOf()) { it in groups },
                separate = files.map { it.path }.filterTo(hashSetOf()) { it in before.separate },
                picked = before.picked.filterTo(hashSetOf()) { it in groups }
            )
        }
        val todo = index.unknown.filter { it.key !in index.missed }
        log.i { "${files.size} videos, ${index.groups.size} titles, ${todo.size} to look up" }
        var done = 0
        var failedInARow = 0
        for (batch in todo.chunked(LOOKUPS_AT_ONCE)) {
            onProgress(done, todo.size)
            val found = coroutineScope { batch.map { group -> async { group.key to lookUp(group) } }.awaitAll() }
            done += batch.size
            val save = done % SAVE_EVERY == 0
            update(diskId, save) { current ->
                current.copy(
                    // What the user picked by hand in the meantime wins.
                    titles = found.mapNotNull { (key, result) -> (result as? Lookup.Found)?.let { key to it.title } }.toMap() + current.titles,
                    missed = current.missed + found.mapNotNull { (key, result) -> key.takeIf { result is Lookup.Missed } }
                )
            }
            if (save) onSaved()
            // No network: the rest is looked up the next time.
            failedInARow = if (found.all { it.second is Lookup.Failed }) failedInARow + 1 else 0
            if (failedInARow == GIVE_UP_AFTER) break
        }
        update(diskId) { it }
        true
    }

    suspend fun search(kind: ServerMediaKind, text: String): List<DiskCandidate> = withContext(Dispatchers.IO) { finder.search(kind, text) }

    /** The user says what the files of [group] are, or only [file] when others have the same name. Kept at once. */
    suspend fun identify(diskId: String, group: DiskGroup, choice: DiskCandidate, file: DiskFile? = null) = withContext(Dispatchers.IO) {
        val alone = file?.takeIf { group.files.size > 1 }
        val key = alone?.let(DiskIndex::separateKey) ?: group.key
        val title = DiskTitle(choice.imdb, group.kind, choice.name, choice.year, choice.poster)
        update(diskId) { index ->
            index.copy(
                titles = index.titles + (key to title),
                missed = index.missed - key,
                picked = index.picked + key,
                separate = if (alone == null) index.separate else index.separate + alone.path
            )
        }
    }

    /** Fills in the summary, the pictures and the episodes of a title the user has just chosen. */
    suspend fun complete(diskId: String, kind: ServerMediaKind, choice: DiskCandidate) = withContext(Dispatchers.IO) {
        val title = finder.describe(kind, choice)
        update(diskId) { index ->
            index.copy(titles = index.titles.mapValues { (_, known) -> if (known.kind == kind && known.imdb == title.imdb) title else known })
        }
    }

    fun forget(diskId: String): Unit = synchronized(lock) {
        indexes.remove(diskId)
        store(diskId).delete()
    }

    private suspend fun lookUp(group: DiskGroup): Lookup = try {
        finder.find(group)?.let(Lookup::Found) ?: Lookup.Missed
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        log.w { "A title could not be looked up: ${error.message}" }
        Lookup.Failed
    }

    private fun update(diskId: String, save: Boolean = true, change: (DiskIndex) -> DiskIndex): DiskIndex = synchronized(lock) {
        change(index(diskId)).also { updated ->
            indexes[diskId] = updated
            if (save) write(diskId, updated)
        }
    }

    private fun write(diskId: String, index: DiskIndex) {
        val target = store(diskId)
        runCatching {
            target.parentFile?.mkdirs()
            val draft = File(target.path + ".tmp")
            draft.writeText(json.encodeToString(DiskIndex.serializer(), index))
            Files.move(draft.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }.onFailure { log.w(it) { "Unable to save the list of a disk" } }
    }

    private fun store(diskId: String) = File(folder, "$diskId.json")

    private sealed interface Lookup {
        class Found(val title: DiskTitle) : Lookup
        data object Missed : Lookup

        /** No network: tried again at the next reading. */
        data object Failed : Lookup
    }

    private companion object {
        const val LOOKUPS_AT_ONCE = 4
        const val SAVE_EVERY = 60
        const val GIVE_UP_AFTER = 3
    }
}
