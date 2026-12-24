package com.nuvio.app.nawflix.disk

import com.nuvio.app.features.servers.DISK_PROVIDER_ID
import com.nuvio.app.features.servers.ServerCatalog
import com.nuvio.app.features.servers.ServerConnection
import com.nuvio.app.features.servers.ServerMediaKind
import com.nuvio.app.features.servers.ServerPlayback
import com.nuvio.app.features.servers.ServerProviders
import com.nuvio.app.features.servers.ServerRepository
import com.nuvio.app.features.servers.ServerStreams
import com.nuvio.app.features.servers.diskConnectionId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.File
import java.net.URI
import kotlin.io.path.createTempDirectory
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DiskProviderTest {
    private val base = createTempDirectory("nawflix-disk").toFile()
    private val root = File(base, "disque é #1")
    private val library = DiskLibrary(File(base, "index"), object : DiskTitleFinder() {
        override suspend fun search(kind: ServerMediaKind, text: String) = listOfNotNull(
            when (text) {
                "Shrek" -> DiskCandidate("tt0126029", "Shrek", 2001)
                "Dune" -> DiskCandidate("tt1160419", "Dune", 2021)
                "Lost" -> DiskCandidate("tt0411008", "Lost", 2004)
                else -> null
            },
        )

        override suspend fun describe(kind: ServerMediaKind, choice: DiskCandidate) = DiskTitle(
            choice.imdb, kind, choice.name, choice.year,
            episodes = if (kind == ServerMediaKind.SERIES) listOf(DiskEpisode(1, 1, "Pilote"), DiskEpisode(1, 2, "Suite")) else emptyList(),
        )
    })
    private val provider = DiskProvider(library)
    private val connectionId = diskConnectionId("abcd-1234")

    @Before
    fun plug() = runBlocking {
        listOf("Films/Shrek (2001) 1080p.mkv", "Films/Shrek (2001) 1080p.fr.srt", "Séries/Lost/Saison 1/S01E01.mkv", "Truc bizarre.avi", "Dune.mkv", "Vieux/Dune.mkv", "Lost/Lost - Bonus.mkv", "Windows/intro.mp4")
            .forEach { File(root, it).apply { parentFile.mkdirs() }.writeText("x") }
        ServerProviders.registered += provider
        library.attach(listOf(DiskVolume("abcd-1234", "Films de Léo", root)))
        ServerRepository.ensureLoaded()
        ServerRepository.setAttachedDisks(setOf("abcd-1234"))
        ServerRepository.store(
            ServerConnection(
                connectionId, DISK_PROVIDER_ID, "Films de Léo", "", "abcd-1234", "", "",
                credentialRef = connectionId, useCatalogMetadata = true,
            ),
            token = "disk",
        )
        assertTrue(library.scan("abcd-1234", retryMissed = false, onProgress = { _, _ -> }, onSaved = {}))
        ServerRepository.refreshLibraries(connectionId)
    }

    @After
    fun unplug() {
        ServerRepository.remove(connectionId)
        ServerRepository.setAttachedDisks(emptySet())
        ServerProviders.registered -= provider
        base.deleteRecursively()
    }

    @Test
    fun homeShowsTheFilmsAndSeriesOfTheDisk() {
        assertEquals(listOf("Films du disque", "Séries du disque"), ServerCatalog.homeDefinitions().map { it.defaultTitle })
        assertEquals(listOf("Films du disque", "Séries du disque", "À identifier"), ServerCatalog.libraries().map { it.title })
        assertTrue(ServerCatalog.homeDefinitions().all { ServerCatalog.isDiskKey(it.key) })
    }

    @Test
    fun theFileOfTheDiskIsFoundAndReady() = runBlocking {
        val source = ServerStreams.sources("movie", "tt0126029", null, null).single()
        assertTrue(source.onDisk)
        val prepared = ServerPlayback.prepare(source.load().streams.single())
        val url = assertNotNull(prepared.url)
        assertEquals("Shrek (2001) 1080p.mkv", File(URI(url)).takeIf { it.isFile }?.name)
        assertEquals(listOf("fr"), prepared.externalSubtitles.map { it.language })
        ServerPlayback.stop(url)

        assertTrue(ServerStreams.isOnDisk("series", "tt0411008:1:1", 1, 1))
        assertFalse(ServerStreams.isOnDisk("series", "tt0411008:1:2", 1, 2))
        assertFalse(ServerStreams.isOnDisk("movie", "tt0000001", null, null))
        assertEquals("Lost", ServerCatalog.storedMeta("series", "tt0411008")?.name)
    }

    private fun behind(id: String) = Disks.matches(
        DisksState(listOf(DiskState(ServerRepository.connection(connectionId)!!, true, null, library.index("abcd-1234")))),
        ServerMediaKind.MOVIE, id, null,
    )

    @Test
    fun oneOfTwoFilmsWithTheSameNameCanBeCorrected() = runBlocking {
        assertFalse(ServerStreams.isOnDisk("movie", "tt0087182", null, null))
        val group = behind("tt1160419").single().group
        assertEquals(2, group.files.size)
        library.identify("abcd-1234", group, DiskCandidate("tt0087182", "Dune", 1984), group.files.single { it.path == "Vieux/Dune.mkv" })
        // Found at once, although it was looked for just before.
        assertTrue(ServerStreams.isOnDisk("movie", "tt0087182", null, null))
        assertEquals(listOf("Dune.mkv"), behind("tt1160419").single().group.files.map { it.path })
        assertEquals(listOf("Vieux/Dune.mkv"), behind("tt0087182").single().group.files.map { it.path })

        // The choice survives another reading of the disk, even with everything looked up again.
        assertTrue(library.scan("abcd-1234", retryMissed = true, onProgress = { _, _ -> }, onSaved = {}))
        assertEquals(listOf("Vieux/Dune.mkv"), behind("tt0087182").single().group.files.map { it.path })
    }

    @Test
    fun aBonusIsNotTakenForAFilm() = runBlocking {
        val bonus = library.index("abcd-1234").unknown.single { it.files.first().path == "Lost/Lost - Bonus.mkv" }
        // Chosen by hand, it stays.
        library.identify("abcd-1234", bonus, DiskCandidate("tt0000009", "Bonus", null))
        library.scan("abcd-1234", retryMissed = false, onProgress = { _, _ -> }, onSaved = {})
        assertEquals(1, behind("tt0000009").size)
    }

    @Test
    fun nothingIsLeftOnceUnplugged() {
        ServerRepository.setAttachedDisks(emptySet())
        assertTrue(ServerCatalog.homeDefinitions().isEmpty())
        assertTrue(ServerStreams.sources("movie", "tt0126029", null, null).isEmpty())
        assertFalse(ServerRepository.hasDisk)
        // It is recognised when it comes back.
        ServerRepository.setAttachedDisks(setOf("abcd-1234"))
        assertEquals(2, ServerCatalog.homeDefinitions().size)
    }

    @Test
    fun disksStayOnThisComputer() {
        val snapshot = assertNotNull(ServerRepository.syncSnapshot(com.nuvio.app.features.profiles.ProfileRepository.activeProfileId))
        assertTrue(snapshot.servers.none { it.providerId == DISK_PROVIDER_ID })
        assertTrue(ServerRepository.applySync(snapshot, emptyList(), emptySet()))
        assertEquals(listOf(connectionId), ServerRepository.enabledConnections().map { it.id })
    }
}
