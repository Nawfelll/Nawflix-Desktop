package com.nuvio.app.nawflix

import com.nuvio.app.core.storage.DesktopStorage

internal object DesktopNawflixPlatform : NawflixPlatform {
    private val store = DesktopStorage.store("nawflix")

    override fun load(key: String): String? = store.getString(key)
    override fun save(key: String, value: String) = store.putString(key, value)
    override fun play(cue: NawflixCue) = UiSounds.play(cue)
    override var soundsEnabled by UiSounds::enabled
    override suspend fun sendPlaylists(json: String, onStep: (ProjectorStep) -> Unit) = ProjectorSender.send(json, onStep)
}
