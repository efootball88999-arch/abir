package com.example.reactions

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.model.ReactionSettings
import com.example.model.SupportedReactions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Lightweight, zero-dependency PCM synthesizer for emoji reaction sound effects.
 * Plays distinct, expressive audio cues for Like, Love, Haha, Wow, Sad, and Angry
 * off the main thread while strictly respecting volume and mute settings.
 */
object ReactionSoundEngine {
    private const val SAMPLE_RATE = 22_050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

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
            runCatching {
                val samples = synthesize(emoji, volume)
                playPcm(samples)
            }
        }
    }

    private fun synthesize(emoji: String, volume: Float): ShortArray {
        return when (emoji) {
            SupportedReactions.HAHA -> synthesizeHaha(volume)
            SupportedReactions.SAD -> synthesizeSad(volume)
            SupportedReactions.LOVE -> synthesizeLove(volume)
            SupportedReactions.ANGRY -> synthesizeAngry(volume)
            SupportedReactions.WOW -> synthesizeWow(volume)
            SupportedReactions.LIKE -> synthesizeLike(volume)
            else -> synthesizeSpark(volume)
        }
    }

    /** Haha: cheerful bouncing chuckle cadence (ha-ha-ha-ha rising-falling pulses). */
    private fun synthesizeHaha(volume: Float): ShortArray {
        val totalMs = 780
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val bursts = listOf(
            Triple(0, 120, 620.0),
            Triple(160, 120, 740.0),
            Triple(320, 130, 690.0),
            Triple(490, 170, 560.0)
        )
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            var v = 0.0
            for ((start, dur, baseFreq) in bursts) {
                if (tMs >= start && tMs <= start + dur) {
                    val local = (tMs - start) / dur
                    val env = sin(PI * local) * exp(-local * 1.4)
                    val pitch = baseFreq * (1.0 + 0.16 * sin(local * PI * 2.0))
                    val tSec = i.toDouble() / SAMPLE_RATE
                    v += env * (0.75 * sin(2.0 * PI * pitch * tSec) + 0.25 * sin(4.0 * PI * pitch * tSec))
                }
            }
            out[i] = toSample(v * volume * 0.72)
        }
        return out
    }

    /** Sad: gentle descending minor sigh / teardrop chime. */
    private fun synthesizeSad(volume: Float): ShortArray {
        val totalMs = 880
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 520.0 - 210.0 * t + 12.0 * sin(2.0 * PI * 4.5 * tSec)
            val env = sin(PI * t) * exp(-t * 1.6)
            val wave = 0.8 * sin(2.0 * PI * freq * tSec) + 0.2 * sin(2.0 * PI * (freq * 0.5) * tSec)
            out[i] = toSample(wave * env * volume * 0.65)
        }
        return out
    }

    /** Love: warm ascending harp arpeggio (C5-E5-G5-C6). */
    private fun synthesizeLove(volume: Float): ShortArray {
        val totalMs = 820
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val notes = listOf(
            Pair(0, 523.25),
            Pair(95, 659.25),
            Pair(190, 783.99),
            Pair(300, 1046.5)
        )
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for ((startMs, freq) in notes) {
                if (tMs >= startMs) {
                    val elapsed = (tMs - startMs) / 1000.0
                    val attack = (elapsed / 0.015).coerceAtMost(1.0)
                    val decay = exp(-elapsed * 5.2)
                    v += attack * decay * (0.75 * sin(2.0 * PI * freq * tSec) + 0.25 * sin(4.0 * PI * freq * tSec))
                }
            }
            out[i] = toSample(v * volume * 0.42)
        }
        return out
    }

    /** Angry: tense low percussive rumble + sharp dissonant buzz. */
    private fun synthesizeAngry(volume: Float): ShortArray {
        val totalMs = 540
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 3.1) * (0.65 + 0.35 * sin(2.0 * PI * 18.0 * tSec))
            val low = sin(2.0 * PI * (128.0 - 38.0 * t) * tSec)
            val grit = sin(2.0 * PI * 195.0 * tSec) * 0.45 + sin(2.0 * PI * 276.0 * tSec) * 0.25
            val wave = (low * 0.7 + grit).coerceIn(-1.0, 1.0)
            out[i] = toSample(wave * env * volume * 0.65)
        }
        return out
    }

    /** Wow: playful rising surprise chirp with shimmer. */
    private fun synthesizeWow(volume: Float): ShortArray {
        val totalMs = 620
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 340.0 + 680.0 * sin(PI * t * 0.75)
            val env = sin(PI * t) * (1.0 - 0.15 * t)
            val wave = 0.75 * sin(2.0 * PI * freq * tSec) + 0.25 * sin(2.0 * PI * (freq * 1.5) * tSec)
            out[i] = toSample(wave * env * volume * 0.58)
        }
        return out
    }

    /** Like: crisp upward bubble pop. */
    private fun synthesizeLike(volume: Float): ShortArray {
        val totalMs = 240
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 420.0 + 520.0 * t
            val env = (1.0 - exp(-t * 28.0)) * exp(-t * 6.0)
            out[i] = toSample(sin(2.0 * PI * freq * tSec) * env * volume * 0.72)
        }
        return out
    }

    /** Generic gentle sparkle pop for extra emojis. */
    private fun synthesizeSpark(volume: Float): ShortArray {
        val totalMs = 260
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val freq = 587.33 + 390.0 * t
            val env = exp(-t * 5.2) * (t * 20.0).coerceAtMost(1.0)
            out[i] = toSample(sin(2.0 * PI * freq * tSec) * env * volume * 0.6)
        }
        return out
    }

    private fun toSample(value: Double): Short =
        (value.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()

    private fun playPcm(samples: ShortArray) {
        if (samples.isEmpty()) return
        val byteLen = samples.size * 2
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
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
            .setBufferSizeInBytes(byteLen)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        try {
            track.write(samples, 0, samples.size)
            track.play()
            val sleepMs = (samples.size * 1000L / SAMPLE_RATE) + 120L
            Thread.sleep(sleepMs)
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }
}
