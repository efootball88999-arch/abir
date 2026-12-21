package com.example.status

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.Typeface
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

enum class StatusFilterPreset(val raw: String, val label: String) {
    ORIGINAL("original", "Original"),
    WARM("warm", "Warm"),
    COOL("cool", "Cool"),
    BW("bw", "B&W"),
    VINTAGE("vintage", "Vintage"),
    VIVID("vivid", "Vivid")
}

enum class StatusCropAspect(val raw: String, val label: String, val ratio: Float?) {
    FIT("fit", "Fit", null),
    PORTRAIT_9_16("9_16", "9:16", 9f / 16f),
    SQUARE("1_1", "1:1", 1f)
}

data class DrawStrokePoint(val nx: Float, val ny: Float)

data class DrawStroke(
    val colorArgb: Int,
    val widthDp: Float,
    val points: List<DrawStrokePoint>
)

data class StatusPhotoEditState(
    val rotationDeg: Float = 0f,
    val cropAspect: StatusCropAspect = StatusCropAspect.FIT,
    val filter: StatusFilterPreset = StatusFilterPreset.ORIGINAL,
    val brightness: Float = 0f, // -0.5..0.5
    val contrast: Float = 1f,   // 0.6..1.6
    val saturation: Float = 1f, // 0..2
    val overlayText: String = "",
    val overlayEmoji: String = "",
    val strokes: List<DrawStroke> = emptyList()
)

data class ProcessedStatusMedia(
    val bytes: ByteArray,
    val thumbBase64: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val durationMs: Long = 0L,
    val fileName: String = ""
)

object StatusMediaProcessor {

    fun buildColorMatrix(
        filter: StatusFilterPreset,
        brightness: Float,
        contrast: Float,
        saturation: Float
    ): ColorMatrix {
        val result = ColorMatrix()

        val satMatrix = ColorMatrix().apply { setSaturation(saturation.coerceIn(0f, 2f)) }
        result.postConcat(satMatrix)

        val c = contrast.coerceIn(0.5f, 1.8f)
        val b = (brightness.coerceIn(-0.5f, 0.5f) * 255f)
        val translate = (-0.5f * c + 0.5f) * 255f + b
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.postConcat(bcMatrix)

        val preset = when (filter) {
            StatusFilterPreset.ORIGINAL -> null
            StatusFilterPreset.WARM -> ColorMatrix(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, 14f,
                    0f, 1.03f, 0f, 0f, 6f,
                    0f, 0f, 0.88f, 0f, -10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            StatusFilterPreset.COOL -> ColorMatrix(
                floatArrayOf(
                    0.90f, 0f, 0f, 0f, -8f,
                    0f, 1.02f, 0f, 0f, 4f,
                    0f, 0f, 1.15f, 0f, 16f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            StatusFilterPreset.BW -> ColorMatrix().apply { setSaturation(0f) }
            StatusFilterPreset.VINTAGE -> ColorMatrix(
                floatArrayOf(
                    0.95f, 0.25f, 0.08f, 0f, 12f,
                    0.12f, 0.88f, 0.08f, 0f, 6f,
                    0.06f, 0.16f, 0.68f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            StatusFilterPreset.VIVID -> ColorMatrix().apply { setSaturation(1.45f) }
        }
        if (preset != null) result.postConcat(preset)
        return result
    }

    suspend fun decodeBitmapFromUri(
        context: Context,
        uri: Uri,
        maxDimension: Int = 1440
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@withContext null

            val exifRot = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    when (ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            }.getOrDefault(0f)

            if (exifRot != 0f) {
                val m = Matrix().apply { postRotate(exifRot) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
            } else {
                decoded
            }
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun renderEditedPhoto(
        source: Bitmap,
        edit: StatusPhotoEditState,
        isOriginalQuality: Boolean
    ): ProcessedStatusMedia = withContext(Dispatchers.Default) {
        val rotMatrix = Matrix().apply { postRotate(edit.rotationDeg % 360f) }
        val rotated = if (edit.rotationDeg % 360f != 0f) {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, rotMatrix, true)
        } else {
            source
        }

        val cropped = edit.cropAspect.ratio?.let { targetRatio ->
            val srcRatio = rotated.width.toFloat() / rotated.height.toFloat().coerceAtLeast(1f)
            if (srcRatio > targetRatio) {
                val newW = (rotated.height * targetRatio).toInt().coerceIn(1, rotated.width)
                val x = (rotated.width - newW) / 2
                Bitmap.createBitmap(rotated, x, 0, newW, rotated.height)
            } else {
                val newH = (rotated.width / targetRatio).toInt().coerceIn(1, rotated.height)
                val y = (rotated.height - newH) / 2
                Bitmap.createBitmap(rotated, 0, y, rotated.width, newH)
            }
        } ?: rotated

        val maxOutDim = if (isOriginalQuality) 1440 else 960
        val scale = minOf(
            1f,
            maxOutDim.toFloat() / maxOf(cropped.width, cropped.height).toFloat().coerceAtLeast(1f)
        )
        val outW = (cropped.width * scale).toInt().coerceAtLeast(1)
        val outH = (cropped.height * scale).toInt().coerceAtLeast(1)

        val outBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBitmap)

        val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(
                buildColorMatrix(edit.filter, edit.brightness, edit.contrast, edit.saturation)
            )
        }
        canvas.drawBitmap(
            cropped,
            Rect(0, 0, cropped.width, cropped.height),
            Rect(0, 0, outW, outH),
            imgPaint
        )

        // Draw freehand strokes
        for (stroke in edit.strokes) {
            if (stroke.points.size < 2) continue
            val path = Path().apply {
                moveTo(stroke.points[0].nx * outW, stroke.points[0].ny * outH)
                for (i in 1 until stroke.points.size) {
                    lineTo(stroke.points[i].nx * outW, stroke.points[i].ny * outH)
                }
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stroke.colorArgb
                style = Paint.Style.STROKE
                strokeWidth = (stroke.widthDp / 360f) * outW
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(path, p)
        }

        // Draw emoji badge
        if (edit.overlayEmoji.isNotBlank()) {
            val ePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = outW * 0.16f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(edit.overlayEmoji, outW * 0.5f, outH * 0.30f, ePaint)
        }

        // Draw overlay text pill
        if (edit.overlayText.isNotBlank()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = outW * 0.058f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                setShadowLayer(8f, 0f, 3f, android.graphics.Color.argb(160, 0, 0, 0))
            }
            val cy = outH * 0.78f
            val measuredW = textPaint.measureText(edit.overlayText).coerceAtMost(outW * 0.86f)
            val padH = outW * 0.04f
            val padV = outW * 0.025f
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(140, 15, 23, 42)
            }
            canvas.drawRoundRect(
                (outW - measuredW) / 2f - padH,
                cy - textPaint.textSize - padV * 0.4f,
                (outW + measuredW) / 2f + padH,
                cy + padV,
                28f,
                28f,
                pillPaint
            )
            canvas.drawText(edit.overlayText, outW * 0.5f, cy, textPaint)
        }

        val jpegQuality = if (isOriginalQuality) 88 else 68
        val fullBytes = compressBitmap(outBitmap, jpegQuality, maxBytes = if (isOriginalQuality) 1_600_000 else 360_000)
        val thumbBase64 = makeThumbnailBase64(outBitmap)

        ProcessedStatusMedia(
            bytes = fullBytes,
            thumbBase64 = thumbBase64,
            mimeType = "image/jpeg",
            width = outW,
            height = outH,
            fileName = "status_${System.currentTimeMillis()}.jpg"
        )
    }

    suspend fun readUriMediaBytes(
        context: Context,
        uri: Uri,
        fallbackMime: String
    ): Result<ProcessedStatusMedia> = withContext(Dispatchers.IO) {
        runCatching {
            val mime = context.contentResolver.getType(uri)?.ifBlank { fallbackMime } ?: fallbackMime
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: throw IllegalStateException("Unable to read selected file")
            val maxAllowed = 24 * 1024 * 1024
            if (bytes.size > maxAllowed) {
                throw IllegalArgumentException("File exceeds 24 MB status limit")
            }

            var durationMs = 0L
            var width = 0
            var height = 0
            var thumbB64 = ""
            if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    if (mime.startsWith("video/")) {
                        retriever.getFrameAtTime(0L)?.let { frame ->
                            thumbB64 = makeThumbnailBase64(frame)
                        }
                    }
                } catch (_: Throwable) {
                } finally {
                    runCatching { retriever.release() }
                }
            } else if (mime.contains("gif", ignoreCase = true)) {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bmp ->
                    width = bmp.width
                    height = bmp.height
                    thumbB64 = makeThumbnailBase64(bmp)
                }
            }

            val ext = when {
                mime.contains("mp4") -> "mp4"
                mime.contains("gif") -> "gif"
                mime.contains("mpeg") -> "mp3"
                mime.contains("wav") -> "wav"
                mime.contains("audio") -> "m4a"
                else -> "bin"
            }

            ProcessedStatusMedia(
                bytes = bytes,
                thumbBase64 = thumbB64,
                mimeType = mime,
                width = width,
                height = height,
                durationMs = durationMs,
                fileName = "status_${System.currentTimeMillis()}.$ext"
            )
        }
    }

    fun makeThumbnailBase64(source: Bitmap, maxDim: Int = 360): String {
        val scale = minOf(1f, maxDim.toFloat() / maxOf(source.width, source.height).toFloat().coerceAtLeast(1f))
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, w, h, true)
        val bytes = ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 60, out)
            out.toByteArray()
        }
        return Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    private fun compressBitmap(bitmap: Bitmap, startQuality: Int, maxBytes: Int): ByteArray {
        var q = startQuality
        while (q >= 40) {
            val bytes = ByteArrayOutputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, q, out)
                out.toByteArray()
            }
            if (bytes.size <= maxBytes) return bytes
            q -= 10
        }
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 40, out)
            out.toByteArray()
        }
    }
}
