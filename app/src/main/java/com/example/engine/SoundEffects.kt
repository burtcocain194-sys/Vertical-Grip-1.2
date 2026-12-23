package com.example.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * High-definition synthesized mechanical carabiner audio feedback (zero external audio assets, 100% offline).
 * Uses a persistent single-thread audio executor and 44.1 kHz forged-aluminum transient + resonance synthesis
 * for a crisp, realistic metallic "TAK-KLACK" when the spring-loaded wire gate snaps shut, plus a subtle
 * dull aluminum knock when the rope bumps the solid carabiner frame.
 */
object SoundEffects {
    private const val SAMPLE_RATE = 44100
    private val audioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "VerticalGripAudio").apply { isDaemon = true }
    }

    @Volatile
    private var clickSamples: ShortArray? = null
    @Volatile
    private var metalTapSamples: ShortArray? = null

    private fun nextPseudoNoise(seed: Int): Pair<Int, Float> {
        var s = seed xor (seed shl 13)
        s = s xor (s ushr 17)
        s = s xor (s shl 5)
        val norm = ((s and 0xFFFF) / 32767.5f) - 1.0f
        return s to norm
    }

    private fun getOrBuildCarabinerClick(): ShortArray {
        clickSamples?.let { return it }
        val durationMs = 62
        val count = (SAMPLE_RATE * durationMs) / 1000
        val pcm = ShortArray(count)
        var rng = 0x51A7BEEF.toInt()
        for (i in 0 until count) {
            val t = i.toFloat() / SAMPLE_RATE
            val noisePair = nextPseudoNoise(rng)
            rng = noisePair.first
            val white = noisePair.second

            // Layer 1 (0..7 ms): Micro-tick as rope clears the bent wire gate tip
            val envTick = exp(-t * 620f)
            val tick = (
                white * 0.42f +
                    sin(2.0 * PI * 4850.0 * t).toFloat() * 0.36f +
                    sin(2.0 * PI * 7600.0 * t).toFloat() * 0.22f
                ) * envTick * 0.48f

            // Layer 2 (11..62 ms): Stiff spring-driven wire gate slamming against forged aluminum nose
            val tHit = t - 0.011f
            val slam = if (tHit > 0f) {
                val transient = white * exp(-tHit * 740f) * 0.85f
                val thud = sin(2.0 * PI * 1160.0 * tHit).toFloat() * exp(-tHit * 220f) * 0.42f
                // Forged 7075 aluminum frame + wire gate inharmonic modes with fast crisp decay
                val chirp = 1.0 - 0.025 * (1.0 - exp(-tHit * 280.0))
                val ring = (
                    sin(2.0 * PI * 2380.0 * chirp * tHit).toFloat() * exp(-tHit * 135f) * 0.38f +
                        sin(2.0 * PI * 3920.0 * chirp * tHit).toFloat() * exp(-tHit * 155f) * 0.34f +
                        sin(2.0 * PI * 5740.0 * chirp * tHit).toFloat() * exp(-tHit * 195f) * 0.26f +
                        sin(2.0 * PI * 8520.0 * chirp * tHit).toFloat() * exp(-tHit * 260f) * 0.16f
                    )
                transient + thud + ring
            } else 0f

            val mixed = (tick + slam * 0.92f).coerceIn(-1.0f, 1.0f)
            pcm[i] = (mixed * 29000f).toInt().toShort()
        }
        clickSamples = pcm
        return pcm
    }

    private fun getOrBuildMetalTap(): ShortArray {
        metalTapSamples?.let { return it }
        val durationMs = 34
        val count = (SAMPLE_RATE * durationMs) / 1000
        val pcm = ShortArray(count)
        var rng = 0x13572468
        for (i in 0 until count) {
            val t = i.toFloat() / SAMPLE_RATE
            val noisePair = nextPseudoNoise(rng)
            rng = noisePair.first
            val white = noisePair.second

            val knock = (
                white * exp(-t * 580f) * 0.35f +
                    sin(2.0 * PI * 1420.0 * t).toFloat() * exp(-t * 210f) * 0.45f +
                    sin(2.0 * PI * 2980.0 * t).toFloat() * exp(-t * 240f) * 0.28f
                ) * 0.55f
            pcm[i] = (knock.coerceIn(-1.0f, 1.0f) * 22000f).toInt().toShort()
        }
        metalTapSamples = pcm
        return pcm
    }

    private fun playStaticPcm(pcm: ShortArray, holdMs: Long) {
        audioExecutor.execute {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep(holdMs)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Audio device unavailable (e.g. headless test runner) — fail silently.
            }
        }
    }

    /** Plays the crisp metallic spring-gate carabiner snap sound off the UI/GL thread. */
    fun playCarabinerClick() {
        playStaticPcm(getOrBuildCarabinerClick(), 72L)
    }

    /** Plays a short muted metallic knock when the rope bumps the solid carabiner spine or basket. */
    fun playMetalTap() {
        playStaticPcm(getOrBuildMetalTap(), 42L)
    }
}
