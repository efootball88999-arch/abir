package com.example.media

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Records compact AAC (.m4a) voice messages (with AMR fallback) that fit inside
 * a single Firestore message document (up to ~120 seconds of crisp speech) and
 * decodes received Base64 voice payloads to cached local files for MediaPlayer.
 */
class VoiceNoteRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L
    private var activeMimeType: String = "audio/mp4"

    val isRecording: Boolean
        get() = recorder != null

    fun startRecording(): Result<Unit> {
        stopAndDiscard()
        val dir = File(context.cacheDir, "voice_notes").apply { mkdirs() }
        val file = File(dir, "alaap_voice_${System.currentTimeMillis()}.m4a")
        return try {
            val mr = createRecorder().apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(22050)
                setAudioEncodingBitRate(24000)
                setMaxDuration(120_000)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            recorder = mr
            outputFile = file
            activeMimeType = "audio/mp4"
            startedAtMs = System.currentTimeMillis()
            Result.success(Unit)
        } catch (_: Throwable) {
            // Fallback to AMR_NB / 3GP for devices or emulators without AAC encoder support
            try {
                file.delete()
                val fallbackFile = File(dir, "alaap_voice_${System.currentTimeMillis()}.3gp")
                val mr = createRecorder().apply {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                    setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
                    setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
                    setAudioChannels(1)
                    setAudioSamplingRate(8000)
                    setAudioEncodingBitRate(12200)
                    setMaxDuration(120_000)
                    setOutputFile(fallbackFile.absolutePath)
                    prepare()
                    start()
                }
                recorder = mr
                outputFile = fallbackFile
                activeMimeType = "audio/3gpp"
                startedAtMs = System.currentTimeMillis()
                Result.success(Unit)
            } catch (e: Throwable) {
                stopAndDiscard()
                Result.failure(e)
            }
        }
    }

    fun getAmplitudeNormalized(): Float {
        return try {
            val amp = recorder?.maxAmplitude ?: 0
            (amp / 18000f).coerceIn(0.08f, 1f)
        } catch (_: Throwable) {
            0.12f
        }
    }

    fun elapsedMs(): Long {
        if (startedAtMs == 0L) return 0L
        return (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
    }

    fun stopAndPrepare(): Result<PreparedMedia> {
        val mr = recorder ?: return Result.failure(IllegalStateException("Recording is not active"))
        val file = outputFile
        val durationMs = elapsedMs()
        recorder = null
        outputFile = null
        startedAtMs = 0L

        return try {
            try {
                mr.stop()
            } catch (e: Throwable) {
                mr.release()
                file?.delete()
                return Result.failure(e)
            }
            mr.release()

            if (file == null || !file.exists() || file.length() < 200L || durationMs < 600L) {
                file?.delete()
                return Result.failure(IllegalArgumentException("Recording is too short"))
            }

            val bytes = file.readBytes()
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            if (b64.length > 640_000) {
                file.delete()
                return Result.failure(IllegalStateException("Voice message is too large"))
            }

            Result.success(
                PreparedMedia(
                    messageType = "voice",
                    mimeType = activeMimeType,
                    mediaBase64 = b64,
                    thumbBase64 = "",
                    durationMs = durationMs,
                    localUri = Uri.fromFile(file).toString().take(500),
                    previewLabel = "🎤 Voice message",
                    localFilePath = file.absolutePath,
                    rawFileSizeBytes = file.length()
                )
            )
        } catch (e: Throwable) {
            try {
                mr.release()
            } catch (_: Throwable) {
            }
            file?.delete()
            Result.failure(e)
        }
    }

    fun stopAndDiscard() {
        val mr = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        startedAtMs = 0L
        if (mr != null) {
            try {
                mr.stop()
            } catch (_: Throwable) {
            }
            try {
                mr.release()
            } catch (_: Throwable) {
            }
        }
        try {
            file?.delete()
        } catch (_: Throwable) {
        }
    }

    private fun createRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    companion object {
        suspend fun getPlayableVoiceFile(
            context: Context,
            messageId: String,
            mediaBase64: String,
            mimeType: String,
            localMediaUri: String
        ): File? = withContext(Dispatchers.IO) {
            if (mediaBase64.isNotBlank()) {
                try {
                    val safeName = messageId.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "voice" }
                    val ext = if (mimeType.contains("3gpp")) "3gp" else "m4a"
                    val outFile = File(context.cacheDir, "alaap_voice_$safeName.$ext")
                    if (!outFile.exists() || outFile.length() == 0L) {
                        val decoded = Base64.decode(mediaBase64, Base64.DEFAULT)
                        FileOutputStream(outFile).use { it.write(decoded) }
                    }
                    return@withContext outFile
                } catch (_: Throwable) {
                }
            }
            if (localMediaUri.isNotBlank()) {
                try {
                    val parsed = Uri.parse(localMediaUri)
                    if (parsed.scheme == "file" && !parsed.path.isNullOrBlank()) {
                        val f = File(parsed.path!!)
                        if (f.exists()) return@withContext f
                    }
                } catch (_: Throwable) {
                }
            }
            null
        }
    }
}
