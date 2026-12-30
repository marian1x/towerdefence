package com.marian1x.agesofsiege.game

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlin.concurrent.thread
import kotlin.math.exp
import kotlin.math.min
import kotlin.random.Random

/**
 * Sound effects, adaptive music and vibration. The recordings in assets/sfx are made by
 * tools/audio/effects.py; files that end in _0, _1, ... are variants of one sound.
 */
class Audio(appContext: Context, private val prefs: Prefs) {
    private val context: Context = appContext.applicationContext
    private val pool = SoundPool.Builder()
        .setMaxStreams(24)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build()

    private class Sound {
        val ids = ArrayList<Int>()
        var lastVariant = -1
        var lastPlayed = 0L
    }

    private val sounds = HashMap<String, Sound>()
    private val rnd = Random(5)
    /** How crowded the last moments were; big fights do not turn into noise. */
    private var crowd = 0f
    private var crowdAt = 0L
    @Volatile private var released = false
    val music = Music(context)

    init {
        thread(name = "sfx-loader", isDaemon = true) {
            val names = runCatching { context.assets.list("sfx")?.toList() }.getOrNull().orEmpty()
            val files = names.filter { it.endsWith(".ogg") }.map { it.removeSuffix(".ogg").replace(Regex("_\\d$"), "") to it }
            // The menus speak first, so their sounds load first.
            for ((key, file) in files.sortedBy { (k, _) -> FIRST.indexOf(k).let { if (it < 0) FIRST.size else it } }) {
                if (released) break
                runCatching {
                    val id = context.assets.openFd("sfx/$file").use { fd -> pool.load(fd, 1) }
                    synchronized(sounds) { sounds.getOrPut(key) { Sound() }.ids += id }
                }.onFailure { Log.w("AgesOfSiege", "sfx $file", it) }
            }
        }
    }

    /**
     * Plays a variant of [name] unless it played in the last [minGapMs]. [pan] runs from -1 (left) to
     * 1 (right). Musical sounds follow the key of the soundtrack, fanfares push it back for a moment.
     */
    fun play(name: String, volume: Float = 1f, rate: Float = 1f, minGapMs: Long = 45L, pan: Float = 0f) {
        FANFARES[name]?.let { (level, seconds) -> music.duck(level, seconds) }
        val now = SystemClock.uptimeMillis()
        var v = prefs.sfxVolume * volume
        if (v <= 0.01f) return
        val id = synchronized(sounds) {
            val s = sounds[name] ?: return
            if (s.ids.isEmpty() || now - s.lastPlayed < minGapMs) return
            var k = rnd.nextInt(s.ids.size)
            if (k == s.lastVariant) k = (k + 1) % s.ids.size
            s.lastVariant = k
            s.lastPlayed = now
            s.ids[k]
        }
        crowd = crowd * exp(-(now - crowdAt) / 350f) + 1f
        crowdAt = now
        if (minGapMs > 0) v *= 1f / (1f + 0.05f * (crowd - 4f).coerceAtLeast(0f))
        val r = when (name) {
            in IN_KEY -> rate * music.keyRate
            in FANFARES -> rate
            else -> rate * (0.95f + rnd.nextFloat() * 0.1f)
        }
        val p = pan.coerceIn(-1f, 1f) * 0.75f
        pool.play(id, v * min(1f, 1f - p), v * min(1f, 1f + p), if (minGapMs > 0) 1 else 2, 0, r.coerceIn(0.5f, 2f))
    }

    // ------------------------------------------------------------ vibration

    private val vibrator: Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    fun haptic(ms: Long, strength: Int = 120) {
        if (!prefs.haptics) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching { v.vibrate(VibrationEffect.createOneShot(ms, strength.coerceIn(1, 255))) }
    }

    fun hapticPattern(timings: LongArray, amplitudes: IntArray) {
        if (!prefs.haptics) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        runCatching { v.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1)) }
    }

    fun pause() = music.pause()
    fun resume() = music.resume(prefs.musicVolume)
    fun applyVolumes() = music.setVolume(prefs.musicVolume)

    fun release() {
        released = true
        music.stop()
        pool.release()
    }

    private companion object {
        /** Sounds with a melody or a chord that should fit the music under them. */
        val IN_KEY = setOf(
            "horn", "rally", "wave_clear", "treasure", "upgrade", "specialize", "confirm", "rank_up",
            "combo", "heal", "star", "offer", "select",
        )

        val FIRST = listOf("click", "whoosh", "wall", "open", "close", "page", "select", "toggle", "error", "confirm", "star", "reveal", "horn", "bong")

        /** Music level and seconds while these play. */
        val FANFARES = mapOf(
            "victory" to (0f to 5.2f), "defeat" to (0f to 5.4f), "achievement" to (0.3f to 3f),
            "reveal" to (0.2f to 3.8f), "secret" to (0.2f to 4f), "warhorn" to (0.4f to 3.2f),
            "horn" to (0.6f to 2f), "meteor_hit" to (0.5f to 0.8f), "nova" to (0.6f to 0.7f),
        )
    }
}

/** Lets Compose buttons click without passing the controller around. */
object UiSound {
    var audio: Audio? = null
    fun click() = audio?.play("click", 0.55f, minGapMs = 30)
    fun open() = audio?.play("open", 0.5f)
    fun close() = audio?.play("close", 0.45f)
    fun star(index: Int) = audio?.play("star", 0.8f, rate = SCALE[index.coerceIn(0, SCALE.size - 1)], minGapMs = 0)

    /** Pentatonic steps as playback rates, so that rising sounds stay in tune. */
    val SCALE = floatArrayOf(1f, 1.1225f, 1.2599f, 1.4983f, 1.6818f, 2f)
}
