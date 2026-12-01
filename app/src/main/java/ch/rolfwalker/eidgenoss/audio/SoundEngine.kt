package ch.rolfwalker.eidgenoss.audio

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

enum class SFX { TAP, DICE_ROLL, DICE_LAND, STEP, COIN, PAY, BUY, BUILD, JAIL, CARD, FANFARE, SAD, TURN, BELL, GAVEL }

/** Alle Klänge werden beim Start synthetisch erzeugt – keine Audiodateien nötig. Dazu Haptik. */
object SoundEngine {
    private const val SR = 44100
    private lateinit var prefs: SharedPreferences
    private var vibrator: Vibrator? = null
    private val tracks = mutableMapOf<SFX, AudioTrack>()
    private var music: ShortArray? = null
    @Volatile private var musicTrack: AudioTrack? = null
    @Volatile private var musicThread: Thread? = null
    @Volatile private var ready = false
    @Volatile private var foreground = true
    private var started = false

    val sfxEnabled get() = prefs.getBoolean("sfx", true)
    val musicEnabled get() = prefs.getBoolean("music", true)
    val hapticsEnabled get() = prefs.getBoolean("haptics", true)

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun start(context: Context) {
        if (started) return
        started = true
        prefs = prefs(context)
        vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        Thread {
            val made = SFX.entries.associateWith { pcm(Synth.make(it)) }
            val m = pcm(Synth.music())
            synchronized(this) {
                for ((s, data) in made) tracks[s] = staticTrack(data)
                music = m
                ready = true
            }
            refreshMusic()
        }.apply { priority = Thread.NORM_PRIORITY; start() }
    }

    private fun pcm(f: FloatArray): ShortArray =
        ShortArray(f.size) { (f[it].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }

    private fun attributes(music: Boolean) = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(if (music) AudioAttributes.CONTENT_TYPE_MUSIC else AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun format() = AudioFormat.Builder()
        .setSampleRate(SR).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()

    private fun staticTrack(data: ShortArray): AudioTrack {
        val t = AudioTrack.Builder()
            .setAudioAttributes(attributes(false))
            .setAudioFormat(format())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(data.size * 2)
            .build()
        t.write(data, 0, data.size)
        return t
    }

    fun play(sfx: SFX, volume: Float = 1f) {
        if (!ready || !sfxEnabled) return
        val t = tracks[sfx] ?: return
        try {
            if (t.playState == AudioTrack.PLAYSTATE_PLAYING) t.stop()
            t.reloadStaticData()
            t.setVolume(volume)
            t.play()
        } catch (_: Exception) {
        }
    }

    // Musik (Streaming in einer Schleife)

    fun setForeground(fg: Boolean) {
        foreground = fg
        refreshMusic()
    }

    @Synchronized
    fun refreshMusic() {
        if (!ready) return
        val shouldPlay = musicEnabled && foreground
        if (shouldPlay && musicThread == null) {
            val data = music ?: return
            val track = AudioTrack.Builder()
                .setAudioAttributes(attributes(true))
                .setAudioFormat(format())
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT) * 4, 32768))
                .build()
            track.setVolume(0.5f)
            musicTrack = track
            val th = Thread {
                try {
                    track.play()
                    var pos = 0
                    val chunk = 4096
                    while (musicThread === Thread.currentThread()) {
                        val n = min(chunk, data.size - pos)
                        val w = track.write(data, pos, n)
                        if (w < 0) break
                        pos = (pos + w) % data.size
                    }
                } catch (_: Exception) {
                } finally {
                    runCatching { track.stop() }
                    track.release()
                }
            }
            musicThread = th
            th.start()
        } else if (!shouldPlay && musicThread != null) {
            // Der Schreib-Thread beendet sich nach dem laufenden Block und gibt den Track frei.
            musicThread = null
            musicTrack?.let { runCatching { it.setVolume(0f) } }
            musicTrack = null
        }
    }

    // Haptik

    private fun vibrate(effect: () -> VibrationEffect) {
        if (!started || !hapticsEnabled) return
        val v = vibrator ?: return
        runCatching { v.vibrate(effect()) }
    }

    fun tapHaptic() = vibrate {
        if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        else VibrationEffect.createOneShot(10, 60)
    }

    fun heavyHaptic() = vibrate {
        if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        else VibrationEffect.createOneShot(30, 255)
    }

    fun successHaptic() = vibrate {
        if (Build.VERSION.SDK_INT >= 29) VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
        else VibrationEffect.createWaveform(longArrayOf(0, 20, 60, 20), -1)
    }

    fun warningHaptic() = vibrate {
        VibrationEffect.createWaveform(longArrayOf(0, 40, 80, 40, 80, 60), -1)
    }
}

// MARK: - Synthese

object Synth {
    private const val SR = 44100.0

    private fun zeros(seconds: Double) = FloatArray((seconds * SR).toInt())

    /** Fügt einen Ton mit exponentiellem Abklingen und Obertönen hinzu. */
    private fun tone(
        out: FloatArray, at: Double, freq: Double, dur: Double, amp: Float, decay: Double,
        partials: List<Pair<Double, Float>> = listOf(1.0 to 1f), attack: Double = 0.004,
    ) {
        val s0 = (at * SR).toInt()
        val n = (dur * SR).toInt()
        for (i in 0 until n) {
            val idx = (s0 + i) % out.size
            val t = i / SR
            var v = 0f
            for ((m, a) in partials) v += a * sin(2 * PI * freq * m * t).toFloat()
            val env = exp(-t * decay).toFloat() * min(1.0, t / attack).toFloat()
            out[idx] += v * env * amp
        }
    }

    private fun noiseBurst(out: FloatArray, at: Double, dur: Double, amp: Float, decay: Double, lowpass: Float = 0.5f) {
        val s0 = (at * SR).toInt()
        val n = (dur * SR).toInt()
        var y = 0f
        for (i in 0 until n) {
            if (s0 + i >= out.size) break
            val t = i / SR
            val x = Random.nextFloat() * 2 - 1
            y += lowpass * (x - y)
            out[s0 + i] += y * exp(-t * decay).toFloat() * amp
        }
    }

    private fun rnd(a: Double, b: Double) = a + Random.nextDouble() * (b - a)
    private fun rndF(a: Float, b: Float) = a + Random.nextFloat() * (b - a)

    fun make(sfx: SFX): FloatArray {
        val o: FloatArray
        when (sfx) {
            SFX.TAP -> {
                o = zeros(0.06)
                tone(o, 0.0, 1900.0, 0.05, 0.35f, 70.0)
            }
            SFX.STEP -> {
                o = zeros(0.08)
                tone(o, 0.0, 520.0, 0.07, 0.4f, 55.0, listOf(1.0 to 1f, 2.0 to 0.3f))
            }
            SFX.DICE_ROLL -> {
                o = zeros(0.9)
                var t = 0.0
                var gap = 0.03
                while (t < 0.78) {
                    noiseBurst(o, t, 0.05, rndF(0.35f, 0.7f), 90.0, rndF(0.25f, 0.7f))
                    tone(o, t, rnd(500.0, 1100.0), 0.03, 0.12f, 120.0)
                    t += gap
                    gap *= 1.07
                }
            }
            SFX.DICE_LAND -> {
                o = zeros(0.35)
                noiseBurst(o, 0.0, 0.12, 0.6f, 40.0, 0.2f)
                tone(o, 0.0, 110.0, 0.3, 0.7f, 14.0)
                tone(o, 0.1, 85.0, 0.22, 0.4f, 18.0)
            }
            SFX.COIN -> {
                o = zeros(0.7)
                tone(o, 0.0, 1568.0, 0.6, 0.3f, 7.0, listOf(1.0 to 1f, 2.76 to 0.35f, 5.4 to 0.12f))
                tone(o, 0.07, 2093.0, 0.6, 0.3f, 6.0, listOf(1.0 to 1f, 2.76 to 0.3f, 5.4 to 0.1f))
            }
            SFX.PAY -> {
                o = zeros(0.55)
                tone(o, 0.0, 392.0, 0.3, 0.4f, 8.0, listOf(1.0 to 1f, 2.0 to 0.4f, 3.0 to 0.2f))
                tone(o, 0.14, 294.0, 0.4, 0.4f, 7.0, listOf(1.0 to 1f, 2.0 to 0.4f, 3.0 to 0.2f))
            }
            SFX.BUY -> {
                o = zeros(1.0)
                noiseBurst(o, 0.0, 0.08, 0.4f, 60.0, 0.6f)
                tone(o, 0.05, 1318.0, 0.8, 0.28f, 4.5, listOf(1.0 to 1f, 2.76 to 0.3f, 5.4 to 0.1f))
                tone(o, 0.16, 1760.0, 0.8, 0.28f, 4.5, listOf(1.0 to 1f, 2.76 to 0.3f, 5.4 to 0.1f))
                tone(o, 0.27, 2637.0, 0.7, 0.2f, 5.0, listOf(1.0 to 1f, 2.76 to 0.25f))
            }
            SFX.BUILD -> {
                o = zeros(0.6)
                listOf(0.0, 0.16, 0.30).forEachIndexed { i, tt ->
                    noiseBurst(o, tt, 0.05, 0.7f, 80.0, 0.35f)
                    tone(o, tt, 190.0 - i * 12, 0.12, 0.55f, 30.0)
                }
            }
            SFX.JAIL -> {
                o = zeros(1.5)
                for ((m, a) in listOf(1.0 to 1.0f, 2.5 to 0.6f, 4.1 to 0.4f, 5.4 to 0.25f)) {
                    tone(o, 0.0, 196 * m, 1.4, 0.22f * a, 3.2)
                }
                noiseBurst(o, 0.0, 0.15, 0.5f, 30.0, 0.25f)
                tone(o, 0.0, 70.0, 0.4, 0.7f, 9.0)
            }
            SFX.CARD -> {
                o = zeros(0.4)
                var y = 0f
                for (i in o.indices) {
                    val t = i / SR
                    val coef = (0.1 + 0.8 * min(1.0, t / 0.25)).toFloat()
                    y += coef * ((Random.nextFloat() * 2 - 1) - y)
                    o[i] = y * sin(PI * min(1.0, t / 0.4)).toFloat() * 0.45f
                }
            }
            SFX.FANFARE -> {
                o = zeros(2.2)
                for ((st, f) in listOf(0.0 to 523.25, 0.14 to 659.25, 0.28 to 783.99, 0.42 to 1046.5)) {
                    tone(o, st, f, 0.5, 0.2f, 5.0, listOf(1.0 to 1f, 2.0 to 0.5f, 3.0 to 0.3f, 4.0 to 0.15f))
                }
                for (f in listOf(523.25, 659.25, 783.99, 1046.5)) {
                    tone(o, 0.6, f, 1.5, 0.15f, 2.2, listOf(1.0 to 1f, 2.0 to 0.4f, 3.0 to 0.2f))
                }
            }
            SFX.SAD -> {
                o = zeros(1.6)
                for ((st, f) in listOf(0.0 to 392.0, 0.35 to 370.0, 0.7 to 349.2, 1.05 to 311.1)) {
                    tone(o, st, f, if (st == 1.05) 0.55 else 0.4, 0.3f, 4.0, listOf(1.0 to 1f, 2.0 to 0.5f, 3.0 to 0.3f), attack = 0.03)
                }
            }
            SFX.TURN -> {
                o = zeros(0.5)
                tone(o, 0.0, 659.25, 0.4, 0.2f, 8.0, listOf(1.0 to 1f, 2.01 to 0.3f))
                tone(o, 0.1, 880.0, 0.4, 0.2f, 8.0, listOf(1.0 to 1f, 2.01 to 0.3f))
            }
            SFX.BELL -> {
                o = zeros(1.2)
                for ((m, a) in listOf(1.0 to 1.0f, 2.0 to 0.5f, 3.01 to 0.35f, 4.2 to 0.2f)) {
                    tone(o, 0.0, 523.25 * m, 1.1, 0.2f * a, 3.5)
                }
            }
            SFX.GAVEL -> {
                o = zeros(0.4)
                noiseBurst(o, 0.0, 0.06, 0.8f, 70.0, 0.3f)
                tone(o, 0.0, 140.0, 0.3, 0.8f, 18.0)
            }
        }
        return o
    }

    /** Ruhige, nahtlos schleifende Hintergrundmusik (Akkordfolge C – Am – F – G). */
    fun music(): FloatArray {
        val bpm = 84.0
        val beat = 60.0 / bpm
        val bars = 8
        val total = beat * 4 * bars
        val o = zeros(total)
        val chords = listOf(
            listOf(261.63, 329.63, 392.0),     // C
            listOf(220.0, 261.63, 329.63),     // Am
            listOf(174.61, 220.0, 261.63),     // F
            listOf(196.0, 246.94, 293.66),     // G
        )
        val bass = listOf(65.41, 55.0, 43.65, 49.0)
        val pent = listOf(523.25, 587.33, 659.25, 783.99, 880.0, 1046.5)
        for (bar in 0 until bars) {
            val ci = bar % 4
            val t0 = bar * beat * 4
            tone(o, t0, bass[ci], beat * 3.5, 0.22f, 1.4, listOf(1.0 to 1f, 2.0 to 0.3f), attack = 0.02)
            // Pad
            for (f in chords[ci]) {
                tone(o, t0, f, beat * 4.2, 0.05f, 0.7, listOf(1.0 to 1f, 2.0 to 0.2f), attack = 0.25)
            }
            // Arpeggio
            for (step in 0 until 8) {
                val f = chords[ci][step % 3] * 2
                tone(o, t0 + step * beat * 0.5, f, beat * 1.2, 0.07f, 4.5, listOf(1.0 to 1f, 2.0 to 0.35f, 3.0 to 0.12f))
            }
            // Melodie: sparsame Töne
            for (step in listOf(1, 3, 6)) {
                if (Random.nextDouble() >= 0.7) continue
                val f = pent[Random.nextInt(pent.size)]
                tone(o, t0 + step * beat * 0.5 + 0.02, f, beat * 1.5, 0.045f, 3.2, listOf(1.0 to 1f, 2.0 to 0.2f))
            }
        }
        for (i in o.indices) o[i] *= 0.9f
        return o
    }
}
