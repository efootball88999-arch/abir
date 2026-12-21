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
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

private const val TAG = "ReactionSoundEngine"

/**
 * Reliable, zero-dependency PCM synthesizer for emoji reaction sound effects.
 * Routes through USAGE_MEDIA / CONTENT_TYPE_MUSIC at 44.1 kHz with MODE_STREAM
 * so sounds play clearly on physical Android devices even when system touch sounds
 * are muted. Respects user volume/mute settings and debounces duplicate bursts.
 */
object ReactionSoundEngine {
    private const val SAMPLE_RATE = 44_100
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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
        if (!forcePreview && !settings.isEmojiEnabled(emoji)) return

        val now = System.currentTimeMillis()
        // Guard against duplicate spam bursts within 350ms for the same emoji
        if (!forcePreview && emoji == lastPlayedEmoji && (now - lastPlayedAtMs) < 350L) return
        lastPlayedAtMs = now
        lastPlayedEmoji = emoji

        val volume = settings.soundVolume.coerceIn(0f, 1f)
        scope.launch {
            try {
                val samples = synthesize(emoji, volume)
                val played = playPcmStream(samples, volume)
                if (!played) {
                    playToneFallback(emoji, volume)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Reaction sound playback failed for $emoji", t)
                playToneFallback(emoji, volume)
            }
        }
    }

    private fun synthesize(emoji: String, volume: Float): ShortArray {
        val gain = (0.45f + 0.55f * volume).coerceIn(0f, 1f)
        return when (emoji) {
            SupportedReactions.HAHA -> synthesizeHaha(gain)
            SupportedReactions.SAD -> synthesizeSad(gain)
            SupportedReactions.LOVE -> synthesizeLove(gain)
            SupportedReactions.ANGRY -> synthesizeAngry(gain)
            SupportedReactions.WOW -> synthesizeWow(gain)
            SupportedReactions.LIKE -> synthesizeLike(gain)
            else -> synthesizeSpark(gain)
        }
    }

    /** Haha: cheerful bouncing chuckle cadence (ha-ha-ha-ha rising-falling pulses). */
    private fun synthesizeHaha(gain: Float): ShortArray {
        val totalMs = 760
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val bursts = listOf(
            Triple(0, 125, 620.0),
            Triple(160, 125, 760.0),
            Triple(320, 130, 700.0),
            Triple(490, 175, 580.0)
        )
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for ((start, dur, baseFreq) in bursts) {
                if (tMs >= start && tMs <= start + dur) {
                    val local = (tMs - start) / dur
                    val env = sin(PI * local) * exp(-local * 1.1)
                    val pitch = baseFreq * (1.0 + 0.14 * sin(local * PI * 2.0))
                    v += env * (
                        0.72 * sin(2.0 * PI * pitch * tSec) +
                            0.28 * sin(4.0 * PI * pitch * tSec)
                        )
                }
            }
            out[i] = toSample(v * gain * 0.90)
        }
        return out
    }

    /** Sad: gentle descending minor sigh / teardrop chime. */
    private fun synthesizeSad(gain: Float): ShortArray {
        val totalMs = 880
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 520.0 - 210.0 * t + 12.0 * sin(2.0 * PI * 4.5 * tSec)
            val env = sin(PI * t) * exp(-t * 1.3)
            val wave = 0.78 * sin(2.0 * PI * freq * tSec) +
                0.22 * sin(2.0 * PI * (freq * 0.5) * tSec)
            out[i] = toSample(wave * env * gain * 0.85)
        }
        return out
    }

    /** Love: warm ascending harp arpeggio (C5-E5-G5-C6). */
    private fun synthesizeLove(gain: Float): ShortArray {
        val totalMs = 840
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val notes = listOf(
            Pair(0, 523.25),
            Pair(90, 659.25),
            Pair(180, 783.99),
            Pair(285, 1046.50)
        )
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for ((startMs, freq) in notes) {
                if (tMs >= startMs) {
                    val elapsed = (tMs - startMs) / 1000.0
                    val attack = (elapsed / 0.012).coerceAtMost(1.0)
                    val decay = exp(-elapsed * 4.6)
                    v += attack * decay * (
                        0.72 * sin(2.0 * PI * freq * tSec) +
                            0.28 * sin(4.0 * PI * freq * tSec)
                        )
                }
            }
            out[i] = toSample(v * gain * 0.58)
        }
        return out
    }

    /** Angry: tense low percussive rumble + sharp dissonant buzz. */
    private fun synthesizeAngry(gain: Float): ShortArray {
        val totalMs = 560
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 2.6) * (0.68 + 0.32 * sin(2.0 * PI * 18.0 * tSec))
            val low = sin(2.0 * PI * (150.0 - 45.0 * t) * tSec)
            val grit = sin(2.0 * PI * 220.0 * tSec) * 0.48 + sin(2.0 * PI * 311.0 * tSec) * 0.28
            val wave = (low * 0.72 + grit).coerceIn(-1.0, 1.0)
            out[i] = toSample(wave * env * gain * 0.88)
        }
        return out
    }

    /** Wow: playful rising surprise chirp with shimmer. */
    private fun synthesizeWow(gain: Float): ShortArray {
        val totalMs = 640
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 350.0 + 700.0 * sin(PI * t * 0.75)
            val env = sin(PI * t) * (1.0 - 0.12 * t)
            val wave = 0.74 * sin(2.0 * PI * freq * tSec) +
                0.26 * sin(2.0 * PI * (freq * 1.5) * tSec)
            out[i] = toSample(wave * env * gain * 0.80)
        }
        return out
    }

    /** Like: crisp upward bubble pop. */
    private fun synthesizeLike(gain: Float): ShortArray {
        val totalMs = 280
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 420.0 + 560.0 * t
            val env = (1.0 - exp(-t * 28.0)) * exp(-t * 4.8)
            val wave = 0.82 * sin(2.0 * PI * freq * tSec) +
                0.18 * sin(4.0 * PI * freq * tSec)
            out[i] = toSample(wave * env * gain * 0.92)
        }
        return out
    }

    /** Generic gentle sparkle pop for extra emojis. */
    private fun synthesizeSpark(gain: Float): ShortArray {
        val totalMs = 300
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 587.33 + 420.0 * t
            val env = exp(-t * 4.5) * (t * 20.0).coerceAtMost(1.0)
            out[i] = toSample(sin(2.0 * PI * freq * tSec) * env * gain * 0.82)
        }
        return out
    }

    private fun toSample(value: Double): Short =
        (value.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()

    private fun playPcmStream(samples: ShortArray, volume: Float): Boolean {
        if (samples.isEmpty()) return false
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false
        val byteLen = samples.size * 2
        // Add tiny trailing silence so the last wave tail never clips inside OEM DMA buffers.
        val bufferBytes = max(minBuf * 2, minOf(byteLen, SAMPLE_RATE / 2 * 2))

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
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
                .setTransferMode(AudioTrack.MODE_STREAM)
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

        return try {
            runCatching { track.setVolume(volume.coerceIn(0.15f, 1.0f)) }
            track.play()
            var offset = 0
            val chunkSize = 2048
            while (offset < samples.size) {
                val toWrite = minOf(chunkSize, samples.size - offset)
                val written = track.write(samples, offset, toWrite)
                if (written <= 0) break
                offset += written
            }
            // Write a short tail of silence so HAL flushes completely before release.
            val silence = ShortArray(SAMPLE_RATE / 20)
            runCatching { track.write(silence, 0, silence.size) }
            val playDurationMs = (samples.size * 1000L / SAMPLE_RATE) + 120L
            Thread.sleep(playDurationMs.coerceIn(220L, 1200L))
            true
        } catch (t: Throwable) {
            Log.w(TAG, "AudioTrack stream write failed", t)
            false
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    private fun playToneFallback(emoji: String, volume: Float) {
        val toneType = when (emoji) {
            SupportedReactions.HAHA -> ToneGenerator.TONE_PROP_BEEP2
            SupportedReactions.SAD -> ToneGenerator.TONE_PROP_NACK
            SupportedReactions.LOVE -> ToneGenerator.TONE_PROP_ACK
            SupportedReactions.ANGRY -> ToneGenerator.TONE_SUP_ERROR
            SupportedReactions.WOW -> ToneGenerator.TONE_PROP_PROMPT
            else -> ToneGenerator.TONE_PROP_BEEP
        }
        val pct = (volume * 100f).toInt().coerceIn(30, 100)
        var tg: ToneGenerator? = null
        try {
            tg = ToneGenerator(AudioManager.STREAM_MUSIC, pct)
            tg.startTone(toneType, 180)
            Thread.sleep(240L)
        } catch (t: Throwable) {
            Log.w(TAG, "ToneGenerator fallback failed", t)
        } finally {
            runCatching { tg?.release() }
        }
    }
}
