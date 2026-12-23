package com.example.settings

import android.content.Context
import android.content.res.Configuration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private val Context.pipSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "pipchat_settings"
)

enum class AppLanguage(val code: String, val nativeName: String) {
    BN("bn", "বাংলা"),
    EN("en", "English"),
    HI("hi", "हिन्दी"),
    AR("ar", "العربية");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

enum class AppFontSize(val raw: String, val scale: Float) {
    SMALL("small", 0.90f),
    NORMAL("normal", 1.0f),
    LARGE("large", 1.15f);

    companion object {
        fun fromRaw(raw: String?): AppFontSize =
            entries.firstOrNull { it.raw == raw } ?: NORMAL
    }
}

enum class VideoCallResolution(
    val raw: String,
    val label: String,
    val maxWidth: Int,
    val maxHeight: Int,
    val maxFps: Int,
    val maxBitrateBps: Int,
    val minBitrateBps: Int,
    val relayMaxDimension: Int,
    val relayQuality: Int,
    val relayIntervalMs: Long,
    val scaleResolutionDownBy: Double
) {
    AUTO(
        raw = "auto",
        label = "Auto",
        maxWidth = 1280,
        maxHeight = 720,
        maxFps = 30,
        maxBitrateBps = 1_500_000,
        minBitrateBps = 250_000,
        relayMaxDimension = 360,
        relayQuality = 46,
        relayIntervalMs = 260L,
        scaleResolutionDownBy = 1.0
    ),
    P144(
        raw = "144p",
        label = "144p",
        maxWidth = 256,
        maxHeight = 144,
        maxFps = 15,
        maxBitrateBps = 120_000,
        minBitrateBps = 40_000,
        relayMaxDimension = 144,
        relayQuality = 28,
        relayIntervalMs = 420L,
        scaleResolutionDownBy = 4.0
    ),
    P240(
        raw = "240p",
        label = "240p",
        maxWidth = 426,
        maxHeight = 240,
        maxFps = 20,
        maxBitrateBps = 260_000,
        minBitrateBps = 80_000,
        relayMaxDimension = 240,
        relayQuality = 34,
        relayIntervalMs = 360L,
        scaleResolutionDownBy = 3.0
    ),
    SD_360P(
        raw = "360p",
        label = "360p",
        maxWidth = 640,
        maxHeight = 360,
        maxFps = 24,
        maxBitrateBps = 550_000,
        minBitrateBps = 150_000,
        relayMaxDimension = 320,
        relayQuality = 40,
        relayIntervalMs = 310L,
        scaleResolutionDownBy = 2.0
    ),
    P480(
        raw = "480p",
        label = "480p",
        maxWidth = 854,
        maxHeight = 480,
        maxFps = 24,
        maxBitrateBps = 900_000,
        minBitrateBps = 250_000,
        relayMaxDimension = 400,
        relayQuality = 46,
        relayIntervalMs = 280L,
        scaleResolutionDownBy = 1.5
    ),
    HD_720P(
        raw = "720p",
        label = "720p HD",
        maxWidth = 1280,
        maxHeight = 720,
        maxFps = 30,
        maxBitrateBps = 1_800_000,
        minBitrateBps = 450_000,
        relayMaxDimension = 460,
        relayQuality = 52,
        relayIntervalMs = 260L,
        scaleResolutionDownBy = 1.0
    ),
    HD_1080P(
        raw = "1080p",
        label = "1080p Full HD",
        maxWidth = 1920,
        maxHeight = 1080,
        maxFps = 30,
        maxBitrateBps = 3_200_000,
        minBitrateBps = 800_000,
        relayMaxDimension = 520,
        relayQuality = 58,
        relayIntervalMs = 250L,
        scaleResolutionDownBy = 1.0
    ),
    QHD_1440P(
        raw = "1440p",
        label = "1440p 2K",
        maxWidth = 2560,
        maxHeight = 1440,
        maxFps = 30,
        maxBitrateBps = 5_500_000,
        minBitrateBps = 1_200_000,
        relayMaxDimension = 600,
        relayQuality = 64,
        relayIntervalMs = 240L,
        scaleResolutionDownBy = 1.0
    ),
    UHD_4K(
        raw = "2160p",
        label = "2160p 4K",
        maxWidth = 3840,
        maxHeight = 2160,
        maxFps = 30,
        maxBitrateBps = 9_500_000,
        minBitrateBps = 2_000_000,
        relayMaxDimension = 640,
        relayQuality = 70,
        relayIntervalMs = 240L,
        scaleResolutionDownBy = 1.0
    );

    companion object {
        fun fromRaw(raw: String?): VideoCallResolution =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

enum class TranslateLanguage(
    val code: String,
    val bcp47: String,
    val englishName: String,
    val nativeLabel: String
) {
    BN("bn", "bn-BD", "Bengali", "বাংলা"),
    EN("en", "en-US", "English", "English"),
    HI("hi", "hi-IN", "Hindi", "हिन्दी"),
    AR("ar", "ar-SA", "Arabic", "العربية");

    companion object {
        fun fromCode(code: String?): TranslateLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: BN
    }
}

enum class ChatTranslateLanguage(
    val code: String,
    val shortLabel: String,
    val englishName: String,
    val nativeLabel: String
) {
    BN("bn", "BN", "Bengali", "বাংলা"),
    EN("en", "EN", "English", "English"),
    HI("hi", "HI", "Hindi", "हिन्दी"),
    AR("ar", "AR", "Arabic", "العربية"),
    UR("ur", "UR", "Urdu", "اردو"),
    ES("es", "ES", "Spanish", "Español"),
    FR("fr", "FR", "French", "Français"),
    DE("de", "DE", "German", "Deutsch"),
    PT("pt", "PT", "Portuguese", "Português"),
    RU("ru", "RU", "Russian", "Русский"),
    TR("tr", "TR", "Turkish", "Türkçe"),
    MS("ms", "MS", "Malay", "Bahasa Melayu"),
    ID("id", "ID", "Indonesian", "Bahasa Indonesia"),
    ZH("zh", "ZH", "Chinese (Simplified)", "中文"),
    JA("ja", "JA", "Japanese", "日本語"),
    KO("ko", "KO", "Korean", "한국어");

    companion object {
        fun fromCode(code: String?): ChatTranslateLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

enum class MediaUploadQuality(val raw: String, val label: String) {
    ORIGINAL("original", "Original Quality"),
    COMPRESSED("compressed", "Compressed (Data Saver)");

    companion object {
        fun fromRaw(raw: String?): MediaUploadQuality =
            entries.firstOrNull { it.raw.equals(raw, ignoreCase = true) } ?: ORIGINAL
    }
}

data class PipChatSettings(
    val language: AppLanguage = AppLanguage.EN,
    val fontSize: AppFontSize = AppFontSize.NORMAL,
    val notificationsEnabled: Boolean = true,
    val callAlertsEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val backgroundServiceEnabled: Boolean = false,
    val showOnlineStatus: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val typingIndicatorEnabled: Boolean = true,
    val enterToSend: Boolean = false,
    val autoDownloadMedia: Boolean = true,
    val defaultUploadQuality: MediaUploadQuality = MediaUploadQuality.ORIGINAL,
    val videoResolution: VideoCallResolution = VideoCallResolution.AUTO,
    val liveTranslateEnabled: Boolean = false,
    val translateSpeakLang: TranslateLanguage = TranslateLanguage.BN,
    val translateHearLang: TranslateLanguage = TranslateLanguage.EN,
    val aiChatTranslateEnabled: Boolean = false,
    val aiChatTargetLang: ChatTranslateLanguage = ChatTranslateLanguage.EN,
    val showOriginalWithTranslation: Boolean = true,
    val showCallDataUsage: Boolean = true
)

object AppSettingsStore {
    private const val PREFS_FAST = "pipchat_fast_locale_prefs"
    private const val KEY_FAST_LANG = "fast_lang"

    private val KEY_LANGUAGE = stringPreferencesKey("language")
    private val KEY_FONT_SIZE = stringPreferencesKey("font_size")
    private val KEY_NOTIFICATIONS = booleanPreferencesKey("notifications_enabled")
    private val KEY_CALL_ALERTS = booleanPreferencesKey("call_alerts_enabled")
    private val KEY_VIBRATION = booleanPreferencesKey("vibration_enabled")
    private val KEY_BG_SERVICE = booleanPreferencesKey("background_service_enabled")
    private val KEY_BG_NOTIF_MIGRATED_V2 = booleanPreferencesKey("bg_notif_default_off_v2")
    private val KEY_SHOW_ONLINE = booleanPreferencesKey("show_online_status")
    private val KEY_READ_RECEIPTS = booleanPreferencesKey("read_receipts_enabled")
    private val KEY_TYPING_INDICATOR = booleanPreferencesKey("typing_indicator_enabled")
    private val KEY_ENTER_TO_SEND = booleanPreferencesKey("enter_to_send")
    private val KEY_AUTO_DOWNLOAD = booleanPreferencesKey("auto_download_media")
    private val KEY_UPLOAD_QUALITY = stringPreferencesKey("default_upload_quality")
    private val KEY_VIDEO_RES = stringPreferencesKey("video_resolution")
    private val KEY_LIVE_TRANSLATE = booleanPreferencesKey("live_translate_enabled")
    private val KEY_TRANSLATE_SPEAK = stringPreferencesKey("translate_speak_lang")
    private val KEY_TRANSLATE_HEAR = stringPreferencesKey("translate_hear_lang")
    private val KEY_AI_CHAT_TRANSLATE = booleanPreferencesKey("ai_chat_translate_enabled")
    private val KEY_AI_CHAT_TARGET_LANG = stringPreferencesKey("ai_chat_target_lang")
    private val KEY_SHOW_ORIGINAL_TR = booleanPreferencesKey("show_original_with_translation")
    private val KEY_SHOW_CALL_DATA_USAGE = booleanPreferencesKey("show_call_data_usage")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _settings = MutableStateFlow(PipChatSettings())
    val settings: StateFlow<PipChatSettings> = _settings.asStateFlow()

    private val _settingsLoaded = MutableStateFlow(false)
    val settingsLoaded: StateFlow<Boolean> = _settingsLoaded.asStateFlow()

    @Volatile
    private var loaded = false

    fun peekLanguageSync(context: Context): AppLanguage {
        val code = context.getSharedPreferences(PREFS_FAST, Context.MODE_PRIVATE)
            .getString(KEY_FAST_LANG, null)
        return AppLanguage.fromCode(code)
    }

    fun load(context: Context) {
        val appContext = context.applicationContext
        val fastLang = peekLanguageSync(appContext)
        if (!loaded) {
            _settings.value = _settings.value.copy(language = fastLang)
        }
        scope.launch {
            val prefs = appContext.pipSettingsDataStore.data.first()
            val alreadyMigratedBg = prefs[KEY_BG_NOTIF_MIGRATED_V2] ?: false
            val resolvedBgEnabled = if (!alreadyMigratedBg) {
                // One-time migration: turn off persistent "PipVoice is active" bar notification by default
                appContext.pipSettingsDataStore.edit { p ->
                    p[KEY_BG_SERVICE] = false
                    p[KEY_BG_NOTIF_MIGRATED_V2] = true
                }
                false
            } else {
                prefs[KEY_BG_SERVICE] ?: false
            }
            val mapped = PipChatSettings(
                language = AppLanguage.fromCode(prefs[KEY_LANGUAGE] ?: fastLang.code),
                fontSize = AppFontSize.fromRaw(prefs[KEY_FONT_SIZE]),
                notificationsEnabled = prefs[KEY_NOTIFICATIONS] ?: true,
                callAlertsEnabled = prefs[KEY_CALL_ALERTS] ?: true,
                vibrationEnabled = prefs[KEY_VIBRATION] ?: true,
                backgroundServiceEnabled = resolvedBgEnabled,
                showOnlineStatus = prefs[KEY_SHOW_ONLINE] ?: true,
                readReceiptsEnabled = prefs[KEY_READ_RECEIPTS] ?: true,
                typingIndicatorEnabled = prefs[KEY_TYPING_INDICATOR] ?: true,
                enterToSend = prefs[KEY_ENTER_TO_SEND] ?: false,
                autoDownloadMedia = prefs[KEY_AUTO_DOWNLOAD] ?: true,
                defaultUploadQuality = MediaUploadQuality.fromRaw(prefs[KEY_UPLOAD_QUALITY]),
                videoResolution = VideoCallResolution.fromRaw(prefs[KEY_VIDEO_RES]),
                liveTranslateEnabled = prefs[KEY_LIVE_TRANSLATE] ?: false,
                translateSpeakLang = TranslateLanguage.fromCode(prefs[KEY_TRANSLATE_SPEAK] ?: TranslateLanguage.BN.code),
                translateHearLang = TranslateLanguage.fromCode(prefs[KEY_TRANSLATE_HEAR] ?: TranslateLanguage.EN.code),
                aiChatTranslateEnabled = prefs[KEY_AI_CHAT_TRANSLATE] ?: false,
                aiChatTargetLang = ChatTranslateLanguage.fromCode(prefs[KEY_AI_CHAT_TARGET_LANG] ?: ChatTranslateLanguage.EN.code),
                showOriginalWithTranslation = prefs[KEY_SHOW_ORIGINAL_TR] ?: true,
                showCallDataUsage = prefs[KEY_SHOW_CALL_DATA_USAGE] ?: true
            )
            // Keep fast locale pref synced so next attachBaseContext matches DataStore without recreate().
            appContext.getSharedPreferences(PREFS_FAST, Context.MODE_PRIVATE)
                .edit().putString(KEY_FAST_LANG, mapped.language.code).apply()
            _settings.value = mapped
            loaded = true
            _settingsLoaded.value = true
        }
    }

    fun update(context: Context, transform: (PipChatSettings) -> PipChatSettings) {
        val appContext = context.applicationContext
        val next = transform(_settings.value)
        _settings.value = next
        // Mirror language into SharedPreferences so attachBaseContext reads it synchronously
        appContext.getSharedPreferences(PREFS_FAST, Context.MODE_PRIVATE)
            .edit().putString(KEY_FAST_LANG, next.language.code).commit()
        scope.launch {
            appContext.pipSettingsDataStore.edit { prefs ->
                prefs[KEY_LANGUAGE] = next.language.code
                prefs[KEY_FONT_SIZE] = next.fontSize.raw
                prefs[KEY_NOTIFICATIONS] = next.notificationsEnabled
                prefs[KEY_CALL_ALERTS] = next.callAlertsEnabled
                prefs[KEY_VIBRATION] = next.vibrationEnabled
                prefs[KEY_BG_SERVICE] = next.backgroundServiceEnabled
                prefs[KEY_SHOW_ONLINE] = next.showOnlineStatus
                prefs[KEY_READ_RECEIPTS] = next.readReceiptsEnabled
                prefs[KEY_TYPING_INDICATOR] = next.typingIndicatorEnabled
                prefs[KEY_ENTER_TO_SEND] = next.enterToSend
                prefs[KEY_AUTO_DOWNLOAD] = next.autoDownloadMedia
                prefs[KEY_UPLOAD_QUALITY] = next.defaultUploadQuality.raw
                prefs[KEY_VIDEO_RES] = next.videoResolution.raw
                prefs[KEY_LIVE_TRANSLATE] = next.liveTranslateEnabled
                prefs[KEY_TRANSLATE_SPEAK] = next.translateSpeakLang.code
                prefs[KEY_TRANSLATE_HEAR] = next.translateHearLang.code
                prefs[KEY_AI_CHAT_TRANSLATE] = next.aiChatTranslateEnabled
                prefs[KEY_AI_CHAT_TARGET_LANG] = next.aiChatTargetLang.code
                prefs[KEY_SHOW_ORIGINAL_TR] = next.showOriginalWithTranslation
                prefs[KEY_SHOW_CALL_DATA_USAGE] = next.showCallDataUsage
            }
        }
    }

    fun createLocalizedContext(base: Context, language: AppLanguage): Context {
        val locale = Locale.forLanguageTag(language.code)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun computeCacheSizeBytes(context: Context): Long {
        fun dirSize(file: File?): Long {
            if (file == null || !file.exists()) return 0L
            if (file.isFile) return file.length()
            return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
        }
        return dirSize(context.cacheDir) + dirSize(context.externalCacheDir)
    }

    fun clearAppCache(context: Context): Long {
        fun clearDir(file: File?) {
            if (file == null || !file.exists()) return
            file.listFiles()?.forEach { child ->
                if (child.isDirectory) {
                    child.deleteRecursively()
                } else {
                    child.delete()
                }
            }
        }
        clearDir(context.cacheDir)
        clearDir(context.externalCacheDir)
        return computeCacheSizeBytes(context)
    }
}

/**
 * Per-chat translation language and auto-translate preference store (local SharedPreferences).
 */
object PerChatTranslateStore {
    private const val PREFS_NAME = "pipvoice_per_chat_translate"

    fun getLanguage(context: Context, chatId: String, fallback: ChatTranslateLanguage): ChatTranslateLanguage {
        if (chatId.isBlank()) return fallback
        val code = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("lang_$chatId", null)
        return if (code.isNullOrBlank()) fallback else ChatTranslateLanguage.fromCode(code)
    }

    fun setLanguage(context: Context, chatId: String, lang: ChatTranslateLanguage) {
        if (chatId.isBlank()) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("lang_$chatId", lang.code)
            .apply()
    }

    fun isAutoEnabled(context: Context, chatId: String, fallback: Boolean): Boolean {
        if (chatId.isBlank()) return fallback
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.contains("auto_$chatId")) {
            prefs.getBoolean("auto_$chatId", fallback)
        } else {
            fallback
        }
    }

    fun setAutoEnabled(context: Context, chatId: String, enabled: Boolean) {
        if (chatId.isBlank()) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("auto_$chatId", enabled)
            .apply()
    }
}
