package com.example.captiongenerator


import android.util.Log
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * TranslationManager — Wraps ML Kit Translation as suspending functions.
 * Translation happens fully ON-DEVICE. No API key needed.
 * First run downloads the language model (~30MB) once.
 */
class TranslationManager {

    // Cache translators so we don't recreate them constantly
    private val translatorCache = mutableMapOf<String, com.google.mlkit.nl.translate.Translator>()
    private var isModelReady = false

    data class SupportedLanguage(
        val displayName: String,
        val mlKitCode: String,  // ML Kit TranslateLanguage constant
        val bcp47: String       // For SpeechRecognizer
    )

    companion object {
        val LANGUAGES = listOf(
            SupportedLanguage("Tamil", TranslateLanguage.TAMIL, "ta-IN"),
            SupportedLanguage("English", TranslateLanguage.ENGLISH, "en-US"),
            SupportedLanguage("Hindi", TranslateLanguage.HINDI, "hi-IN"),
            SupportedLanguage("Telugu", TranslateLanguage.TELUGU, "te-IN"),
            SupportedLanguage("Kannada", TranslateLanguage.KANNADA, "kn-IN"),
            SupportedLanguage("Malayalam", TranslateLanguage.MALAY, "ml-IN"),
            SupportedLanguage("French", TranslateLanguage.FRENCH, "fr-FR"),
            SupportedLanguage("German", TranslateLanguage.GERMAN, "de-DE"),
            SupportedLanguage("Spanish", TranslateLanguage.SPANISH, "es-ES"),
            SupportedLanguage("Japanese", TranslateLanguage.JAPANESE, "ja-JP"),
            SupportedLanguage("Chinese", TranslateLanguage.CHINESE, "zh-CN"),
            SupportedLanguage("Arabic", TranslateLanguage.ARABIC, "ar-SA"),
        )
    }

    /**
     * Downloads translation model if needed, then translates text.
     * @param text Input text
     * @param sourceCode ML Kit language code (e.g. TranslateLanguage.TAMIL)
     * @param targetCode ML Kit language code (e.g. TranslateLanguage.ENGLISH)
     * @return Translated string or null on failure
     */
    suspend fun translate(
        text: String,
        sourceCode: String,
        targetCode: String
    ): String? {
        if (sourceCode == targetCode) return text

        val key = "$sourceCode→$targetCode"
        val translator = translatorCache.getOrPut(key) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceCode)
                .setTargetLanguage(targetCode)
                .build()
            Translation.getClient(options)
        }

        // Download model on Wi-Fi or mobile data
        val conditions = DownloadConditions.Builder().build()

        return suspendCancellableCoroutine { cont ->
            translator.downloadModelIfNeeded(conditions)
                .addOnSuccessListener {
                    translator.translate(text)
                        .addOnSuccessListener { translated ->
                            cont.resume(translated)
                        }
                        .addOnFailureListener { e ->
                            Log.e("TranslationManager", "Translation failed", e)
                            cont.resume(null)
                        }
                }
                .addOnFailureListener { e ->
                    Log.e("TranslationManager", "Model download failed", e)
                    cont.resume(null)
                }
        }
    }

    fun cleanup() {
        translatorCache.values.forEach { it.close() }
        translatorCache.clear()
    }
}