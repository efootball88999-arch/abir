package com.example.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

enum class ChatWallpaperTheme(
    val id: String,
    val label: String,
    val colors: List<Color>,
    @DrawableRes val imageRes: Int? = null,
    val scrimAlphaLight: Float = 0.14f,
    val scrimAlphaDark: Float = 0.34f,
    val isScenic: Boolean = false
) {
    // --- Default ---
    DEFAULT(
        id = "default",
        label = "Default",
        colors = listOf(Color(0xFFE7EFF7), Color(0xFFDCE8F4))
    ),

    // --- Scenic Nature Photo Themes ---
    ALPINE_PEAKS(
        id = "alpine_peaks",
        label = "Alpine Peaks",
        colors = listOf(Color(0xFF4B6B82), Color(0xFF1F4E5F)),
        imageRes = R.drawable.img_theme_alpine_peaks,
        scrimAlphaLight = 0.12f,
        scrimAlphaDark = 0.36f,
        isScenic = true
    ),
    TROPICAL_OCEAN(
        id = "tropical_ocean",
        label = "Ocean Shore",
        colors = listOf(Color(0xFF0E7490), Color(0xFF1E3A5F)),
        imageRes = R.drawable.img_theme_tropical_ocean,
        scrimAlphaLight = 0.12f,
        scrimAlphaDark = 0.34f,
        isScenic = true
    ),
    MISTY_FOREST(
        id = "misty_forest",
        label = "Misty Forest",
        colors = listOf(Color(0xFF2D4A36), Color(0xFF132A1B)),
        imageRes = R.drawable.img_theme_misty_forest,
        scrimAlphaLight = 0.14f,
        scrimAlphaDark = 0.38f,
        isScenic = true
    ),
    DESERT_SUNSET(
        id = "desert_sunset",
        label = "Desert Dusk",
        colors = listOf(Color(0xFF6B4C7A), Color(0xFFC97B4B)),
        imageRes = R.drawable.img_theme_desert_sunset,
        scrimAlphaLight = 0.12f,
        scrimAlphaDark = 0.34f,
        isScenic = true
    ),
    AURORA_FJORD(
        id = "aurora_fjord",
        label = "Aurora Fjord",
        colors = listOf(Color(0xFF0B2535), Color(0xFF134E4A)),
        imageRes = R.drawable.img_theme_aurora_fjord,
        scrimAlphaLight = 0.10f,
        scrimAlphaDark = 0.28f,
        isScenic = true
    ),

    // --- Nature-Inspired Gradient Themes ---
    SAKURA_BLOOM(
        id = "sakura_bloom",
        label = "Sakura",
        colors = listOf(Color(0xFFFCE7F3), Color(0xFFFBCFE8), Color(0xFFDDD6FE))
    ),
    EMERALD_LAGOON(
        id = "emerald_lagoon",
        label = "Lagoon",
        colors = listOf(Color(0xFF064E3B), Color(0xFF0D9488), Color(0xFF0284C7))
    ),
    GOLDEN_MEADOW(
        id = "golden_meadow",
        label = "Meadow",
        colors = listOf(Color(0xFF713F12), Color(0xFFCA8A04), Color(0xFF65A30D))
    ),
    STARRY_NIGHT(
        id = "starry_night",
        label = "Starry Sky",
        colors = listOf(Color(0xFF090D24), Color(0xFF1E1B4B), Color(0xFF312E81))
    ),
    CORAL_REEF(
        id = "coral_reef",
        label = "Coral Sea",
        colors = listOf(Color(0xFF164E63), Color(0xFF0E7490), Color(0xFFFB7185))
    ),
    OCEAN(
        id = "ocean",
        label = "Deep Sea",
        colors = listOf(Color(0xFF0F2027), Color(0xFF203A43), Color(0xFF2C5364))
    ),
    AURORA(
        id = "aurora",
        label = "Aurora",
        colors = listOf(Color(0xFF0B3B3C), Color(0xFF136F63), Color(0xFF1D4E89))
    ),
    SUNSET(
        id = "sunset",
        label = "Sunset",
        colors = listOf(Color(0xFF3E1F47), Color(0xFF9E2A2B), Color(0xFFE09F3E))
    ),
    FOREST(
        id = "forest",
        label = "Forest",
        colors = listOf(Color(0xFF132A13), Color(0xFF31572C), Color(0xFF4F772D))
    ),
    MIDNIGHT(
        id = "midnight",
        label = "Midnight",
        colors = listOf(Color(0xFF090A0F), Color(0xFF1B2735), Color(0xFF27344D))
    ),
    ROSE(
        id = "rose",
        label = "Rose",
        colors = listOf(Color(0xFF4A154B), Color(0xFF8E24AA), Color(0xFFE57399))
    );

    companion object {
        val scenicEntries: List<ChatWallpaperTheme>
            get() = entries.filter { it.isScenic }

        val gradientEntries: List<ChatWallpaperTheme>
            get() = entries.filter { !it.isScenic }

        fun fromId(id: String?): ChatWallpaperTheme =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DEFAULT
    }
}

data class LocalChatWallpaper(
    val themeId: String = "",
    val photoPath: String = ""
)

object ChatWallpaperStore {
    private const val PREFS_NAME = "pipchat_local_wallpapers"
    private const val KEY_THEME_PREFIX = "wp_theme_"
    private const val MAX_SHARED_BASE64_CHARS = 240_000

    private fun localFile(context: Context, chatId: String): File {
        val safeId = chatId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(context.filesDir, "chat_wp_$safeId.jpg")
    }

    fun getLocalWallpaper(context: Context, chatId: String): LocalChatWallpaper {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val themeId = prefs.getString(KEY_THEME_PREFIX + chatId, "").orEmpty()
        val file = localFile(context, chatId)
        val photoPath = if (file.exists() && file.length() > 0L) file.absolutePath else ""
        return LocalChatWallpaper(themeId = themeId, photoPath = photoPath)
    }

    fun setLocalTheme(context: Context, chatId: String, themeId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_PREFIX + chatId, themeId)
            .apply()
        // Picking a gradient theme clears the local photo override so the theme is visible immediately.
        runCatching { localFile(context, chatId).delete() }
    }

    fun clearLocalWallpaper(context: Context, chatId: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_THEME_PREFIX + chatId)
            .apply()
        runCatching { localFile(context, chatId).delete() }
    }

    suspend fun saveLocalPhotoFromUri(
        context: Context,
        chatId: String,
        uri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeScaledBitmap(context, uri, maxDimension = 1280)
                ?: error("Could not read selected image")
            val dest = localFile(context, chatId)
            FileOutputStream(dest).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
            bitmap.recycle()
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_THEME_PREFIX + chatId)
                .apply()
            dest.absolutePath
        }
    }

    suspend fun encodeSharedPhotoBase64(
        context: Context,
        uri: Uri
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = decodeScaledBitmap(context, uri, maxDimension = 760)
                ?: error("Could not read selected image")
            try {
                var quality = 68
                var encoded = ""
                while (quality >= 24) {
                    val out = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    if (encoded.length <= MAX_SHARED_BASE64_CHARS) {
                        break
                    }
                    quality -= 12
                }
                if (encoded.length > MAX_SHARED_BASE64_CHARS) {
                    error("Image is too large to share as wallpaper")
                }
                encoded
            } finally {
                bitmap.recycle()
            }
        }
    }

    private val bitmapCache = object : android.util.LruCache<String, Bitmap>(6) {}

    fun decodeBase64Bitmap(base64: String): Bitmap? {
        if (base64.isBlank()) return null
        val cacheKey = "b64_${base64.hashCode()}_${base64.length}"
        bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }
        return runCatching {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, 1280)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.also {
                bitmapCache.put(cacheKey, it)
            }
        }.getOrNull()
    }

    fun loadLocalBitmap(path: String): Bitmap? {
        if (path.isBlank()) return null
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) return null
        val cacheKey = "file_${path}_${file.lastModified()}"
        bitmapCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return it }
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight, 1280)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(path, opts)?.also {
                bitmapCache.put(cacheKey, it)
            }
        }.getOrNull()
    }

    private fun computeSampleSize(rawW: Int, rawH: Int, maxDim: Int): Int {
        var sample = 1
        val maxSide = maxOf(rawW, rawH)
        if (maxSide <= 0) return 1
        while (maxSide / sample > maxDim) {
            sample *= 2
        }
        return sample
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDimension: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sampleSize = 1
        while (rawW / sampleSize > maxDimension * 2 || rawH / sampleSize > maxDimension * 2) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val sampled = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val maxSide = maxOf(sampled.width, sampled.height)
        if (maxSide <= maxDimension) return sampled

        val scale = maxDimension.toFloat() / maxSide.toFloat()
        val targetW = (sampled.width * scale).toInt().coerceAtLeast(1)
        val targetH = (sampled.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(sampled, targetW, targetH, true)
        if (scaled !== sampled) sampled.recycle()
        return scaled
    }
}
