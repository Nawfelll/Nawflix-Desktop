package com.nuvio.app.nawflix

/** What Nawflix needs from the machine it runs on. The desktop app installs its own at startup. */
interface NawflixPlatform {
    fun load(key: String): String? = null
    fun save(key: String, value: String) = Unit
    fun play(cue: NawflixCue) = Unit

    var soundsEnabled: Boolean
        get() = false
        set(value) = Unit

    /** Sends the playlists to a projector running Nawflix on the same network. */
    suspend fun sendPlaylists(json: String, onStep: (ProjectorStep) -> Unit): ProjectorResult = ProjectorResult.NotFound
}

enum class NawflixCue { INTRO, TAB, SELECT, BACK }

enum class ProjectorStep { SEARCHING, WAITING_FOR_APPROVAL, SENDING }

sealed interface ProjectorResult {
    data class Sent(val device: String) : ProjectorResult
    data object NotFound : ProjectorResult
    data object Refused : ProjectorResult
    data object Failed : ProjectorResult
}

object Nawflix {
    var platform: NawflixPlatform = object : NawflixPlatform {}
}
