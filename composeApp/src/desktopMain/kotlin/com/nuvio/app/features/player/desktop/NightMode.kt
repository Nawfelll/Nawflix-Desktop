package com.nuvio.app.features.player.desktop

import com.nuvio.app.nawflix.Nawflix
import com.nuvio.app.nawflix.VolumeEqual

/** Night mode: quiet voices come up, explosions and loud music come down. Kept from one film to the next. */
internal object NightMode {
    private const val KEY = "night_mode"
    private const val NIGHT = "acompressor=threshold=0.089:ratio=3:attack=10:release=600:makeup=1.8,alimiter=limit=0.9:level=disabled"

    /** Brings every film to the same loudness (the broadcast rule), then back to the usual sample rate. */
    private const val EQUAL = "loudnorm=I=-16:TP=-1.5:LRA=11,aresample=48000"

    var enabled: Boolean
        get() = Nawflix.platform.load(KEY) == "on"
        set(value) = Nawflix.platform.save(KEY, if (value) "on" else "off")

    /** The player of macOS and Linux has no such function yet. */
    fun apply(handle: Long) {
        if (handle == 0L) return
        try {
            val filters = listOfNotNull(EQUAL.takeIf { VolumeEqual.enabled }, NIGHT.takeIf { enabled })
            NativePlayerBridge.setAudioFilter(handle, if (filters.isEmpty()) "" else "lavfi=[${filters.joinToString(",")}]")
        } catch (_: UnsatisfiedLinkError) {
        }
    }
}
