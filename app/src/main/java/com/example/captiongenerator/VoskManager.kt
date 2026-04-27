package com.example.captiongenerator

import android.content.Context
import android.util.Log
import kotlinx.coroutines.*
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.File

/**
 * VoskManager — Real-time speech recognition using Vosk.
 * 
 * Vosk gives INSTANT partial results as you speak — no waiting for chunks.
 * Much better for live captions than Whisper on mobile.
 */
class VoskManager(
    private val context: Context,
    private val partialCallback: (String) -> Unit,
    private val finalCallback: (String) -> Unit,
    private val errorCallback: (String) -> Unit,
    private val listeningStateCallback: (Boolean) -> Unit
) : RecognitionListener {

    private var model: Model? = null
    private var speechService: SpeechService? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /**
     * Initialize the Vosk model.
     * Looks for a model folder in internal storage.
     */
    fun initModel() {
        scope.launch {
            try {
                withContext(Dispatchers.Main) {
                    partialCallback("Loading speech model...")
                }

                val filesDir = context.filesDir
                val modelDir = findModelDir(filesDir)

                if (modelDir != null) {
                    Log.d(TAG, "Found existing model at: ${modelDir.absolutePath}")
                    model = Model(modelDir.absolutePath)
                    Log.d(TAG, "Model loaded successfully")
                    withContext(Dispatchers.Main) {
                        partialCallback("Model loaded! Press Listen to start.")
                    }
                } else {
                    Log.e(TAG, "No model directory found in: ${filesDir.absolutePath}")
                    withContext(Dispatchers.Main) {
                        errorCallback("No model found. Push via ADB to: ${filesDir.absolutePath}/model/")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Model init failed", e)
                withContext(Dispatchers.Main) {
                    errorCallback("Failed to load model: ${e.message}")
                }
            }
        }
    }

    /**
     * Find a Vosk model directory inside the given parent.
     * Searches up to 3 levels deep.
     */
    private fun findModelDir(parent: File): File? {
        if (!parent.exists()) return null
        return searchModelDir(parent, 0, 3)
    }

    private fun searchModelDir(dir: File, depth: Int, maxDepth: Int): File? {
        if (depth > maxDepth) return null
        if (isModelDir(dir)) return dir

        dir.listFiles()?.forEach { child ->
            if (child.isDirectory) {
                val found = searchModelDir(child, depth + 1, maxDepth)
                if (found != null) return found
            }
        }
        return null
    }

    private fun isModelDir(dir: File): Boolean {
        return File(dir, "am").exists() &&
                File(dir, "conf").exists()
    }

    fun startListening() {
        if (model == null) {
            errorCallback("Model not loaded yet. Please wait...")
            return
        }

        try {
            val recognizer = Recognizer(model, 16000.0f)
            
            speechService = SpeechService(recognizer, 16000.0f)
            speechService?.startListening(this)
            listeningStateCallback(true)
            Log.d(TAG, "Started listening")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start listening", e)
            errorCallback("Failed to start: ${e.message}")
        }
    }

    fun stopListening() {
        speechService?.stop()
        speechService = null
        listeningStateCallback(false)
        Log.d(TAG, "Stopped listening")
    }

    // --- RecognitionListener callbacks (from Vosk) ---

    override fun onPartialResult(hypothesis: String?) {
        if (hypothesis == null) return
        try {
            val json = JSONObject(hypothesis)
            val partial = json.optString("partial", "")
            if (partial.isNotEmpty()) {
                Log.d(TAG, "Partial: $partial")
                partialCallback(partial)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Partial parse error: ${e.message}")
        }
    }

    override fun onResult(hypothesis: String?) {
        if (hypothesis == null) return
        try {
            val json = JSONObject(hypothesis)
            val text = json.optString("text", "")
            if (text.isNotEmpty()) {
                Log.d(TAG, "Result: $text")
                finalCallback(text)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Result parse error: ${e.message}")
        }
    }

    override fun onFinalResult(hypothesis: String?) {
        if (hypothesis == null) return
        try {
            val json = JSONObject(hypothesis)
            val text = json.optString("text", "")
            if (text.isNotEmpty()) {
                Log.d(TAG, "FinalResult: $text")
                finalCallback(text)
            }
        } catch (e: Exception) {
            Log.w(TAG, "FinalResult parse error: ${e.message}")
        }
    }

    override fun onError(exception: Exception?) {
        Log.e(TAG, "Recognition error", exception)
        errorCallback("Recognition error: ${exception?.message}")
    }

    override fun onTimeout() {
        // Don't stop — just keep listening continuously
        Log.d(TAG, "Recognition timeout (continuing to listen)")
    }

    fun release() {
        stopListening()
        scope.cancel()
        model?.close()
        model = null
    }

    fun isModelLoaded(): Boolean = model != null

    companion object {
        private const val TAG = "VoskManager"
    }
}
