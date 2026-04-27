package com.example.captiongenerator

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import java.util.Locale

/**
 * SpeechManager — Handles continuous speech recognition with auto-restart.
 *
 * Android's SpeechRecognizer stops after ~5-10s of silence OR ~60s total.
 * We fix this by:
 *   1. Restarting immediately when onEndOfSpeech / onError fires
 *   2. Keeping a "listening" flag so restart only happens when user wants it
 */
class SpeechManager(
    private val context: Context,
    private val sourceLanguage: String,       // BCP-47 tag e.g. "ta-IN", "en-US"
    private val onPartialResult: (String) -> Unit,
    private val onFinalResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    private val onListeningStateChanged: (Boolean) -> Unit
) {

    private var speechRecognizer: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var isListening = false
    private var isStopped = true   // user-initiated stop flag

    // Debounce restart to avoid rapid-fire loops
    private val restartRunnable = Runnable {
        if (isListening && !isStopped) {
            startRecognizing()
        }
    }

    fun startListening() {
        isStopped = false
        isListening = true
        onListeningStateChanged(true)
        setupRecognizer()
        startRecognizing()
    }

    fun stopListening() {
        isStopped = true
        isListening = false
        handler.removeCallbacks(restartRunnable)
        speechRecognizer?.stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
        onListeningStateChanged(false)
    }

    private fun setupRecognizer() {
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {

            override fun onReadyForSpeech(params: Bundle?) {
                Log.d("SpeechManager", "Ready for speech")
            }

            override fun onBeginningOfSpeech() {
                Log.d("SpeechManager", "Speech started")
            }

            override fun onRmsChanged(rmsdB: Float) {
                // Could animate mic icon here
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                Log.d("SpeechManager", "End of speech — scheduling restart")
                scheduleRestart()
            }

            override fun onError(error: Int) {
                val msg = errorMessage(error)
                Log.w("SpeechManager", "Error: $msg")

                // For non-fatal errors, silently restart
                when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> scheduleRestart()

                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                        handler.postDelayed({ setupRecognizer(); scheduleRestart() }, 1000)
                    }

                    SpeechRecognizer.ERROR_AUDIO,
                    SpeechRecognizer.ERROR_CLIENT -> {
                        setupRecognizer()
                        scheduleRestart()
                    }

                    else -> {
                        onError(msg)
                        scheduleRestart()
                    }
                }
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val text = matches?.firstOrNull() ?: return
                if (text.isNotBlank()) onFinalResult(text)
                // Restart immediately after getting a result
                scheduleRestart(delayMs = 100)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull() ?: return
                if (partial.isNotBlank()) onPartialResult(partial)
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    }

    private fun startRecognizing() {
        if (isStopped) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, sourceLanguage)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            // Longer silence detection
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 500L)
        }
        speechRecognizer?.startListening(intent)
    }

    private fun scheduleRestart(delayMs: Long = 300) {
        if (isStopped) return
        handler.removeCallbacks(restartRunnable)
        handler.postDelayed(restartRunnable, delayMs)
    }

    private fun errorMessage(error: Int) = when (error) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
        SpeechRecognizer.ERROR_CLIENT -> "Client side error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions"
        SpeechRecognizer.ERROR_NETWORK -> "Network error"
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
        SpeechRecognizer.ERROR_NO_MATCH -> "No match"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Recognizer busy"
        SpeechRecognizer.ERROR_SERVER -> "Server error"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input"
        else -> "Unknown error ($error)"
    }
}