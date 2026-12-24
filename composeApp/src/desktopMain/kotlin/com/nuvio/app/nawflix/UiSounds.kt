package com.nuvio.app.nawflix

import com.nuvio.app.core.storage.DesktopStorage
import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.DataLine
import kotlin.math.roundToInt

/**
 * The same sounds as Nawflix TV: intro from Mixkit (https://mixkit.co), interface from the SND01 kit
 * (https://snd.dev). Every call returns at once, the sound card is only touched on one background thread.
 */
internal object UiSounds {
    private const val KEY_ENABLED = "ui_sounds"
    private val store = DesktopStorage.store("nawflix_audio")
    private val player = Executors.newSingleThreadExecutor { task ->
        Thread(task, "nawflix-sounds").apply { isDaemon = true }
    }
    private val clips = HashMap<NawflixCue, Clip>()

    @Volatile
    var enabled: Boolean = store.getBoolean(KEY_ENABLED) ?: true
        set(value) {
            field = value
            store.putBoolean(KEY_ENABLED, value)
        }

    private fun volume(cue: NawflixCue) = when (cue) {
        NawflixCue.INTRO -> .5f
        NawflixCue.TAB -> .16f
        NawflixCue.SELECT -> .28f
        NawflixCue.BACK -> .18f
    }

    fun play(cue: NawflixCue) {
        if (!enabled) return
        player.execute {
            // No sound card, or one that is busy: stay silent.
            runCatching {
                val clip = clips.getOrPut(cue) { open(cue) }
                clip.stop()
                clip.framePosition = 0
                clip.start()
            }
        }
    }

    /** Opens the interface sounds ahead of the first click. */
    fun warmUp() = player.execute {
        NawflixCue.entries.forEach { cue -> runCatching { clips.getOrPut(cue) { open(cue) } } }
    }

    private fun open(cue: NawflixCue): Clip {
        val path = "sounds/${cue.name.lowercase()}.wav"
        val stream = checkNotNull(UiSounds::class.java.classLoader.getResourceAsStream(path)) { path }
        val (format, samples) = AudioSystem.getAudioInputStream(stream.buffered()).use { it.format to it.readAllBytes() }
        scale(samples, format, volume(cue))
        val clip = AudioSystem.getLine(DataLine.Info(Clip::class.java, format)) as Clip
        clip.open(format, samples, 0, samples.size)
        return clip
    }

    /** Applies the volume to the samples: not every sound card offers a gain control. */
    private fun scale(samples: ByteArray, format: AudioFormat, volume: Float) {
        check(format.sampleSizeInBits == 16 && !format.isBigEndian)
        for (i in 0 until samples.size - 1 step 2) {
            val sample = (samples[i].toInt() and 0xFF) or (samples[i + 1].toInt() shl 8)
            val scaled = (sample * volume).roundToInt()
            samples[i] = scaled.toByte()
            samples[i + 1] = (scaled shr 8).toByte()
        }
    }
}
