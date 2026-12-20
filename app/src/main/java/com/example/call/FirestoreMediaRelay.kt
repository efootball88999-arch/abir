package com.example.call

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.util.Base64
import android.util.Log
import androidx.camera.core.ImageProxy
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Pure-Kotlin G.711 mu-law codec + JPEG video frame encoder/decoder + audio I/O helpers
 * used as an automatic Firestore-relayed fallback whenever direct P2P WebRTC is blocked
 * by symmetric NAT, cellular firewalls, or emulator networking.
 */
object FirestoreMediaRelay {
    const val AUDIO_SAMPLE_RATE = 8000
    const val AUDIO_CHUNK_SAMPLES = 2000 // 250 ms per chunk
    const val AUDIO_RING_SLOTS = 16
    private const val TAG = "FirestoreMediaRelay"

    private const val MULAW_BIAS = 0x84
    private const val MULAW_CLIP = 32635

    private val expLut = intArrayOf(
        0, 0, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 3, 3, 3, 3,
        4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4, 4,
        5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5,
        5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5,
        6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
        6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
        6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
        6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6, 6,
        7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
        7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
        7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
        7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
        7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
        7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
        7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
        7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7
    )

    fun encodePcm16ToMuLawBase64(pcm: ShortArray, count: Int): String {
        val out = ByteArray(count)
        for (i in 0 until count) {
            out[i] = linearToMuLaw(pcm[i].toInt())
        }
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun decodeMuLawBase64ToPcm16(base64: String): ShortArray? {
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val pcm = ShortArray(bytes.size)
            for (i in bytes.indices) {
                pcm[i] = muLawToLinear(bytes[i])
            }
            pcm
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun linearToMuLaw(sampleInput: Int): Byte {
        var sample = sampleInput
        var sign = (sample shr 8) and 0x80
        if (sign != 0) sample = -sample
        if (sample > MULAW_CLIP) sample = MULAW_CLIP
        sample += MULAW_BIAS
        val exponent = expLut[(sample shr 7) and 0xFF]
        val mantissa = (sample shr (exponent + 3)) and 0x0F
        return (sign or (exponent shl 4) or mantissa).inv().toByte()
    }

    private fun muLawToLinear(muLawByte: Byte): Short {
        val value = muLawByte.toInt().inv() and 0xFF
        val sign = value and 0x80
        val exponent = (value and 0x70) shr 4
        val mantissa = value and 0x0F
        var sample = ((mantissa shl 3) + MULAW_BIAS) shl exponent
        sample -= MULAW_BIAS
        return (if (sign != 0) -sample else sample).toShort()
    }

    fun computeRmsNormalized(buffer: ShortArray, read: Int): Float {
        if (read <= 0) return 0f
        var sumSq = 0.0
        for (i in 0 until read) {
            val v = buffer[i].toDouble()
            sumSq += v * v
        }
        val rms = sqrt(sumSq / read)
        return (rms / 4500.0).toFloat().coerceIn(0f, 1f)
    }

    fun createVoiceRecorder(): Pair<AudioRecord, List<AutoCloseable>>? {
        val minBuf = AudioRecord.getMinBufferSize(
            AUDIO_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return null
        val bufferBytes = max(minBuf, AUDIO_CHUNK_SAMPLES * 2 * 2)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            AUDIO_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferBytes
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            try {
                recorder.release()
            } catch (_: Throwable) {
            }
            return null
        }
        val effects = mutableListOf<AutoCloseable>()
        try {
            if (AcousticEchoCanceler.isAvailable()) {
                AcousticEchoCanceler.create(recorder.audioSessionId)?.let {
                    it.enabled = true
                    effects.add(AutoCloseable { it.release() })
                }
            }
            if (NoiseSuppressor.isAvailable()) {
                NoiseSuppressor.create(recorder.audioSessionId)?.let {
                    it.enabled = true
                    effects.add(AutoCloseable { it.release() })
                }
            }
        } catch (_: Throwable) {
        }
        return recorder to effects
    }

    fun createVoicePlayer(sampleRate: Int = AUDIO_SAMPLE_RATE): AudioTrack? {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return null
        val bufferBytes = max(minBuf, AUDIO_CHUNK_SAMPLES * 2 * 3)
        return try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also { it.play() }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to create AudioTrack", t)
            null
        }
    }

    fun encodeImageProxyToBase64(
        imageProxy: ImageProxy,
        maxDimension: Int = 420,
        quality: Int = 48
    ): String? {
        var sourceBitmap: Bitmap? = null
        var transformed: Bitmap? = null
        return try {
            sourceBitmap = imageProxy.toBitmap()
            val rotation = imageProxy.imageInfo.rotationDegrees.toFloat()
            val w = sourceBitmap.width
            val h = sourceBitmap.height
            val longest = max(w, h)
            val scale = if (longest > maxDimension) maxDimension.toFloat() / longest else 1f
            val matrix = Matrix().apply {
                if (rotation != 0f) postRotate(rotation)
                if (scale != 1f) postScale(scale, scale)
            }
            transformed = if (rotation != 0f || scale != 1f) {
                Bitmap.createBitmap(sourceBitmap, 0, 0, w, h, matrix, true)
            } else {
                sourceBitmap
            }
            val output = ByteArrayOutputStream()
            var q = quality
            while (q >= 22) {
                output.reset()
                transformed.compress(Bitmap.CompressFormat.JPEG, q, output)
                val b64 = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                if (b64.length <= 58_000) return b64
                q -= 8
            }
            null
        } catch (t: Throwable) {
            Log.w(TAG, "encodeImageProxyToBase64 failed", t)
            null
        } finally {
            if (transformed != null && transformed !== sourceBitmap) {
                transformed.recycle()
            }
            sourceBitmap?.recycle()
        }
    }

    fun decodeFrameBase64(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Throwable) {
            null
        }
    }
}
