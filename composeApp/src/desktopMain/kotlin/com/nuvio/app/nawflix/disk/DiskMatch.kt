package com.nuvio.app.nawflix.disk

import kotlin.math.abs

/** A film or series found by name. */
data class DiskCandidate(val imdb: String, val name: String, val year: Int?, val poster: String? = null)

/**
 * The search [results] that may be the title of a file, most likely first. The search knows French titles but answers
 * in English, so names rarely match: the order of the results and the year of the file decide. Nothing rather than a wrong film.
 */
internal fun rankCandidates(title: String, year: Int?, results: List<DiskCandidate>): List<DiskCandidate> {
    val wanted = DiskNames.normalize(title)
    val exact = results.take(EXACT_DEPTH).filter { DiskNames.normalize(it.name) == wanted }
    if (year != null) {
        fun near(candidate: DiskCandidate) = candidate.year != null && abs(candidate.year - year) <= 1
        return (exact.filter(::near).sortedBy { abs(it.year!! - year) } + results.take(NEAR_DEPTH).filter(::near)).distinct()
    }
    // "H" or "24" bring up anything that is popular.
    if (wanted.count(Char::isLetterOrDigit) < MIN_GUESS_LENGTH) return exact
    // "Mon film de vacances" is most likely a home video.
    if (title.trim().substringBefore(' ').lowercase() in PERSONAL) return exact
    // Far down the list, the same name is an obscure namesake: "Malcolm" is "Malcolm in the Middle".
    return (exact.filter { it in results.take(2) } + results.take(NEAR_DEPTH) + exact).distinct()
}

private val PERSONAL = setOf("mon", "ma", "mes", "notre", "nos")
private const val EXACT_DEPTH = 6
private const val NEAR_DEPTH = 3
private const val MIN_GUESS_LENGTH = 3
