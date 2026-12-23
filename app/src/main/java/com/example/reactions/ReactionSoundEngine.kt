package com.example.reactions

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.media.ToneGenerator
import android.util.Log
import com.example.model.ReactionSettings
import com.example.model.SupportedReactions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

private const val TAG = "ReactionSoundEngine"

/**
 * Low-latency, rock-solid SoundPool reaction sound engine backed by cached 16-bit PCM WAV files.
 * Generates expressive, distinct sound effects for every supported emoji once in cacheDir
 * so taps play instantaneously with zero AudioFlinger leaks, zero Thread.sleep blocking,
 * and zero dropped sounds on physical devices or emulators.
 */
object ReactionSoundEngine {
    private const val SAMPLE_RATE = 22_050
    private const val CACHE_DIR_NAME = "reaction_sfx_v2"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initStarted = AtomicBoolean(false)
    private val isReady = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var soundPool: SoundPool? = null

    private val soundIds = ConcurrentHashMap<String, Int>()
    private val loadedIds = ConcurrentHashMap.newKeySet<Int>()

    @Volatile
    private var lastStreamId: Int = 0

    @Volatile
    private var pendingKey: String? = null

    @Volatile
    private var pendingVolume: Float = 0.8f

    @Volatile
    private var lastPlayedAtMs: Long = 0L

    @Volatile
    private var lastPlayedKey: String = ""

    private data class EmojiSoundSpec(val key: String, val fileName: String, val emoji: String)

    private val specs: List<EmojiSoundSpec> = listOf(
        EmojiSoundSpec(keyFor(SupportedReactions.HAHA), "sfx_haha.wav", SupportedReactions.HAHA),
        EmojiSoundSpec(keyFor(SupportedReactions.SAD), "sfx_sad.wav", SupportedReactions.SAD),
        EmojiSoundSpec(keyFor(SupportedReactions.LOVE), "sfx_love.wav", SupportedReactions.LOVE),
        EmojiSoundSpec(keyFor(SupportedReactions.ANGRY), "sfx_angry.wav", SupportedReactions.ANGRY),
        EmojiSoundSpec(keyFor(SupportedReactions.WOW), "sfx_wow.wav", SupportedReactions.WOW),
        EmojiSoundSpec(keyFor(SupportedReactions.LIKE), "sfx_like.wav", SupportedReactions.LIKE),
        EmojiSoundSpec(keyFor("🙏"), "sfx_pray.wav", "🙏"),
        EmojiSoundSpec(keyFor("🔥"), "sfx_fire.wav", "🔥"),
        EmojiSoundSpec(keyFor("🎉"), "sfx_party.wav", "🎉"),
        EmojiSoundSpec(keyFor("👏"), "sfx_clap.wav", "👏"),
        EmojiSoundSpec(keyFor("🥰"), "sfx_adore.wav", "🥰"),
        EmojiSoundSpec(keyFor("🤝"), "sfx_handshake.wav", "🤝"),
        EmojiSoundSpec(keyFor("💯"), "sfx_hundred.wav", "💯"),
        EmojiSoundSpec(keyFor("✨"), "sfx_sparkle.wav", "✨"),
        EmojiSoundSpec(keyFor("😎"), "sfx_cool.wav", "😎"),
        EmojiSoundSpec(keyFor("🤔"), "sfx_think.wav", "🤔")
    )

    private fun keyFor(emoji: String): String = SupportedReactions.normalize(emoji)

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (!initStarted.compareAndSet(false, true)) return

        scope.launch {
            runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(attrs)
                    .build()

                pool.setOnLoadCompleteListener { sp, sampleId, status ->
                    if (status == 0) {
                        loadedIds.add(sampleId)
                        val waitKey = pendingKey
                        if (waitKey != null && soundIds[waitKey] == sampleId) {
                            val vol = pendingVolume
                            pendingKey = null
                            playStream(sp, sampleId, vol)
                        }
                    } else {
                        Log.w(TAG, "SoundPool failed to load sampleId=$sampleId status=$status")
                    }
                }

                soundPool = pool
                val dir = File(ctx.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
                specs.forEach { spec ->
                    val wavFile = File(dir, spec.fileName)
                    if (!wavFile.exists() || wavFile.length() < 100L) {
                        val pcm = synthesize(spec.key)
                        writeWavFile(wavFile, pcm, SAMPLE_RATE)
                    }
                    val id = pool.load(wavFile.absolutePath, 1)
                    if (id != 0) {
                        soundIds[spec.key] = id
                    }
                }
                isReady.set(true)
            }.onFailure { err ->
                Log.w(TAG, "SoundPool init failed", err)
                initStarted.set(false)
            }
        }
    }

    fun playReactionSound(
        emoji: String,
        settings: ReactionSettings,
        forcePreview: Boolean = false,
        context: Context? = null
    ) {
        if (!settings.soundEnabled || settings.soundVolume <= 0.01f) return
        if (!forcePreview && !settings.isEmojiSoundEnabled(emoji)) return

        val ctx = context?.applicationContext ?: appContext
        if (ctx != null && !initStarted.get()) {
            init(ctx)
        }

        val normalized = keyFor(emoji)
        val lookupKey = if (soundIds.containsKey(normalized) || specs.any { it.key == normalized }) {
            normalized
        } else {
            keyFor("✨")
        }

        val now = System.currentTimeMillis()
        if (!forcePreview && lookupKey == lastPlayedKey && (now - lastPlayedAtMs) < 180L) return
        lastPlayedAtMs = now
        lastPlayedKey = lookupKey

        val volume = settings.soundVolume.coerceIn(0.10f, 1.0f)

        val pool = soundPool
        val sampleId = soundIds[lookupKey]
        if (pool != null && sampleId != null && loadedIds.contains(sampleId)) {
            playStream(pool, sampleId, volume)
            return
        }

        if (pool != null && (sampleId != null || !isReady.get())) {
            // Queue the sound so it plays immediately as soon as SoundPool finishes loading.
            pendingKey = lookupKey
            pendingVolume = volume
            return
        }

        // Last-resort non-blocking fallback if SoundPool was unavailable (e.g., before init).
        scope.launch {
            playToneFallback(lookupKey, volume)
        }
    }

    private fun playStream(pool: SoundPool, sampleId: Int, volume: Float) {
        try {
            val prev = lastStreamId
            if (prev != 0) {
                runCatching { pool.stop(prev) }
            }
            val safeVol = volume.coerceIn(0.10f, 1.0f)
            val streamId = pool.play(sampleId, safeVol, safeVol, 1, 0, 1.0f)
            if (streamId != 0) {
                lastStreamId = streamId
            }
        } catch (t: Throwable) {
            Log.w(TAG, "SoundPool play failed", t)
        }
    }

    private fun synthesize(normalizedEmoji: String): ShortArray {
        return when (normalizedEmoji) {
            keyFor(SupportedReactions.HAHA) -> synthesizeHaha()
            keyFor(SupportedReactions.SAD) -> synthesizeSad()
            keyFor(SupportedReactions.LOVE) -> synthesizeLove()
            keyFor(SupportedReactions.ANGRY) -> synthesizeAngry()
            keyFor(SupportedReactions.WOW) -> synthesizeWow()
            keyFor(SupportedReactions.LIKE) -> synthesizeLike()
            keyFor("🙏") -> synthesizeBellChord(listOf(523.25, 659.25, 783.99), 520)
            keyFor("🔥") -> synthesizeFireWhoosh()
            keyFor("🎉") -> synthesizePartyFanfare()
            keyFor("👏") -> synthesizeClap()
            keyFor("🥰") -> synthesizeLove(pitchScale = 1.12)
            keyFor("🤝") -> synthesizeDoubleChime(440.0, 659.25)
            keyFor("💯") -> synthesizePartyFanfare(pitchScale = 1.16)
            keyFor("✨") -> synthesizeSparkle()
            keyFor("😎") -> synthesizeDoubleChime(392.0, 587.33)
            keyFor("🤔") -> synthesizeThinking()
            else -> synthesizeSparkle()
        }
    }

    /** 😂 Haha: cheerful playful bouncing laugh ("ha-ha-ha-ha!") with airy chuckle texture. */
    private fun synthesizeHaha(): ShortArray {
        val totalMs = 760
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val rng = Random(42)
        val bursts = listOf(
            Triple(0, 118, 560.0),
            Triple(148, 122, 720.0),
            Triple(300, 126, 650.0),
            Triple(458, 175, 520.0)
        )
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for ((start, dur, baseFreq) in bursts) {
                if (tMs >= start && tMs <= start + dur) {
                    val local = (tMs - start) / dur
                    val env = sin(PI * local).coerceAtLeast(0.0) * exp(-local * 0.75)
                    val pitch = baseFreq * (1.0 + 0.22 * sin(local * PI * 1.5))
                    val tonal = 0.56 * sin(2.0 * PI * pitch * tSec) +
                        0.28 * sin(4.0 * PI * pitch * tSec) +
                        0.16 * sin(6.0 * PI * pitch * tSec)
                    val breath = (rng.nextDouble() * 2.0 - 1.0) * 0.09 * (1.0 - local)
                    v += env * (tonal + breath)
                }
            }
            out[i] = toSample(v * 0.95)
        }
        return out
    }

    /** 😢 Sad: expressive descending tearful sigh + soft teardrop plip. */
    private fun synthesizeSad(): ShortArray {
        val totalMs = 860
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            // Soft sobbing descending pitch contour with natural vibrato
            val freq = when {
                t < 0.45 -> 620.0 - 180.0 * (t / 0.45) + 16.0 * sin(2.0 * PI * 6.0 * tSec)
                else -> 440.0 - 165.0 * ((t - 0.45) / 0.55) + 12.0 * sin(2.0 * PI * 5.2 * tSec)
            }
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = sin(PI * t) * (if (t in 0.40..0.48) 0.55 else 1.0) * exp(-t * 0.85)
            val sob = 0.74 * sin(phase) + 0.22 * sin(2.0 * phase)
            // Tiny gentle teardrop plip near end
            val plip = if (tSec in 0.66..0.78) {
                val p = (tSec - 0.66) / 0.12
                sin(2.0 * PI * (980.0 - 420.0 * p) * (tSec - 0.66)) * sin(PI * p) * 0.28
            } else {
                0.0
            }
            out[i] = toSample(sob * env * 0.88 + plip)
        }
        return out
    }

    /** ❤️ Love: gentle warm heartbeat thump + ascending harp arpeggio (C5-E5-G5-C6). */
    private fun synthesizeLove(pitchScale: Double = 1.0): ShortArray {
        val totalMs = 780
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val notes = listOf(
            Pair(0, 523.25 * pitchScale),
            Pair(90, 659.25 * pitchScale),
            Pair(180, 783.99 * pitchScale),
            Pair(280, 1046.50 * pitchScale)
        )
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for ((startMs, freq) in notes) {
                if (tMs >= startMs) {
                    val elapsed = (tMs - startMs) / 1000.0
                    val attack = (elapsed / 0.012).coerceAtMost(1.0)
                    val decay = exp(-elapsed * 4.2)
                    v += attack * decay * (
                        0.72 * sin(2.0 * PI * freq * tSec) +
                            0.28 * sin(4.0 * PI * freq * tSec)
                        )
                }
            }
            // Subtle warm double-thump
            val thump = if (tMs < 110) {
                val e = exp(-tMs / 35.0)
                0.24 * e * sin(2.0 * PI * 115.0 * tSec)
            } else 0.0
            out[i] = toSample(v * 0.60 + thump)
        }
        return out
    }

    /** 😡 Angry: gritty low-mid double growl ("grrr-grrr!") with warm soft clipping. */
    private fun synthesizeAngry(): ShortArray {
        val totalMs = 560
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val pulses = listOf(0.0 to 230.0, 270.0 to 520.0)
        var phase = 0.0
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for ((start, end) in pulses) {
                if (tMs in start..end) {
                    val local = (tMs - start) / (end - start)
                    val env = sin(PI * local) * (0.72 + 0.28 * sin(2.0 * PI * 28.0 * tSec))
                    val f1 = 240.0 - 65.0 * local
                    phase += 2.0 * PI * f1 / SAMPLE_RATE
                    val raw = 0.60 * sin(phase) +
                        0.45 * sin(2.0 * phase) +
                        0.32 * sin(3.0 * phase) +
                        0.22 * sin(1.414 * phase)
                    v += tanh(raw * 1.65) * env
                }
            }
            out[i] = toSample(v * 0.92)
        }
        return out
    }

    /** 😮 Wow: bright rising surprise chirp ("oh-WHOA!") with shimmer tail. */
    private fun synthesizeWow(): ShortArray {
        val totalMs = 620
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = 320.0 + 760.0 * sin(PI * (t * 0.78).coerceAtMost(1.0))
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = sin(PI * t)
            val wave = 0.68 * sin(phase) + 0.24 * sin(1.5 * phase) + 0.14 * sin(2.0 * phase)
            out[i] = toSample(wave * env * 0.90)
        }
        return out
    }

    /** 👍 Like: crisp upward bubble pop followed by a bright approval ding. */
    private fun synthesizeLike(): ShortArray {
        val totalMs = 340
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val tSec = i.toDouble() / SAMPLE_RATE
            val pop = if (tSec < 0.13) {
                val p = tSec / 0.13
                val f = 420.0 + 680.0 * p
                phase += 2.0 * PI * f / SAMPLE_RATE
                val e = (1.0 - exp(-p * 30.0)) * exp(-p * 3.5)
                sin(phase) * e * 0.92
            } else 0.0
            val ding = if (tSec >= 0.09) {
                val d = tSec - 0.09
                val e = (d / 0.008).coerceAtMost(1.0) * exp(-d * 9.5)
                (0.75 * sin(2.0 * PI * 1046.5 * d) + 0.25 * sin(2.0 * PI * 1318.5 * d)) * e * 0.85
            } else 0.0
            out[i] = toSample(pop + ding)
        }
        return out
    }

    private fun synthesizeFireWhoosh(): ShortArray {
        val totalMs = 420
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val rng = Random(7)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val env = sin(PI * t) * exp(-t * 1.2)
            val freq = 300.0 + 620.0 * t * t
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val noise = (rng.nextDouble() * 2.0 - 1.0) * 0.24
            val crackle = 0.55 * sin(phase) + 0.25 * sin(1.73 * phase) + noise
            out[i] = toSample(crackle * env * 0.90)
        }
        return out
    }

    private fun synthesizeClap(): ShortArray {
        val totalMs = 460
        val count = SAMPLE_RATE * totalMs / 1000
        val out = ShortArray(count)
        val rng = Random(99)
        val hits = listOf(0, 135, 270)
        for (i in 0 until count) {
            val tMs = (i * 1000.0) / SAMPLE_RATE
            val tSec = i.toDouble() / SAMPLE_RATE
            var v = 0.0
            for (h in hits) {
                if (tMs >= h && tMs < h + 90) {
                    val local = (tMs - h) / 90.0
                    val env = exp(-local * 7.2)
                    val slap = (rng.nextDouble() * 2.0 - 1.0) * 0.52
                    v += env * (slap + 0.35 * sin(2.0 * PI * 980.0 * tSec) + 0.20 * sin(2.0 * PI * 1650.0 * tSec))
                }
            }
            out[i] = toSample(v * 0.90)
        }
        return out
    }

    private fun synthesizePartyFanfare(pitchScale: Double = 1.0): ShortArray {
        val notes = listOf(
            0 to 523.25 * pitchScale,
            90 to 659.25 * pitchScale,
            180 to 783.99 * pitchScale,
            270 to 1046.50 * pitchScale
        )
        return synthesizeNoteSequence(notes, 600)
    }

    private fun synthesizeDoubleChime(f1: Double, f2: Double): ShortArray =
        synthesizeNoteSequence(listOf(0 to f1, 120 to f2), 400)

    private fun synthesizeThinking(): ShortArray =
        synthesizeNoteSequence(listOf(0 to 520.0, 145 to 440.0), 420)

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
                    val decay = exp(-elapsed * 5.2)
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
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = 640.0 + 520.0 * t
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = exp(-t * 3.8) * (t * 25.0).coerceAtMost(1.0)
            out[i] = toSample((0.75 * sin(phase) + 0.25 * sin(2.0 * phase)) * env * 0.90)
        }
        return out
    }

    private fun toSample(value: Double): Short =
        (value.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()

    private fun writeWavFile(file: File, pcm: ShortArray, sampleRate: Int) {
        val dataSize = pcm.size * 2
        val byteRate = sampleRate * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // PCM format
            putShort(1) // Mono
            putInt(sampleRate)
            putInt(byteRate)
            putShort(2) // Block align
            putShort(16) // Bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }
        val pcmBytes = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        pcm.forEach { pcmBytes.putShort(it) }
        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(pcmBytes.array())
        }
    }

    private fun playToneFallback(normalizedEmoji: String, volume: Float) {
        val toneType = when (normalizedEmoji) {
            keyFor(SupportedReactions.HAHA) -> ToneGenerator.TONE_PROP_BEEP2
            keyFor(SupportedReactions.SAD) -> ToneGenerator.TONE_PROP_NACK
            keyFor(SupportedReactions.LOVE) -> ToneGenerator.TONE_PROP_ACK
            keyFor(SupportedReactions.ANGRY) -> ToneGenerator.TONE_SUP_ERROR
            keyFor(SupportedReactions.WOW) -> ToneGenerator.TONE_PROP_PROMPT
            else -> ToneGenerator.TONE_PROP_BEEP
        }
        val pct = (volume * 100f).toInt().coerceIn(50, 100)
        var tg: ToneGenerator? = null
        try {
            tg = ToneGenerator(AudioManager.STREAM_MUSIC, pct)
            tg.startTone(toneType, 180)
        } catch (t: Throwable) {
            Log.w(TAG, "ToneGenerator fallback failed", t)
        } finally {
            runCatching { tg?.release() }
        }
    }
}
