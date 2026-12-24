package com.nuvio.app.nawflix.disk

import com.nuvio.app.features.servers.ServerConnection
import com.nuvio.app.features.servers.ServerMediaKind
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class DiskMatchTest {
    private fun found(vararg titles: Pair<String, Int?>) = titles.map { (name, year) -> DiskCandidate("tt$name", name, year) }

    private fun chosen(title: String, year: Int?, results: List<DiskCandidate>) = rankCandidates(title, year, results).firstOrNull()?.let { "${it.name} ${it.year}" }

    @Test
    fun trustsTheSearchForFrenchTitles() {
        assertEquals("The Lion King 1994", chosen("Le Roi Lion", null, found("The Lion King" to 1994, "The Lion King" to 2019)))
        assertEquals("The Lion King 2019", chosen("Le Roi Lion", 2019, found("The Lion King" to 1994, "The Lion King" to 2019)))
        assertEquals(
            "Malcolm in the Middle 2000",
            chosen("Malcolm", null, found("Malcolm in the Middle" to 2000, "Malcolm in the Middle: Life's Still Unfair" to 2026, "Malcolm & Eddie" to 1996, "Malcolm" to 2022))
        )
        assertEquals("Shrek 2 2004", chosen("shrek 2", 2004, found("Shrek" to 2001, "Shrek 2" to 2004)))
    }

    @Test
    fun prefersNothingToAWrongTitle() {
        // A home video named after a summer.
        assertEquals(null, chosen("Vacances", 2019, found("Vacation" to 2015, "Monsieur Hulot's Holiday" to 1953, "Forced Vacation" to 2025)))
        assertEquals(null, chosen("H", null, found("House of the Dragon" to 2022, "Slow Horses" to 2022)))
        assertEquals(null, chosen("Anniversaire Mamie", null, emptyList()))
        assertEquals(null, chosen("Mon film de vacances", null, found("Le Film de mon père" to 2022)))
        assertEquals("Mon oncle 1958", chosen("Mon oncle", null, found("Mon oncle" to 1958)))
    }

    private fun episode(path: String): DiskFile {
        val name = DiskNames.read(path, maxYear = 2027)
        return DiskFile(path, 10L, 0L, ServerMediaKind.SERIES, name.title, name.year, name.season, name.episode, name.lastEpisode)
    }

    @Test
    fun findsTheFileOfAnEpisode() {
        val files = listOf("Lost.S01E01-E02.mkv", "Lost.S01E03.mkv", "[Sub] Naruto - 30.mkv").map(::episode)
        val lost = DiskTitle("tt1", ServerMediaKind.SERIES, "Lost")
        val naruto = DiskTitle(
            "tt2", ServerMediaKind.SERIES, "Naruto",
            episodes = (1..26).map { DiskEpisode(1, it, "") } + (1..26).map { DiskEpisode(2, it, "") }
        )
        val index = DiskIndex(files, mapOf(files[0].group to lost, files[2].group to naruto))
        assertEquals(listOf("Lost.S01E01-E02.mkv"), index.episodes("tt1", 1, 2).map { it.name })
        assertEquals(listOf("Lost.S01E03.mkv"), index.episodes("tt1", 1, 3).map { it.name })
        assertEquals(emptyList<String>(), index.episodes("tt1", 1, 4).map { it.name })
        // Counted from the first season: 30 is the fourth of season 2.
        assertEquals(listOf("[Sub] Naruto - 30.mkv"), index.episodes("tt2", 2, 4).map { it.name })
        assertEquals(index, Json.decodeFromString(DiskIndex.serializer(), Json.encodeToString(DiskIndex.serializer(), index)))
    }

    @Test
    fun showsTheFoldersLikeAFileExplorer() {
        val files = listOf("Séries/Lost/Saison 1/E10.mkv", "Séries/Lost/Saison 1/E2.mkv", "Séries/Lost/Saison 2/E1.mkv", "Zorro.mkv", "Films/Shrek.mkv").map(::episode)
        val connection = ServerConnection("disk-a", "disk", "Mon disque", "", "a", "", "", credentialRef = "", useCatalogMetadata = true)
        val disk = DiskState(connection, true, null, DiskIndex(files))
        val root = folderTree(files)
        fun rows(vararg open: String) = treeRows(disk, root, open.mapTo(hashSetOf()) { "folder|disk-a|$it" }).map { row ->
            "  ".repeat(row.depth) + when (row) {
                is TreeRow.Folder -> "${row.name}/ ${row.folder.count}"
                is TreeRow.File -> row.file.name
            }
        }
        assertEquals(listOf("Mon disque/ 5", "  Films/ 1", "  Séries/ 3", "  Zorro.mkv"), rows())
        assertEquals(listOf("Mon disque/ 5"), rows(""))
        assertEquals(
            listOf("Mon disque/ 5", "  Films/ 1", "  Séries/ 3", "    Lost/ 3", "      Saison 1/ 2", "        E2.mkv", "        E10.mkv", "      Saison 2/ 1", "  Zorro.mkv"),
            rows("Séries", "Séries/Lost", "Séries/Lost/Saison 1"),
        )
        assertEquals("Séries/Lost", placeOf(files.take(3)))
        assertEquals("Séries/Lost/Saison 1/E10.mkv", placeOf(files.take(2)))
        assertEquals("Films/Shrek.mkv", placeOf(files))
    }

    @Test
    fun keepsUnknownFilesApart() {
        val film = DiskFile("Truc.mkv", 1L, 0L, ServerMediaKind.MOVIE, "Truc")
        assertEquals(listOf("Truc"), DiskIndex(listOf(film)).unknown.map { it.name })
    }
}
