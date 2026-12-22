package com.example.ai

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentifier
import com.google.mlkit.nl.translate.TranslateLanguage as MlKitLang
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val TAG = "OnDeviceMlKitTranslator"
private const val MODEL_DOWNLOAD_TIMEOUT_MS = 20_000L

/**
 * Real, on-device Google ML Kit translator requiring zero API keys and zero App Check tokens.
 * Ensures fast, reliable translation on any installed/reinstalled APK or offline device
 * whenever cloud Firebase AI Logic is unavailable or App Check attestation is rejected.
 */
object OnDeviceMlKitTranslator {
    private val translators = ConcurrentHashMap<String, Translator>()
    private val languageIdentifier: LanguageIdentifier by lazy {
        LanguageIdentification.getClient()
    }

    private fun toMlKitCode(rawCode: String): String? {
        val base = rawCode.trim().lowercase().substringBefore('-').substringBefore('_')
        return MlKitLang.fromLanguageTag(base)
    }

    private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }
        addOnFailureListener { err ->
            if (cont.isActive) cont.resumeWithException(err)
        }
        addOnCanceledListener {
            cont.cancel()
        }
    }

    private suspend fun detectSourceCode(text: String, targetCode: String): String {
        // Fast Unicode script heuristic for Bengali, Arabic, Devanagari (Hindi), CJK
        val hasBengali = text.any { it in '\u0980'..'\u09FF' }
        if (hasBengali) return MlKitLang.BENGALI
        val hasArabic = text.any { it in '\u0600'..'\u06FF' }
        if (hasArabic) return MlKitLang.ARABIC
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        if (hasDevanagari) return MlKitLang.HINDI
        val hasCyrillic = text.any { it in '\u0400'..'\u04FF' }
        if (hasCyrillic) return MlKitLang.RUSSIAN
        val hasChinese = text.any { it in '\u4E00'..'\u9FFF' }
        if (hasChinese) return MlKitLang.CHINESE
        val hasJapanese = text.any { it in '\u3040'..'\u30FF' }
        if (hasJapanese) return MlKitLang.JAPANESE
        val hasKorean = text.any { it in '\uAC00'..'\uD7AF' }
        if (hasKorean) return MlKitLang.KOREAN

        return try {
            val tag = languageIdentifier.identifyLanguage(text).awaitResult()
            val detected = if (tag == "und") null else toMlKitCode(tag)
            when {
                detected != null && detected != targetCode -> detected
                // If Latin-only text is being translated INTO Bengali/Hindi/Arabic/Urdu, assume English source.
                targetCode in setOf(MlKitLang.BENGALI, MlKitLang.HINDI, MlKitLang.ARABIC, MlKitLang.URDU) -> MlKitLang.ENGLISH
                targetCode == MlKitLang.ENGLISH -> MlKitLang.BENGALI
                else -> detected ?: MlKitLang.ENGLISH
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Language identification fallback", t)
            if (targetCode == MlKitLang.ENGLISH) MlKitLang.BENGALI else MlKitLang.ENGLISH
        }
    }

    private fun getOrCreateTranslator(sourceCode: String, targetCode: String): Translator {
        val key = "$sourceCode->$targetCode"
        return translators.getOrPut(key) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceCode)
                .setTargetLanguage(targetCode)
                .build()
            Translation.getClient(options)
        }
    }

    suspend fun translate(
        text: String,
        targetLangCode: String,
        sourceLangCode: String? = null
    ): Result<String> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Empty message"))
        }
        val targetMl = toMlKitCode(targetLangCode)
            ?: return Result.failure(IllegalStateException("Unsupported target language"))

        return try {
            val sourceMl = if (!sourceLangCode.isNullOrBlank()) {
                toMlKitCode(sourceLangCode) ?: detectSourceCode(cleaned, targetMl)
            } else {
                detectSourceCode(cleaned, targetMl)
            }
            if (sourceMl == targetMl) {
                return Result.success(cleaned)
            }

            val translator = getOrCreateTranslator(sourceMl, targetMl)
            val conditions = DownloadConditions.Builder().build()
            withTimeout(MODEL_DOWNLOAD_TIMEOUT_MS) {
                translator.downloadModelIfNeeded(conditions).awaitResult()
            }
            val translated = translator.translate(cleaned).awaitResult().trim()
            if (translated.isBlank()) {
                Result.failure(IllegalStateException("Translation returned empty text"))
            } else {
                Result.success(translated)
            }
        } catch (t: Throwable) {
            Log.e(TAG, "On-device ML Kit translation failed", t)
            Result.failure(
                IllegalStateException(
                    "Unable to translate right now. Check internet for the first language pack download.",
                    t
                )
            )
        }
    }
}
