package com.example.captiongenerator

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class CaptionEntry(
    val original: String,
    val translated: String,
    val isPartial: Boolean = false
)

data class UiState(
    val isListening: Boolean = false,
    val captions: List<CaptionEntry> = emptyList(),
    val partialCaption: CaptionEntry? = null,
    val sourceLang: TranslationManager.SupportedLanguage = TranslationManager.LANGUAGES[1], // English
    val targetLang: TranslationManager.SupportedLanguage = TranslationManager.LANGUAGES[0], // Tamil
    val modelDownloading: Boolean = false,
    val modelLoaded: Boolean = false,
    val error: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val translationManager = TranslationManager()

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState

    private var voskManager: VoskManager? = null

    // Debounce job for partial translation — avoids flooding ML Kit
    private var partialTranslateJob: Job? = null
    private var lastPartialText: String = ""

    init {
        initVosk()
    }

    private fun initVosk() {
        voskManager = VoskManager(
            context = getApplication(),
            partialCallback = { partial ->
                // Show original partial immediately
                _uiState.value = _uiState.value.copy(
                    partialCaption = CaptionEntry(partial, _uiState.value.partialCaption?.translated ?: "", isPartial = true),
                    modelLoaded = voskManager?.isModelLoaded() == true
                )

                // Debounced translation of partial results (every 300ms)
                if (partial != lastPartialText) {
                    lastPartialText = partial
                    partialTranslateJob?.cancel()
                    partialTranslateJob = viewModelScope.launch {
                        delay(300) // Wait 300ms for more text before translating
                        val currentState = _uiState.value
                        val translated = translationManager.translate(
                            partial, currentState.sourceLang.mlKitCode, currentState.targetLang.mlKitCode
                        ) ?: partial
                        // Only update if we're still showing this partial (not replaced by a final)
                        val current = _uiState.value
                        if (current.partialCaption?.isPartial == true) {
                            _uiState.value = current.copy(
                                partialCaption = CaptionEntry(current.partialCaption.original, translated, isPartial = true)
                            )
                        }
                    }
                }
            },
            finalCallback = { final ->
                Log.d("MainViewModel", "Final result: '$final'")
                partialTranslateJob?.cancel() // Cancel any pending partial translation
                lastPartialText = ""

                viewModelScope.launch {
                    val currentState = _uiState.value
                    val translated = translationManager.translate(
                        final, currentState.sourceLang.mlKitCode, currentState.targetLang.mlKitCode
                    ) ?: final
                    Log.d("MainViewModel", "Translated: '$translated'")
                    _uiState.value = _uiState.value.copy(
                        captions = _uiState.value.captions + CaptionEntry(final, translated),
                        partialCaption = null
                    )
                }
            },
            errorCallback = { msg ->
                Log.e("MainViewModel", "Error: $msg")
                _uiState.value = _uiState.value.copy(error = msg)
            },
            listeningStateCallback = { listening ->
                _uiState.value = _uiState.value.copy(isListening = listening)
            }
        )
        voskManager?.initModel()
    }

    fun startListening() {
        voskManager?.startListening()
    }

    fun stopListening() {
        voskManager?.stopListening()
        partialTranslateJob?.cancel()
        _uiState.value = _uiState.value.copy(isListening = false, partialCaption = null)
    }

    fun setSourceLanguage(lang: TranslationManager.SupportedLanguage) {
        val wasListening = _uiState.value.isListening
        if (wasListening) stopListening()
        _uiState.value = _uiState.value.copy(sourceLang = lang)
        if (wasListening) startListening()
    }

    fun setTargetLanguage(lang: TranslationManager.SupportedLanguage) {
        _uiState.value = _uiState.value.copy(targetLang = lang)
    }

    fun clearCaptions() {
        _uiState.value = _uiState.value.copy(captions = emptyList(), partialCaption = null)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    override fun onCleared() {
        super.onCleared()
        partialTranslateJob?.cancel()
        voskManager?.release()
        translationManager.cleanup()
    }
}