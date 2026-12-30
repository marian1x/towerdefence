package com.marian1x.agesofsiege.game

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import com.marian1x.agesofsiege.core.LevelTheme
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Adaptive orchestral soundtrack. Each battlefield theme has a calm, a battle and a warlord recording
 * of the same piece (rendered by tools/audio) plus a nature loop. All of them run in step, and the
 * mixer fades between them, so the music follows the fight without ever restarting.
 */
class Music(private val context: Context) {
    /** 0 while the player builds, 1 in the thick of the battle. */
    @Volatile var intensity = 0f
    /** 0..1: a warlord is on the field, or the Keep is about to fall. */
    @Volatile var danger = 0f
    /** The game is paused: the music goes behind a door. */
    @Volatile var hushed = false

    /** Playback rate that moves an effect in D to the key of the current theme. */
    @Volatile var keyRate = 1f
        private set

    @Volatile private var running = false
    @Volatile private var paused = true
    @Volatile private var volume = 0.6f
    @Volatile private var wanted = ""
    @Volatile private var next: Piece? = null
    @Volatile private var duckLevel = 1f
    @Volatile private var duckFrames = 0
    private var track: AudioTrack? = null
    private var worker: Thread? = null
    private var loader: ExecutorService? = null
    private var frames: Map<String, Int> = emptyMap()

    /** A decoded stereo loop; it can play while the rest is still being decoded. */
    private class Loop(val frames: Int) {
        val pcm = ShortArray(frames * 2)
        @Volatile var filled = 0

        fun ready(at: Int) = filled >= frames || filled > at + RATE * 3 / 2
    }

    private class Piece {
        @Volatile var calm: Loop? = null
        @Volatile var battle: Loop? = null
        @Volatile var boss: Loop? = null
        @Volatile var nature: Loop? = null
        var gain = 0f
        var heat = 0f
        var menace = 0f
        var pos = 0
        var naturePos = 0
        // Layers that finish loading in the middle of a battle fade in.
        var battleReady = 0f
        var bossReady = 0f
    }

    fun setTheme(theme: LevelTheme, isMenu: Boolean) {
        val name = if (isMenu) "menu" else theme.name.lowercase()
        if (name == wanted) return
        wanted = name
        keyRate = Math.pow(2.0, (if (isMenu) 0 else KEYS[theme] ?: 0) / 12.0).toFloat()
        val pool = loader ?: Executors.newSingleThreadExecutor { r ->
            Thread(r, "music-loader").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1 }
        }.also { loader = it }
        runCatching { pool.execute { load(name, isMenu) } }
    }

    /** Lowers the music for [seconds], for example under a fanfare. */
    fun duck(level: Float, seconds: Float) {
        if (duckFrames > 0 && level > duckLevel) return
        duckLevel = level
        duckFrames = (seconds * RATE).toInt()
    }

    fun setVolume(v: Float) {
        volume = v
        runCatching { track?.setVolume(v) }
    }

    fun resume(v: Float) {
        volume = v
        paused = false
        if (!running) start()
        runCatching {
            track?.setVolume(v)
            track?.play()
        }
    }

    fun pause() {
        paused = true
        runCatching { track?.pause() }
    }

    fun stop() {
        running = false
        loader?.shutdownNow()
        loader = null
        runCatching { track?.pause(); track?.flush() }
        worker?.join(300)
        runCatching { track?.release() }
        track = null
    }

    // ------------------------------------------------------------ loading

    private fun load(name: String, isMenu: Boolean) {
        if (name != wanted) return
        try {
            if (frames.isEmpty()) {
                frames = context.assets.open("music/index.txt").bufferedReader().useLines { lines ->
                    lines.map { it.trim().split(' ') }.filter { it.size == 2 }.associate { it[0] to it[1].toInt() }
                }
            }
            val p = Piece()
            // The first layer starts after a second or two of music is decoded, the others join while it runs.
            decode(if (isMenu) "menu" else "${name}_calm", name) {
                p.calm = it
                next = p
            }
            if (!isMenu) decode("${name}_battle", name) { p.battle = it }
            decode(if (isMenu) "meadow_nature" else "${name}_nature", name) { p.nature = it }
            if (!isMenu) decode("${name}_boss", name) { p.boss = it }
        } catch (e: Exception) {
            Log.w("AgesOfSiege", "music $name", e)
        }
    }

    /** Decodes a loop to 16-bit stereo; [publish] gets it before the work starts. Stops when [theme] is no longer wanted. */
    private fun decode(file: String, theme: String, publish: (Loop) -> Unit) {
        if (theme != wanted) return
        val loop = Loop(frames[file] ?: return)
        publish(loop)
        val pcm = loop.pcm
        val ex = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            context.assets.openFd("music/$file.ogg").use { ex.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            val format = ex.getTrackFormat(0)
            ex.selectTrack(0)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var fed = false
            var at = 0
            var idle = 0
            while (at < pcm.size && idle < 400 && theme == wanted) {
                // Keep the decoder's input full, then take what is ready.
                while (!fed) {
                    val i = codec.dequeueInputBuffer(0)
                    if (i < 0) break
                    val n = ex.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (n < 0) {
                        codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        fed = true
                    } else {
                        codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0)
                        ex.advance()
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 5_000)
                if (o >= 0) {
                    idle = 0
                    val out = codec.getOutputBuffer(o)!!.asShortBuffer()
                    val n = min(out.remaining(), pcm.size - at)
                    out.get(pcm, at, n)
                    at += n
                    loop.filled = at / 2
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                } else {
                    idle++
                }
            }
            if (at < pcm.size && theme == wanted) Log.w("AgesOfSiege", "music $file: ${at / 2} of ${loop.frames} frames")
        } finally {
            loop.filled = loop.frames
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            ex.release()
        }
    }

    // ------------------------------------------------------------ mixing

    private fun start() {
        running = true
        val minBuf = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
            .setBufferSizeInBytes(maxOf(minBuf * 2, RATE / 6 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        t.setVolume(volume)
        t.play()
        worker = thread(name = "music", isDaemon = true, priority = Thread.MAX_PRIORITY - 1) { mix(t) }
    }

    private fun mix(t: AudioTrack) {
        val out = ShortArray(CHUNK * 2)
        val sum = FloatArray(CHUNK * 2)
        var current: Piece? = null
        var leaving: Piece? = null
        var duck = 1f
        var door = 0f
        var lowL = 0f
        var lowR = 0f
        val dt = CHUNK.toFloat() / RATE

        while (running) {
            if (paused) {
                Thread.sleep(40)
                continue
            }
            next?.let { p ->
                next = null
                leaving = current
                current = p
            }
            sum.fill(0f)
            leaving?.let {
                it.play(sum, it.heat, it.menace, (it.gain - dt / 0.9f).coerceAtLeast(0f), dt)
                if (it.gain <= 0f) leaving = null
            }
            current?.let { it.play(sum, intensity.coerceIn(0f, 1f), danger.coerceIn(0f, 1f), (it.gain + dt / 1.2f).coerceAtMost(1f), dt) }

            val duckTo = if (duckFrames > 0) duckLevel else 1f
            duckFrames = (duckFrames - CHUNK).coerceAtLeast(0)
            val duck0 = duck
            duck = glide(duck, duckTo, if (duckTo < duck) 0.06f else 0.9f, dt)
            door = glide(door, if (hushed) 1f else 0f, 0.15f, dt)
            val cut = 1f - 0.93f * door // one-pole low-pass: 1 is open
            for (i in 0 until CHUNK) {
                val g = (duck0 + (duck - duck0) * i / CHUNK) * (1f - 0.35f * door)
                lowL += (sum[i * 2] - lowL) * cut
                lowR += (sum[i * 2 + 1] - lowR) * cut
                out[i * 2] = soft(lowL * g)
                out[i * 2 + 1] = soft(lowR * g)
            }
            if (t.write(out, 0, out.size) < 0) break
        }
    }

    /** Rounds off peaks where layers add up. */
    private fun soft(v: Float): Short {
        val a = abs(v)
        val y = if (a <= 0.75f) a else 0.75f + 0.25f * tanh((a - 0.75f) / 0.25f)
        return ((if (v < 0f) -y else y) * 32767f).toInt().toShort()
    }

    private fun glide(v: Float, to: Float, seconds: Float, dt: Float) = v + (to - v) * (1f - exp(-dt / seconds))

    private fun Piece.play(sum: FloatArray, heatTo: Float, menaceTo: Float, toGain: Float, dt: Float) {
        val c = calm ?: return
        if (!c.ready(pos)) return
        val drums = battle?.takeIf { it.ready(pos) }
        val horns = boss?.takeIf { it.ready(pos) }
        // Battles flare up faster than they calm down.
        val heat0 = heat
        heat = glide(heat, heatTo, if (heatTo > heat) 0.7f else 2.2f, dt)
        val menace0 = menace
        menace = glide(menace, menaceTo, if (menaceTo > menace) 0.6f else 2f, dt)
        val g0 = gain
        gain = toGain
        val b0 = battleReady
        val m0 = bossReady
        if (drums != null) battleReady = min(1f, battleReady + dt / 1.5f)
        if (horns != null) bossReady = min(1f, bossReady + dt / 1.5f)
        val h0 = heat0 * b0
        val h1 = heat * battleReady
        add(sum, c, pos, cos(h0 * HALF_PI) * g0, cos(h1 * HALF_PI) * gain)
        drums?.let { add(sum, it, pos, sin(h0 * HALF_PI) * g0, sin(h1 * HALF_PI) * gain) }
        horns?.let { add(sum, it, pos, menace0 * m0 * g0 * 0.9f, menace * bossReady * gain * 0.9f) }
        nature?.takeIf { it.ready(naturePos) }?.let {
            add(sum, it, naturePos, (1f - 0.6f * h0) * g0, (1f - 0.6f * h1) * gain)
            naturePos = (naturePos + CHUNK) % it.frames
        }
        pos = (pos + CHUNK) % c.frames
    }

    /** Adds one chunk of [loop] from frame [from], the gain gliding from [g0] to [g1]. */
    private fun add(sum: FloatArray, loop: Loop, from: Int, g0: Float, g1: Float) {
        if (g0 < 0.0005f && g1 < 0.0005f) return
        val pcm = loop.pcm
        var f = from % loop.frames
        var g = g0 / 32768f
        val step = (g1 - g0) / 32768f / CHUNK
        var i = 0
        while (i < CHUNK * 2) {
            sum[i] += pcm[f * 2] * g
            sum[i + 1] += pcm[f * 2 + 1] * g
            g += step
            i += 2
            if (++f == loop.frames) f = 0
        }
    }

    private companion object {
        const val RATE = 44_100
        const val CHUNK = 1024
        const val HALF_PI = (PI / 2).toFloat()

        /** Semitones from D to the home note of each theme. */
        val KEYS = mapOf(
            LevelTheme.MEADOW to 0, LevelTheme.AUTUMN to -2, LevelTheme.FROST to 2,
            LevelTheme.NIGHT to -3, LevelTheme.MARSH to -2, LevelTheme.EMBER to 2,
        )
    }
}
