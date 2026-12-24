package com.nuvio.app.nawflix.disk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiskNamesTest {
    private fun film(path: String, title: String, year: Int? = null) {
        val name = DiskNames.read(path, maxYear = 2027)
        assertEquals(path, "film $title $year", "${if (name.isEpisode) "episode" else "film"} ${name.title} ${name.year}")
    }

    private fun episode(path: String, title: String, season: Int?, episode: Int, last: Int = episode) {
        val name = DiskNames.read(path, maxYear = 2027)
        assertEquals(
            path,
            "$title S$season E$episode-$last",
            "${name.title} S${name.season} E${name.episode}-${name.lastEpisode}".let { if (name.isEpisode) it else "film: $it" }
        )
    }

    @Test
    fun readsFilms() {
        film("Films/Shrek.2001.MULTI.1080p.BluRay.x264-GROUP.mkv", "Shrek", 2001)
        film("Le Roi Lion.avi", "Le Roi Lion")
        film("Films/Le Roi Lion (1994).mkv", "Le Roi Lion", 1994)
        film("Le.Voyage.de.Chihiro.FRENCH.DVDRip.XviD.avi", "Le Voyage de Chihiro")
        film("The French Dispatch.mkv", "The French Dispatch")
        film("The.French.Dispatch.2021.VOSTFR.1080p.mkv", "The French Dispatch", 2021)
        film("Blade.Runner.2049.2017.1080p.mkv", "Blade Runner 2049", 2017)
        film("Blade Runner 2049.mkv", "Blade Runner 2049")
        film("1917.mkv", "1917")
        film("1917.2019.TRUEFRENCH.mkv", "1917", 2019)
        film("2012 (2009).mkv", "2012", 2009)
        film("[ Torrent9.pw ] Very.Bad.Trip.2009.FRENCH.BDRip.avi", "Very Bad Trip", 2009)
        film("www.site.com - Intouchables.2011.avi", "Intouchables", 2011)
        film("Intouchables [1080p] [VF].mkv", "Intouchables")
        film("Shrek FRENCH.avi", "Shrek")
        film("Shrek 2 (2004)/film.mkv", "Shrek 2", 2004)
        film("Mr. Nobody.mkv", "Mr. Nobody")
        film("Spider-Man.No.Way.Home.2021.4K.HDR.mkv", "Spider-Man No Way Home", 2021)
        film("Mission Impossible - 06 - Fallout.mkv", "Mission Impossible - 06 - Fallout")
        film("Films/Se7en.1995.mkv", "Se7en", 1995)
        film("Ocean's Eleven.mp4", "Ocean's Eleven")
        film("E.T. l'extra-terrestre (1982).mkv", "E.T. l'extra-terrestre", 1982)
    }

    @Test
    fun readsEpisodes() {
        episode("Breaking.Bad.S01E04.mkv", "Breaking Bad", 1, 4)
        episode("Séries/Breaking Bad/S01E04.mkv", "Breaking Bad", 1, 4)
        episode("Séries/Kaamelott/Saison 1/04 - Le Chevalier mystère.avi", "Kaamelott", 1, 4)
        episode("Kaamelott/Saison 2/Kaamelott - 2x05 - Titre.avi", "Kaamelott", 2, 5)
        episode("Friends Saison 3 Episode 12.mkv", "Friends", 3, 12)
        episode("Friends/Saison 3/Episode 12.mkv", "Friends", 3, 12)
        episode("Friends/Friends - Saison 03/Friends E12.mkv", "Friends", 3, 12)
        episode("The.Office.US.S02E01E02.1080p.WEB-DL.mkv", "The Office US", 2, 1, 2)
        episode("Lost.S01E01-E02.mkv", "Lost", 1, 1, 2)
        episode("Lost.S01E01-02.mkv", "Lost", 1, 1, 2)
        episode("Lost - s1 e4 - Walkabout.mkv", "Lost", 1, 4)
        episode("Doctor.Who.2005.S01E01.FRENCH.avi", "Doctor Who", 1, 1)
        episode("[SubsPlease] One Piece - 1071 (1080p) [ABCD].mkv", "One Piece", null, 1071)
        episode("Naruto/Naruto Ep 012 VF.avi", "Naruto", null, 12)
        episode("Kaamelott.Saison.1.FRENCH.DVDRip/Kaamelott.S01E10.avi", "Kaamelott", 1, 10)
        episode("Kaamelott Saison 1/S01E10.avi", "Kaamelott", 1, 10)
        episode("24.S01E03.mkv", "24", 1, 3)
        episode("Malcolm/Specials/01 - Bonus.mkv", "Malcolm", 0, 1)
        episode("Dark.S01E05.1080p.mkv", "Dark", 1, 5)
    }

    @Test
    fun leavesOutWhatIsNotAFilm() {
        assertTrue(DiskNames.isVideo("Films/Shrek.MKV"))
        assertFalse(DiskNames.isVideo("Films/._Shrek.mkv"))
        assertFalse(DiskNames.isVideo("Films/Shrek.srt"))
        assertFalse(DiskNames.isVideo("Shrek/shrek-sample.mkv"))
        assertTrue(DiskNames.isSkippedFolder("\$RECYCLE.BIN"))
        assertFalse(DiskNames.read("DCIM/VID_20230512_101010.mp4").searchable)
        assertFalse(DiskNames.read("20230512_101010.mp4").searchable)
        for (bonus in listOf(
            "Family/Family - Bonus.mkv", "Family Bonus 01.mkv", "Bonus Family.mkv", "[Sub] Family Bonus - 01 [1080p].mkv",
            "Family/Family Bonus 1080p/interview.mkv", "Family_NCOP1.mkv", "Shrek - Making of.avi", "Shrek.Scènes.coupées.avi",
        )) assertFalse(bonus, DiskNames.read(bonus).searchable)
        for (real in listOf(
            "Bonus.Family.2017.1080p.mkv", "Family/Family S01E01.mkv", "[Sub] Spy x Family - 01.mkv", "Malcolm/Specials/01 - Bonus.mkv", "Trailer Park Boys.mkv",
        )) assertTrue(real, DiskNames.read(real).searchable)
    }

    @Test
    fun readsQualityAndLanguage() {
        assertEquals("4K", DiskNames.quality("Dune.2021.2160p.mkv"))
        assertEquals("1080p", DiskNames.quality("Dune [1080p].mkv"))
        assertEquals("Multi", DiskNames.language("Dune.2021.MULTI.VFF.2160p.mkv"))
        assertEquals("VOSTFR", DiskNames.language("Dune VOSTFR.mkv"))
        assertEquals(null, DiskNames.language("Dune.mkv"))
        assertEquals("asterix et obelix mission cleopatre", DiskNames.normalize("Astérix & Obélix : Mission Cléopâtre"))
    }
}
