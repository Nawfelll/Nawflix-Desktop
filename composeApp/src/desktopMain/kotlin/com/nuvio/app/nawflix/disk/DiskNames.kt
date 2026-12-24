package com.nuvio.app.nawflix.disk

import java.text.Normalizer
import java.util.Locale

/** What the name of a video file says about it. [season] is null when the name only counts episodes. */
data class DiskName(
    val isEpisode: Boolean,
    val title: String,
    val year: Int? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val lastEpisode: Int? = episode,
    /** False for camera files and other names that say nothing about a film. */
    val searchable: Boolean = true
)

/** Reads film and series names the way people and release groups write them. */
object DiskNames {
    private val VIDEO = setOf(
        "mkv", "mp4", "avi", "m4v", "mov", "ts", "m2ts", "wmv", "mpg", "mpeg", "webm", "flv", "divx", "ogm", "3gp"
    )
    private val SKIPPED_FOLDERS = setOf(
        "\$recycle.bin", "system volume information", "lost.dir", "android", "found.000",
        "sample", "samples", "extras", "bonus", "featurettes", "trailers",
        // Windows and games: full of little videos that are not films.
        "windows", "windows.old", "program files", "program files (x86)", "programdata", "appdata", "recovery", "perflogs", "\$windows.~bt",
        "steamapps", "steamlibrary", "xboxgames", "windowsapps", "epic games", "riot games", "node_modules"
    )

    private val SEASON_EPISODE = Regex("""(?i)(?<![a-z0-9])s\s?(\d{1,2})[\s._-]*e(?:p|pisode)?[\s._]?(\d{1,4})(?:(?:[\s._]*-[\s._]*|)(?:e|ep)(\d{1,4})|-(\d{2,3})(?!\d))?(?![a-z0-9]*\d*p\b)""")
    private val CROSS = Regex("""(?i)(?<![a-z0-9])(\d{1,2})x(\d{2,3})(?:-(?:\d{1,2}x)?(\d{2,3}))?(?![a-z0-9])""")
    private val WORDS = Regex("""(?i)(?<![a-z])(?:saison|season)[\s._-]*(\d{1,2})[\s._,-]*(?:[eé]pisode|ep|e)[\s._-]*(\d{1,4})""")
    private val EPISODE_ONLY = Regex("""(?i)(?<![a-z0-9])(?:[eé]pisode|ep|e)[\s._-]*(\d{1,4})(?![a-z0-9])""")
    private val LEADING_NUMBER = Regex("""^\s*(\d{1,3})(?=\s*(?:$|[\s._-]))""")
    private val DASH_NUMBER = Regex("""\s-\s(\d{1,4})(?:v\d)?(?=\s*(?:$|[\[(\s-]))""")
    private val SEASON_FOLDER = Regex("""(?i)(?:^|.*[\s._-])(?:saison|season|s)[\s._-]*(\d{1,2})(?![a-z0-9]).*""")
    private val ONLY_SEASON = Regex("""(?i)^\s*(?:saison|season|s)[\s._-]*\d{1,2}.*""")
    private val SPECIALS = Regex("""(?i)^\s*(?:specials?|hors[\s-]s[eé]rie|oav|ova)s?\s*$""")

    private val YEAR = Regex("""(?<!\d)(19\d{2}|20\d{2})(?!\d)""")
    private val SITE = Regex("""(?i)^\s*(?:\[[^\]]*]|\(?\s*(?:www\.)?[a-z0-9-]+\.(?:com|net|org|pw|tv|fr|me|to|ws|cc|li|info)\s*\)?\s*[-_ ])\s*""")
    private val BRACKETS = Regex("""\[[^\]]*]|\{[^}]*}|\([^)]*\)""")
    private val CAMERA = Regex("""(?i)^(?:img|vid|dsc|dscn|mvi|gopr|gh\d\d|gx\d\d|dji|pxl|mov|whatsapp|screen|capture|record)[\s._-]*\d.*|^\d{6,}.*|^\d{4}-\d{2}-\d{2}.*""")

    /** Extras of a film or series, openings without credits included. "Family - Bonus" is not the film "Bonus Family". */
    private val BONUS = Regex(
        """(?i)(?<![\p{L}\d])(?:bonus|making[\s._-]*of|featurettes?|creditless|nc(?:op|ed)\d*|teaser|bande[\s._-]*annonce|deleted[\s._-]*scenes?|sc[eè]nes?[\s._-]*coup[eé]es?|behind[\s._-]*the[\s._-]*scenes|b[eê]tisier)(?![\p{L}\d])"""
    )

    /** Words that only release names contain: the title stops there. */
    private val RELEASE = setOf(
        "2160p", "1080p", "1080i", "720p", "576p", "480p", "4k", "uhd", "bluray", "blu", "bdrip", "brrip", "bdremux", "webrip", "webdl",
        "hdtv", "hdrip", "dvdrip", "dvd", "dvdscr", "hdlight", "4klight", "mhd", "remux", "x264", "x265", "h264", "h265", "hevc",
        "avc", "xvid", "divx", "av1", "10bit", "hdr", "hdr10", "sdr", "ac3", "eac3", "dts", "aac", "ddp5", "ddp", "truehd", "atmos",
        "vostfr", "vff", "vfq", "vfi", "vf2", "truefrench", "subfrench", "vost", "stfr", "mkv", "avi", "mp4", "hddvd", "telesync", "hdcam", "bdmv"
    )

    /** Release words that are also ordinary words: they only count next to another release word or at the very end. */
    private val WEAK = setOf(
        "french", "multi", "vf", "vo", "web", "dl", "extended", "unrated", "proper", "repack", "remastered", "ts", "cam", "hd", "fr",
        "english", "en", "light", "ray", "custom", "integrale", "complete", "final", "version", "longue", "directors", "cut", "cd1", "cd2", "part"
    )
    private val STRONG_WEAK = setOf("french", "multi", "vf", "vo", "hd", "extended", "unrated", "repack", "remastered", "cd1", "cd2")

    fun isVideo(path: String): Boolean {
        val name = path.substringAfterLast('/')
        // macOS leaves a "._" twin next to every file it copies.
        if (name.startsWith(".") || name.substringAfterLast('.', "").lowercase(Locale.ROOT) !in VIDEO) return false
        val base = name.substringBeforeLast('.').lowercase(Locale.ROOT)
        return !(base == "sample" || base.endsWith("-sample") || base.endsWith(".sample") || base.endsWith("-trailer"))
    }

    fun isSkippedFolder(name: String): Boolean = name.startsWith(".") || name.lowercase(Locale.ROOT) in SKIPPED_FOLDERS

    /** [path] is relative to the disk, with `/` between folders. */
    fun read(path: String, maxYear: Int = java.time.Year.now().value + 1): DiskName {
        val folders = path.split('/').dropLast(1)
        val raw = path.substringAfterLast('/').substringBeforeLast('.')
        val name = raw.replace(SITE, "").ifBlank { raw }
        val folderSeason = folders.lastOrNull()?.let(::folderSeason)

        val exact = SEASON_EPISODE.find(name) ?: CROSS.find(name) ?: WORDS.find(name)
        if (exact != null) {
            val numbers = exact.groupValues.drop(1).filter { it.isNotEmpty() }.map { it.toInt() }
            return episode(name.substring(0, exact.range.first), folders, numbers[0], numbers[1], numbers.getOrNull(2), maxYear)
        }
        EPISODE_ONLY.find(name)?.let { match ->
            return episode(name.substring(0, match.range.first), folders, folderSeason, match.groupValues[1].toInt(), null, maxYear)
        }
        if (folderSeason != null) {
            val number = LEADING_NUMBER.find(name) ?: DASH_NUMBER.find(name)
            if (number != null) {
                val before = name.substring(0, number.range.first)
                return episode(before, folders, folderSeason, number.groupValues[1].toInt(), null, maxYear)
            }
        }
        // "[Group] One Piece - 1071 (1080p)": anime releases count episodes without seasons.
        if (raw.trimStart().startsWith("[")) {
            DASH_NUMBER.find(name)?.let { match ->
                return episode(name.substring(0, match.range.first), folders, null, match.groupValues[1].toInt(), null, maxYear)
            }
        }
        return film(name, folders, maxYear)
    }

    /** The quality and the language written in the file name, such as "1080p" and "VF". */
    fun quality(name: String): String? {
        val words = words(name).map { it.lowercase(Locale.ROOT) }
        return when {
            words.any { it == "2160p" || it == "4k" || it == "uhd" || it == "4klight" } -> "4K"
            words.any { it == "1080p" || it == "1080i" } -> "1080p"
            words.any { it == "720p" } -> "720p"
            words.any { it == "576p" } -> "576p"
            words.any { it == "480p" } -> "480p"
            words.any { it == "dvdrip" } -> "DVD"
            else -> null
        }
    }

    fun language(name: String): String? {
        val words = words(name).map { it.lowercase(Locale.ROOT) }.toSet()
        return when {
            "multi" in words -> "Multi"
            words.any { it == "vostfr" || it == "subfrench" || it == "vost" || it == "stfr" } -> "VOSTFR"
            words.any { it == "vff" || it == "truefrench" || it == "vf2" } -> "VFF"
            "vfq" in words -> "VFQ"
            words.any { it == "vf" || it == "french" || it == "vfi" } -> "VF"
            else -> null
        }
    }

    /** Lowercase, no accents, no punctuation: two spellings of a title become the same text. */
    fun normalize(title: String): String =
        Normalizer.normalize(title.lowercase(Locale.ROOT).replace("œ", "oe").replace("æ", "ae").replace("&", " et "), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
            .split(Regex("""[^\p{L}\p{Nd}]+"""))
            .filter { it.isNotEmpty() }
            .joinToString(" ") { if (it == "and") "et" else it }

    private fun episode(before: String, folders: List<String>, season: Int?, episode: Int, last: Int?, maxYear: Int): DiskName {
        val own = title(before, maxYear)
        // "S01E04 - Le titre.mkv" in "Kaamelott/Saison 1": the series name is the first folder that is not a season.
        val named = own.takeIf { it.first.any(Char::isLetter) || (it.first.isNotEmpty() && folders.isEmpty()) }
            ?: folders.lastOrNull { !isSeasonOnly(it) }?.let { title(beforeSeason(it), maxYear) }
            ?: own
        return DiskName(
            isEpisode = true,
            title = named.first,
            year = named.second,
            season = season,
            episode = episode,
            lastEpisode = last?.takeIf { it in episode..(episode + 10) } ?: episode,
            searchable = named.first.isNotEmpty() && !isBonus(named.first, named.second)
        )
    }

    private fun film(name: String, folders: List<String>, maxYear: Int): DiskName {
        val camera = CAMERA.matches(name) && YEAR.find(name)?.range?.first != 0
        var found = title(name, maxYear)
        val meaningless = found.first.isEmpty() || normalize(found.first) in setOf("film", "movie", "video", "title", "titre", "vts 01 1")
        if (meaningless) folders.lastOrNull()?.let { found = title(it, maxYear) }
        val bonus = isBonus(name, found.second) || isBonus(folders.lastOrNull().orEmpty(), found.second)
        return DiskName(isEpisode = false, title = found.first.ifEmpty { name.trim() }, year = found.second, searchable = !camera && found.first.isNotEmpty() && !bonus)
    }

    /** With a year, it is a film that happens to have such a word in its title. */
    private fun isBonus(name: String, year: Int?): Boolean = year == null && BONUS.containsMatchIn(name)

    private fun folderSeason(name: String): Int? =
        if (SPECIALS.matches(name)) 0 else SEASON_FOLDER.matchEntire(name)?.groupValues?.get(1)?.toIntOrNull()

    private fun isSeasonOnly(name: String): Boolean = ONLY_SEASON.matches(name) || SPECIALS.matches(name)

    private fun beforeSeason(folder: String): String =
        Regex("""(?i)[\s._-]+(?:(?:saison|season)s?|s(?=\d)|int[eé]grale)[\s._-]*\d*""").find(folder)
            ?.let { folder.substring(0, it.range.first) } ?: folder

    private fun words(name: String): List<String> = name.split(Regex("""[\s._\-\[\](){},+]+""")).filter { it.isNotEmpty() }

    private fun title(text: String, maxYear: Int): Pair<String, Int?> {
        val year = YEAR.findAll(text).lastOrNull { match ->
            match.value.toInt() <= maxYear && text.substring(0, match.range.first).any(Char::isLetterOrDigit)
        }
        val head = if (year != null) text.substring(0, year.range.first).trimEnd().trimEnd('(', '[') else text
        val clean = head.replace(BRACKETS, " ").trim()
            // Dots stand for spaces in release names, but not in "Mr. Nobody" or "S.W.A.T.".
            .let { if (' ' in it) it.replace('_', ' ') else it.replace(Regex("""[._]+"""), " ") }
        val parts = clean.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        val end = parts.indices.firstOrNull { index -> index > 0 && endsTitle(parts, index) } ?: parts.size
        val title = parts.take(end).joinToString(" ").trim(' ', '-', '_', '.', ',', '(', '[', '+')
        return title to year?.value?.toInt()
    }

    private fun endsTitle(parts: List<String>, index: Int): Boolean {
        fun pieces(at: Int) = parts.getOrNull(at)?.lowercase(Locale.ROOT)?.trim('(', ')', '[', ']')?.split('-', '.').orEmpty().filter { it.isNotEmpty() }
        val current = pieces(index)
        if (current.any { it in RELEASE }) return true
        if (current.isEmpty() || current.none { it in WEAK }) return false
        // "The French Dispatch" keeps its name; "Shrek FRENCH DVDRip" and "Shrek FRENCH" lose the word.
        val next = pieces(index + 1)
        return if (next.isEmpty()) current.any { it in STRONG_WEAK } else next.any { it in RELEASE || it in WEAK }
    }
}
