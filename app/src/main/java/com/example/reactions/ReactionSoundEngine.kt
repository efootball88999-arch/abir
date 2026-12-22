package com.example.reactions

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.util.Log
import com.example.model.ReactionSettings
import com.example.model.SupportedReactions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

private const val TAG = "ReactionSoundEngine"

/**
 * Reliable, serialized PCM synthesizer for emoji reaction sound effects.
 * Uses AudioTrack MODE_STATIC (preloaded before play()) so every emoji plays
 * cleanly with zero underruns on physical devices and emulators, and provides
 * distinct, speaker-friendly sounds for every PRIMARY and EXTRA emoji.
 */
object ReactionSoundEngine {
    private const val SAMPLE_RATE = 44_100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playbackMutex = Mutex()

    @Volatile
    private var activeTrack: AudioTrack? = null

    @Volatile
    private var lastPlayedAtMs: Long = 0L

    @Volatile
    private var lastPlayedEmoji: String = ""

    fun playReactionSound(
        emoji: String,
        settings: ReactionSettings,
        forcePreview: Boolean = false
    ) {
        if (!settings.soundEnabled || settings.soundVolume <= 0.01f) return
        if (!forcePreview && !settings.isEmojiSoundEnabled(emoji)) return

        val normalized = SupportedReactions.normalize(emoji)
        val now = System.currentTimeMillis()
        // Prevent duplicate burst spam of the exact same emoji within 220ms
        if (!forcePreview && normalized == lastPlayedEmoji && (now - lastPlayedAtMs) < 220L) return
        lastPlayedAtMs = now
        lastPlayedEmoji = normalized

        val volume = settings.soundVolume.coerceIn(0.15f, 1.0f)
        scope.launch {
            playbackMutex.withLock {
                try {
                    stopActiveTrackQuietly()
                    val samples = synthesize(normalized)
                    val played = playPcmStatic(samples, volume)
                    if (!played) {
                        playToneFallback(normalized, volume)
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Reaction sound playback failed for $normalized", t)
                    playToneFallback(normalized, volume)
                }
            }
        }
    }

    private fun stopActiveTrackQuietly() {
        val prev = activeTrack ?: return
        activeTrack = null
        runCatching { prev.pause() }
        runCatching { prev.flush() }
        runCatching { prev.stop() }
        runCatching { prev.release() }
    }

    private fun synthesize(normalizedEmoji: String): ShortArray {
        return when (normalizedEmoji) {
            SupportedReactions.normalize(SupportedReactions.HAHA) -> synthesizeHaha()
            SupportedReactions.normalize(SupportedReactions.SAD) -> synthesizeSad()
            SupportedReactions.normalize(SupportedReactions.LOVE) -> synthesizeLove()
            SupportedReactions.normalize(SupportedReactions.ANGRY) -> synthesizeAngry()
            SupportedReactions.normalize(SupportedReactions.WOW) -> synthesizeWow()
            SupportedReactions.normalize(SupportedReactions.LIKE) -> synthesizeLike()
            // Distinct sounds for every EXTRA reaction emoji
            SupportedReactions.normalize("🙏") -> synthesizeBellChord(listOf(523.25, 659.25, 783.99), 520)
            SupportedReactions.normalize("🔥") -> synthesizeFireWhoosh()
            SupportedReactions.normalize("🎉") -> synthesizePartyFanfare()
            SupportedReactions.normalize("👏") -> synthesizeClap()
            SupportedReactions.normalize("🥰") -> synthesizeLove(pitchScale = 1.12)
            SupportedReactions.normalize("🤝") -> synthesizeDoubleChime(440.0, 659.25)
            SupportedReactions.normalize("💯") -> synthesizePartyFanfare(pitchScale = 1.18)
            SupportedReactions.normalize("✨") -> synthesizeSparkle()
            SupportedReactions.normalize("😎") -> synthesizeDoubleChime(392.0, 587.33)
            SupportedReactions.normalize("🤔") -> synthesizeThinking()
            else -> synthesizeSparkle()
        }
    }

    /** Haha: cheerful bouncing chuckle cadence (ha-ha-ha-ha). */
    private fun synthesizeHaha(): ShortArray {
        val totalMs = 740
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val bursts = listOf(
            Triple(0, 120, 620.0),
            Triple(155, 120, 780.0),
            Triple(310, 125, 710.0),
            Triple(475, 170, 590.0)
        )
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for ((start, dur, baseFreq) in bursts) {
                if (tMs >= start && tMs <= start + dur) {
                    val local = (tMs - start) / dur
                    val env = sin(PI * local) * exp(-local * 0.9)
                    val pitch = baseFreq * (1.0 + 0.16 * sin(local * PI * 2.0))
                    v += env * (
                        0.70 * sin(2.0 * PI * pitch * tSec) +
                            0.30 * sin(4.0 * PI * pitch * tSec)
                        )
                }
            }
            out[i] = toSample(v * 0.95)
        }
        return out
    }

    /** Sad: gentle descending teardrop sigh in clear mobile-speaker range. */
    private fun synthesizeSad(): ShortArray {
        val totalMs = 820
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 640.0 - 290.0 * t + 14.0 * sin(2.0 * PI * 5.0 * tSec)
            val env = sin(PI * t) * exp(-t * 1.1)
            val wave = 0.72 * sin(2.0 * PI * freq * tSec) +
                0.28 * sin(4.0 * PI * freq * tSec)
            out[i] = toSample(wave * env * 0.92)
        }
        return out
    }

    /** Love: warm bright ascending harp arpeggio (C5-E5-G5-C6). */
    private fun synthesizeLove(pitchScale: Double = 1.0): ShortArray {
        val totalMs = 780
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val notes = listOf(
            Pair(0, 523.25 * pitchScale),
            Pair(85, 659.25 * pitchScale),
            Pair(170, 783.99 * pitchScale),
            Pair(265, 1046.50 * pitchScale)
        )
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for ((startMs, freq) in notes) {
                if (tMs >= startMs) {
                    val elapsed = (tMs - startMs) / 1000.0
                    val attack = (elapsed / 0.010).coerceAtMost(1.0)
                    val decay = exp(-elapsed * 4.2)
                    v += attack * decay * (
                        0.72 * sin(2.0 * PI * freq * tSec) +
                            0.28 * sin(4.0 * PI * freq * tSec)
                        )
                }
            }
            out[i] = toSample(v * 0.65)
        }
        return out
    }

    /** Angry: crisp double low-mid warning buzz (clearly audible on phone speakers). */
    private fun synthesizeAngry(): ShortArray {
        val totalMs = 540
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val pulses = listOf(0.0 to 210.0, 250.0 to 500.0)
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for ((start, end) in pulses) {
                if (tMs in start..end) {
                    val local = (tMs - start) / (end - start)
                    val env = sin(PI * local) * (0.75 + 0.25 * sin(2.0 * PI * 24.0 * tSec))
                    val f1 = 290.0 - 55.0 * local
                    val grit = 0.50 * sin(2.0 * PI * f1 * tSec) +
                        0.32 * sin(2.0 * PI * (f1 * 1.414) * tSec) +
                        0.26 * sin(2.0 * PI * (f1 * 2.0) * tSec)
                    v += grit * env
                }
            }
            out[i] = toSample(v * 0.95)
        }
        return out
    }

    /** Wow: playful rising surprise chirp with harmonic shimmer. */
    private fun synthesizeWow(): ShortArray {
        val totalMs = 600
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 380.0 + 720.0 * sin(PI * t * 0.72)
            val env = sin(PI * t)
            val wave = 0.72 * sin(2.0 * PI * freq * tSec) +
                0.28 * sin(2.0 * PI * (freq * 1.5) * tSec)
            out[i] = toSample(wave * env * 0.90)
        }
        return out
    }

    /** Like: crisp upward bubble pop. */
    private fun synthesizeLike(): ShortArray {
        val totalMs = 300
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 460.0 + 620.0 * t
            val env = (1.0 - exp(-t * 32.0)) * exp(-t * 3.8)
            val wave = 0.78 * sin(2.0 * PI * freq * tSec) +
                0.22 * sin(4.0 * PI * freq * tSec)
            out[i] = toSample(wave * env * 0.96)
        }
        return out
    }

    private fun synthesizeFireWhoosh(): ShortArray {
        val totalMs = 420
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val env = sin(PI * t) * exp(-t * 1.4)
            val freq = 340.0 + 540.0 * t * t
            val crackle = 0.65 * sin(2.0 * PI * freq * tSec) + 0.35 * sin(2.0 * PI * (freq * 1.73) * tSec)
            out[i] = toSample(crackle * env * 0.92)
        }
        return out
    }

    private fun synthesizeClap(): ShortArray {
        val totalMs = 460
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val hits = listOf(0, 140, 280)
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for (h in hits) {
                if (tMs >= h && tMs < h + 90) {
                    val local = (tMs - h) / 90.0
                    val env = exp(-local * 6.5)
                    v += env * (0.6 * sin(2.0 * PI * 980.0 * tSec) + 0.4 * sin(2.0 * PI * 1650.0 * tSec))
                }
            }
            out[i] = toSample(v * 0.92)
        }
        return out
    }

    private fun synthesizePartyFanfare(pitchScale: Double = 1.0): ShortArray {
        val notes = listOf(
            0 to 523.25 * pitchScale,
            95 to 659.25 * pitchScale,
            190 to 783.99 * pitchScale,
            285 to 1046.50 * pitchScale
        )
        return synthesizeNoteSequence(notes, 620)
    }

    private fun synthesizeDoubleChime(f1: Double, f2: Double): ShortArray {
        return synthesizeNoteSequence(listOf(0 to f1, 130 to f2), 420)
    }

    private fun synthesizeThinking(): ShortArray {
        return synthesizeNoteSequence(listOf(0 to 520.0, 150 to 460.0), 420)
    }

    private fun synthesizeBellChord(freqs: List<Double>, totalMs: Int): ShortArray {
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val tSec = i.toDouble() / SAMPLE_RATE
            val env = (tSec / 0.015).coerceAtMost(1.0) * exp(-tSec * 4.5)
            val sum = freqs.sumOf { sin(2.0 * PI * it * tSec) } / freqs.size.coerceAtLeast(1)
            out[i] = toSample(sum * env * 0.90)
        }
        return out
    }

    private fun synthesizeNoteSequence(notes: List<Pair<Int, Double>>, totalMs: Int): ShortArray {
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for ((startMs, freq) in notes) {
                if (tMs >= startMs) {
                    val elapsed = (tMs - startMs) / 1000.0
                    val attack = (elapsed / 0.010).coerceAtMost(1.0)
                    val decay = exp(-elapsed * 5.0)
                    v += attack * decay * (0.76 * sin(2.0 * PI * freq * tSec) + 0.24 * sin(4.0 * PI * freq * tSec))
                }
            }
            out[i] = toSample(v * 0.65)
        }
        return out
    }

    private fun synthesizeSparkle(): ShortArray {
        val totalMs = 360
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 620.0 + 480.0 * t
            val env = exp(-t * 3.8) * (t * 25.0).coerceAtMost(1.0)
            out[i] = toSample(
                (0.75 * sin(2.0 * PI * freq * tSec) + 0.25 * sin(4.0 * PI * freq * tSec)) * env * 0.90
            )
        }
        return out
    }

    private fun toSample(value: Double): Short =
        (value.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()

    private fun playPcmStatic(samples: ShortArray, volume: Float): Boolean {
        if (samples.isEmpty()) return false
        val bufferBytes = samples.size * 2

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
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
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        } catch (t: Throwable) {
            Log.w(TAG, "AudioTrack.Builder failed", t)
            return false
        }

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            Log.w(TAG, "AudioTrack did not initialize (state=${track.state})")
            return false
        }

        activeTrack = track
        return try {
            val written = track.write(samples, 0, samples.size)
            if (written <= 0) {
                Log.w(TAG, "AudioTrack static write returned $written")
                return false
            }
            runCatching { track.setVolume(volume.coerceIn(0.2f, 1.0f)) }
            track.play()
            val playDurationMs = (samples.size * 1000L / SAMPLE_RATE) + 80L
            Thread.sleep(playDurationMs.coerceIn(220L, 1000L))
            true
        } catch (t: Throwable) {
            Log.w(TAG, "AudioTrack static play failed", t)
            false
        } finally {
            if (activeTrack === track) activeTrack = null
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private fun playToneFallback(normalizedEmoji: String, volume: Float) {
        val toneType = when (normalizedEmoji) {
            SupportedReactions.normalize(SupportedReactions.HAHA) -> ToneGenerator.TONE_PROP_BEEP2
            SupportedReactions.normalize(SupportedReactions.SAD) -> ToneGenerator.TONE_PROP_NACK
            SupportedReactions.normalize(SupportedReactions.LOVE) -> ToneGenerator.TONE_PROP_ACK
            SupportedReactions.normalize(SupportedReactions.ANGRY) -> ToneGenerator.TONE_SUP_ERROR
            SupportedReactions.normalize(SupportedReactions.WOW) -> ToneGenerator.TONE_PROP_PROMPT
            else -> ToneGenerator.TONE_PROP_BEEP
        }
        val pct = (volume * 100f).toInt().coerceIn(50, 100)
        var tg: ToneGenerator? = null
        try {
            tg = ToneGenerator(AudioManager.STREAM_MUSIC, pct)
            tg.startTone(toneType, 200)
            Thread.sleep(260L)
        } catch (t: Throwable) {
            Log.w(TAG, "ToneGenerator fallback failed", t)
        } finally {
            runCatching { tg?.release() }
        }
    }
}
