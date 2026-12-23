package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import android.graphics.Rect
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.media.PreparedMedia
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.roundToInt

enum class PhotoFilterPreset(val label: String) {
    NORMAL("Original"),
    VIVID("Vivid"),
    WARM("Warm"),
    COOL("Cool"),
    BW("B&W"),
    DIM("Moody")
}

enum class PhotoCropPreset(val label: String, val ratio: Float?) {
    ORIGINAL("Free", null),
    SQUARE("1:1", 1f),
    FOUR_THREE("4:3", 4f / 3f),
    WIDE("16:9", 16f / 9f)
}

private data class DrawStroke(
    val color: Color,
    val points: List<Offset>
)

private fun buildColorMatrix(preset: PhotoFilterPreset): ColorMatrix? = when (preset) {
    PhotoFilterPreset.NORMAL -> null
    PhotoFilterPreset.VIVID -> ColorMatrix().apply { setSaturation(1.45f) }
    PhotoFilterPreset.WARM -> ColorMatrix(
        floatArrayOf(
            1.12f, 0f, 0f, 0f, 12f,
            0f, 1.03f, 0f, 0f, 4f,
            0f, 0f, 0.88f, 0f, -8f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    PhotoFilterPreset.COOL -> ColorMatrix(
        floatArrayOf(
            0.90f, 0f, 0f, 0f, -6f,
            0f, 1.02f, 0f, 0f, 4f,
            0f, 0f, 1.15f, 0f, 12f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    PhotoFilterPreset.BW -> ColorMatrix().apply { setSaturation(0f) }
    PhotoFilterPreset.DIM -> ColorMatrix(
        floatArrayOf(
            0.85f, 0f, 0f, 0f, -14f,
            0f, 0.85f, 0f, 0f, -14f,
            0f, 0f, 0.90f, 0f, -10f,
            0f, 0f, 0f, 1f, 0f
        )
    )
}

private fun applyEditsToBitmap(
    src: Bitmap,
    filter: PhotoFilterPreset,
    crop: PhotoCropPreset,
    strokes: List<DrawStroke>,
    canvasSize: IntSize,
    overlayText: String,
    overlayColor: Color
): Bitmap {
    val cropRatio = crop.ratio
    val (cx, cy, cw, ch) = if (cropRatio != null) {
        val srcRatio = src.width.toFloat() / src.height.toFloat()
        if (srcRatio > cropRatio) {
            val w = (src.height * cropRatio).roundToInt().coerceIn(1, src.width)
            listOf((src.width - w) / 2, 0, w, src.height)
        } else {
            val h = (src.width / cropRatio).roundToInt().coerceIn(1, src.height)
            listOf(0, (src.height - h) / 2, src.width, h)
        }
    } else {
        listOf(0, 0, src.width, src.height)
    }

    val maxDim = 1280f
    val scale = min(1f, maxDim / maxOf(cw, ch).toFloat())
    val outW = (cw * scale).roundToInt().coerceAtLeast(1)
    val outH = (ch * scale).roundToInt().coerceAtLeast(1)
    val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(out)

    val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    buildColorMatrix(filter)?.let { imgPaint.colorFilter = ColorMatrixColorFilter(it) }
    canvas.drawBitmap(src, Rect(cx, cy, cx + cw, cy + ch), Rect(0, 0, outW, outH), imgPaint)

    if (canvasSize.width > 0 && canvasSize.height > 0) {
        val sx = outW.toFloat() / canvasSize.width.toFloat()
        val sy = outH.toFloat() / canvasSize.height.toFloat()
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 8f * ((sx + sy) / 2f).coerceAtLeast(1f)
        }
        strokes.forEach { stroke ->
            if (stroke.points.size >= 2) {
                strokePaint.color = stroke.color.toArgb()
                val path = AndroidPath()
                path.moveTo(stroke.points.first().x * sx, stroke.points.first().y * sy)
                for (i in 1 until stroke.points.size) {
                    path.lineTo(stroke.points[i].x * sx, stroke.points[i].y * sy)
                }
                canvas.drawPath(path, strokePaint)
            }
        }
    }

    val text = overlayText.trim()
    if (text.isNotEmpty()) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = overlayColor.toArgb()
            textSize = (outH * 0.065f).coerceIn(28f, 76f)
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            setShadowLayer(8f, 0f, 3f, android.graphics.Color.BLACK)
        }
        canvas.drawText(text, outW / 2f, outH * 0.86f, textPaint)
    }
    return out
}

/**
 * In-app Pre-Send Photo Editor supporting crop presets, color filters,
 * freehand drawing, and text overlay. Exports a Firestore-safe PreparedMedia JPEG.
 */
@Composable
fun PhotoEditorDialog(
    sourceBitmap: Bitmap,
    originalFileName: String = "edited_photo.jpg",
    onCancel: () -> Unit,
    onDone: (PreparedMedia) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(PhotoFilterPreset.NORMAL) }
    var selectedCrop by remember { mutableStateOf(PhotoCropPreset.ORIGINAL) }
    var overlayText by remember { mutableStateOf("") }
    var drawEnabled by remember { mutableStateOf(false) }
    var activeColor by remember { mutableStateOf(Color(0xFF2CE0D5)) }
    val strokes = remember { mutableStateListOf<DrawStroke>() }
    var currentPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var previewSize by remember { mutableStateOf(IntSize.Zero) }

    val palette = listOf(Color.White, Color(0xFF2CE0D5), Color(0xFFFFC107), Color(0xFFEF4444), Color(0xFF7C3AED))

    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0E131A)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(onClick = onCancel, modifier = Modifier.testTag("photo_editor_cancel")) {
                        Icon(Icons.Filled.Close, contentDescription = "Close editor", tint = Color.White)
                    }
                    Text(
                        text = "Edit Photo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Row {
                        if (strokes.isNotEmpty()) {
                            IconButton(
                                onClick = { strokes.removeAt(strokes.lastIndex) },
                                modifier = Modifier.testTag("photo_editor_undo")
                            ) {
                                Icon(Icons.Filled.Undo, contentDescription = "Undo stroke", tint = Color.White)
                            }
                        }
                        Button(
                            onClick = {
                                val edited = applyEditsToBitmap(
                                    src = sourceBitmap,
                                    filter = selectedFilter,
                                    crop = selectedCrop,
                                    strokes = strokes.toList(),
                                    canvasSize = previewSize,
                                    overlayText = overlayText,
                                    overlayColor = activeColor
                                )
                                val baos = ByteArrayOutputStream()
                                var quality = 86
                                edited.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                                while (baos.size() > 420_000 && quality > 45) {
                                    baos.reset()
                                    quality -= 10
                                    edited.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                                }
                                val bytes = baos.toByteArray()
                                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                                val thumbScale = min(1f, 240f / maxOf(edited.width, edited.height).toFloat())
                                val thumb = Bitmap.createScaledBitmap(
                                    edited,
                                    (edited.width * thumbScale).roundToInt().coerceAtLeast(1),
                                    (edited.height * thumbScale).roundToInt().coerceAtLeast(1),
                                    true
                                )
                                val tBaos = ByteArrayOutputStream()
                                thumb.compress(Bitmap.CompressFormat.JPEG, 70, tBaos)
                                val thumbB64 = Base64.encodeToString(tBaos.toByteArray(), Base64.NO_WRAP)
                                onDone(
                                    PreparedMedia(
                                        messageType = "image",
                                        mimeType = "image/jpeg",
                                        mediaBase64 = b64,
                                        thumbBase64 = thumbB64,
                                        durationMs = 0L,
                                        localUri = "",
                                        previewLabel = "Edited photo",
                                        fileName = originalFileName.ifBlank { "edited.jpg" },
                                        rawFileSizeBytes = bytes.size.toLong(),
                                        mediaWidth = edited.width,
                                        mediaHeight = edited.height,
                                        isOriginalQuality = true
                                    )
                                )
                            },
                            modifier = Modifier.testTag("photo_editor_done")
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Apply")
                        }
                    }
                }

                // Canvas Preview
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val ratio = selectedCrop.ratio ?: (sourceBitmap.width.toFloat() / sourceBitmap.height.toFloat().coerceAtLeast(1f))
                    val colorMatrix = remember(selectedFilter) { buildColorMatrix(selectedFilter) }
                    val imgBitmap = remember(sourceBitmap, selectedFilter, selectedCrop) {
                        val base = if (selectedFilter == PhotoFilterPreset.NORMAL && selectedCrop == PhotoCropPreset.ORIGINAL) {
                            sourceBitmap
                        } else {
                            applyEditsToBitmap(sourceBitmap, selectedFilter, selectedCrop, emptyList(), IntSize.Zero, "", Color.White)
                        }
                        base.asImageBitmap()
                    }

                    Box(
                        modifier = Modifier
                            .aspectRatio(ratio.coerceIn(0.6f, 1.9f))
                            .clip(RoundedCornerShape(12.dp))
                            .onSizeChanged { previewSize = it }
                            .pointerInput(drawEnabled, activeColor) {
                                if (!drawEnabled) return@pointerInput
                                detectDragGestures(
                                    onDragStart = { start -> currentPoints = listOf(start) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        currentPoints = currentPoints + change.position
                                    },
                                    onDragEnd = {
                                        if (currentPoints.size >= 2) {
                                            strokes.add(DrawStroke(activeColor, currentPoints))
                                        }
                                        currentPoints = emptyList()
                                    }
                                )
                            }
                    ) {
                        androidx.compose.foundation.Image(
                            bitmap = imgBitmap,
                            contentDescription = "Edited photo preview",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            strokes.forEach { stroke ->
                                if (stroke.points.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(stroke.points.first().x, stroke.points.first().y)
                                        for (i in 1 until stroke.points.size) lineTo(stroke.points[i].x, stroke.points[i].y)
                                    }
                                    drawPath(path, stroke.color, style = Stroke(8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                }
                            }
                            if (currentPoints.size >= 2) {
                                val path = Path().apply {
                                    moveTo(currentPoints.first().x, currentPoints.first().y)
                                    for (i in 1 until currentPoints.size) lineTo(currentPoints[i].x, currentPoints[i].y)
                                }
                                drawPath(path, activeColor, style = Stroke(8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                        }
                        if (overlayText.isNotBlank()) {
                            Text(
                                text = overlayText,
                                color = activeColor,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 22.dp, start = 12.dp, end = 12.dp)
                            )
                        }
                    }
                }

                // Controls Panel
                Surface(
                    color = Color(0xFF171E28),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PhotoCropPreset.entries.forEach { crop ->
                                FilterChip(
                                    selected = selectedCrop == crop,
                                    onClick = { selectedCrop = crop },
                                    label = { Text(crop.label) }
                                )
                            }
                            FilterChip(
                                selected = drawEnabled,
                                onClick = { drawEnabled = !drawEnabled },
                                label = { Text(if (drawEnabled) "Drawing ON" else "Draw") }
                            )
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PhotoFilterPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = selectedFilter == preset,
                                    onClick = { selectedFilter = preset },
                                    label = { Text(preset.label) }
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            palette.forEach { c ->
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(c)
                                        .border(
                                            width = if (activeColor == c) 2.5.dp else 1.dp,
                                            color = if (activeColor == c) Color.White else Color.Gray,
                                            shape = CircleShape
                                        )
                                        .clickable { activeColor = c }
                                )
                            }
                            OutlinedTextField(
                                value = overlayText,
                                onValueChange = { if (it.length <= 40) overlayText = it },
                                placeholder = { Text("Text overlay…", color = Color.Gray) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
