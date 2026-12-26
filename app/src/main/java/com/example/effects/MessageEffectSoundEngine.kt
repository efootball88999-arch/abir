package com.example.effects

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.util.Log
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

/**
 * Low-latency SoundPool engine generating distinct synthesized 16-bit PCM WAV effects
 * for all 18 Message Effects once in cacheDir so playback is instant and battery-friendly.
 */
object MessageEffectSoundEngine {
    private const val TAG = "MsgEffectSfx"
    private const val SAMPLE_RATE = 16_000
    private const val CACHE_DIR = "msg_effect_sfx_v1"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initStarted = AtomicBoolean(false)
    private val soundIds = ConcurrentHashMap<MessageEffectType, Int>()
    private val loadedIds = ConcurrentHashMap.newKeySet<Int>()

    @Volatile
    private var soundPool: SoundPool? = null

    @Volatile
    private var lastPlayedAtMs: Long = 0L

    fun init(context: Context) {
        if (!initStarted.compareAndSet(false, true)) return
        val appCtx = context.applicationContext
        scope.launch {
            runCatching {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val pool = SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(attrs)
                    .build()
                pool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) loadedIds.add(sampleId)
                }
                soundPool = pool

                val dir = File(appCtx.cacheDir, CACHE_DIR).apply { if (!exists()) mkdirs() }
                MessageEffectType.entries.forEach { effect ->
                    val file = File(dir, "${effect.id}.wav")
                    if (!file.exists() || file.length() < 128L) {
                        writeWav(file, synthesize(effect))
                    }
                    val id = pool.load(file.absolutePath, 1)
                    if (id > 0) soundIds[effect] = id
                }
            }.onFailure {
                Log.w(TAG, "SoundPool init failed", it)
                initStarted.set(false)
            }
        }
    }

    fun play(
        context: Context,
        effect: MessageEffectType,
        config: MessageEffectConfig = MessageEffectsStore.config.value,
        forcePlay: Boolean = false
    ) {
        if (!forcePlay && (!config.enabled || !config.soundEnabled)) return
        if (config.soundVolume <= 0.01f) return
        val now = System.currentTimeMillis()
        if (!forcePlay && now - lastPlayedAtMs < 180L) return
        lastPlayedAtMs = now

        if (soundPool == null) {
            init(context)
            return
        }
        val id = soundIds[effect] ?: return
        if (id !in loadedIds) return
        val vol = config.soundVolume.coerceIn(0f, 1f)
        runCatching {
            soundPool?.play(id, vol, vol, 1, 0, 1.0f)
        }
    }

    private fun synthesize(effect: MessageEffectType): ShortArray {
        val durationSec = when (effect) {
            MessageEffectType.THUNDER_LIGHTNING,
            MessageEffectType.LASER_EFFECT,
            MessageEffectType.NINJA_EFFECT,
            MessageEffectType.SUPER_PUNCH -> 0.36f
            MessageEffectType.FIREWORKS,
            MessageEffectType.GALAXY_EFFECT,
            MessageEffectType.MAGIC_EFFECT -> 0.58f
            else -> 0.48f
        }
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        val rng = Random(effect.ordinal * 997 + 13)
        var phase = 0.0
        var lastNoise = 0.0

        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / count
            val noise = rng.nextDouble(-1.0, 1.0)
            lastNoise = lastNoise * 0.72 + noise * 0.28

            val sample = when (effect) {
                MessageEffectType.ROCKET_LAUNCH -> {
                    val env = sin(p * PI) * (1.0 - 0.15 * p)
                    val roar = lastNoise * 0.65
                    val freq = 140.0 + 420.0 * p * p
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    (roar + 0.35 * sin(phase)) * env
                }
                MessageEffectType.BOMB_EXPLOSION -> {
                    val env = exp(-t * 6.5)
                    val freq = 110.0 * exp(-t * 5.0) + 32.0
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    (lastNoise * 0.7 + 0.55 * sin(phase)) * env
                }
                MessageEffectType.FIREWORKS -> {
                    val env = if (p < 0.35) (p / 0.35) * 0.4 else exp(-(p - 0.35) * 5.0)
                    val sparkle = if (p > 0.35 && rng.nextFloat() < 0.03f) noise * 0.9 else 0.0
                    val freq = 520.0 + 680.0 * (1.0 - p)
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    (sin(phase) * 0.3 + lastNoise * 0.5 + sparkle) * env
                }
                MessageEffectType.FIRE_BLAST -> {
                    val env = sin(p * PI)
                    val crackle = if (rng.nextFloat() < 0.02f) noise else 0.0
                    (lastNoise * 0.78 + crackle * 0.35) * env
                }
                MessageEffectType.THUNDER_LIGHTNING -> {
                    val env = exp(-t * 8.0)
                    val zap = sin(2.0 * PI * (1200.0 * exp(-t * 14.0) + 90.0) * t)
                    (noise * 0.6 + zap * 0.45) * env
                }
                MessageEffectType.MAGIC_EFFECT -> {
                    val env = exp(-t * 3.8)
                    val c1 = sin(2.0 * PI * 784.0 * t)
                    val c2 = sin(2.0 * PI * 1046.5 * t) * if (p > 0.12) 1.0 else 0.0
                    val c3 = sin(2.0 * PI * 1568.0 * t) * if (p > 0.28) 1.0 else 0.0
                    (c1 * 0.35 + c2 * 0.35 + c3 * 0.3) * env
                }
                MessageEffectType.HEART_EXPLOSION -> {
                    val env = exp(-t * 4.5) * sin((p * PI).coerceAtMost(PI))
                    val freq = 520.0 + 320.0 * sin(p * PI * 2.0)
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    sin(phase) * env * 0.8
                }
                MessageEffectType.PARTY_BLAST -> {
                    val env = exp(-t * 4.2)
                    val pop = if (t < 0.04) noise * 0.85 else 0.0
                    val tone = sin(2.0 * PI * 660.0 * t) + 0.5 * sin(2.0 * PI * 990.0 * t)
                    (pop + tone * 0.35) * env
                }
                MessageEffectType.METEOR_EFFECT -> {
                    val env = sin(p * PI)
                    val freq = 1400.0 * exp(-p * 2.3) + 120.0
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    (sin(phase) * 0.4 + lastNoise * 0.55) * env
                }
                MessageEffectType.LASER_EFFECT -> {
                    val env = exp(-t * 6.0)
                    val freq = 1900.0 * exp(-t * 9.0) + 160.0
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    tanh(sin(phase) * 1.9) * env * 0.85
                }
                MessageEffectType.SMOKE_EFFECT -> {
                    val env = sin(p * PI) * 0.7
                    lastNoise * env
                }
                MessageEffectType.NINJA_EFFECT -> {
                    val env = exp(-t * 9.0)
                    val freq = 650.0 + 1800.0 * p
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    (lastNoise * 0.55 + sin(phase) * 0.35) * env
                }
                MessageEffectType.PORTAL_EFFECT -> {
                    val env = sin(p * PI)
                    val lfo = 1.0 + 0.35 * sin(2.0 * PI * 14.0 * t)
                    val freq = 260.0 * lfo + 220.0 * p
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    (sin(phase) * 0.65 + lastNoise * 0.25) * env
                }
                MessageEffectType.ICE_EFFECT -> {
                    val env = exp(-t * 5.0)
                    val chime = sin(2.0 * PI * 1760.0 * t) + 0.6 * sin(2.0 * PI * 2637.0 * t)
                    (chime * 0.42 + noise * 0.08) * env
                }
                MessageEffectType.WATER_SPLASH -> {
                    val env = exp(-t * 5.5)
                    val freq = 340.0 + 700.0 * p
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    (sin(phase) * 0.3 + lastNoise * 0.65) * env
                }
                MessageEffectType.GHOST_EFFECT -> {
                    val env = sin(p * PI)
                    val freq = 410.0 + 140.0 * sin(2.0 * PI * 5.5 * t)
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    sin(phase) * env * 0.65
                }
                MessageEffectType.GALAXY_EFFECT -> {
                    val env = sin(p * PI)
                    val pad = 0.4 * sin(2.0 * PI * 330.0 * t) + 0.35 * sin(2.0 * PI * 495.0 * t)
                    val shimmer = 0.25 * sin(2.0 * PI * (990.0 + 400.0 * p) * t)
                    (pad + shimmer) * env
                }
                MessageEffectType.SUPER_PUNCH -> {
                    val env = exp(-t * 10.5)
                    val freq = 180.0 * exp(-t * 11.0) + 48.0
                    phase += 2.0 * PI * freq / SAMPLE_RATE
                    tanh((sin(phase) * 1.4 + noise * 0.6)) * env
                }
            }
            out[i] = (tanh(sample * 0.9) * Short.MAX_VALUE * 0.82).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun writeWav(file: File, pcm: ShortArray) {
        val dataSize = pcm.size * 2
        val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
        buffer.putInt(36 + dataSize)
        buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
        buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
        buffer.putInt(16)
        buffer.putShort(1)
        buffer.putShort(1)
        buffer.putInt(SAMPLE_RATE)
        buffer.putInt(SAMPLE_RATE * 2)
        buffer.putShort(2)
        buffer.putShort(16)
        buffer.put("data".toByteArray(Charsets.US_ASCII))
        buffer.putInt(dataSize)
        for (s in pcm) buffer.putShort(s)
        FileOutputStream(file).use { it.write(buffer.array()) }
    }
}
