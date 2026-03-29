package com.example.accuratetranscriber

import android.content.Context
import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService
import java.io.IOException

class SpeechRecognizerManager(private val context: Context) {

    companion object {
        private const val TAG = "SpeechManager"
        private const val MODEL_NAME = "vosk-model-small-en-in-0.4"
        private const val SAMPLE_RATE = 16000.0f
    }

    private var model: Model? = null
    private var speechService: SpeechService? = null

    private val _isActive = mutableStateOf(false)
    val isActive: State<Boolean> = _isActive

    private val _latestResult = mutableStateOf<TranscriptionResult?>(null)
    val latestResult: State<TranscriptionResult?> = _latestResult

    private val _partialText = mutableStateOf("")
    val partialText: State<String> = _partialText

    private val _isModelLoaded = mutableStateOf(false)
    val isModelLoaded: State<Boolean> = _isModelLoaded

    private val _error = mutableStateOf<String?>(null)
    val error: State<String?> = _error

    private val recognitionListener = object : RecognitionListener {
        override fun onResult(hypothesis: String) {
            val text = parseVoskResult(hypothesis, "text")
            if (text.isNotEmpty()) {
                _latestResult.value = TranscriptionResult(text)
                _partialText.value = ""
            }
        }

        override fun onPartialResult(hypothesis: String) {
            _partialText.value = parseVoskResult(hypothesis, "partial")
        }

        override fun onFinalResult(hypothesis: String) {
            val text = parseVoskResult(hypothesis, "text")
            if (text.isNotEmpty()) {
                _latestResult.value = TranscriptionResult(text)
                _partialText.value = ""
            }
            // In toggle mode, we don't automatically stop on final result
            // unless the user explicitly stops or an error occurs.
        }

        override fun onError(exception: Exception) {
            Log.e(TAG, "Vosk Error", exception)
            _error.value = exception.message
            _isActive.value = false
        }

        override fun onTimeout() {
            // Usually not used in continuous listening
        }
    }

    init {
        initModel()
    }

    private fun initModel() {
        _error.value = null
        StorageService.unpack(context, MODEL_NAME, "model",
            { model: Model ->
                this.model = model
                _isModelLoaded.value = true
            },
            { exception: IOException ->
                Log.e(TAG, "Failed to unpack model: $MODEL_NAME", exception)
                _error.value = "Failed to load offline model."
            })
    }

    private fun parseVoskResult(json: String, key: String): String {
        return try {
            JSONObject(json).optString(key, "")
        } catch (e: Exception) { "" }
    }

    fun startListening() {
        val currentModel = model ?: run {
            _error.value = "Model not ready"
            return
        }

        if (_isActive.value) return

        _isActive.value = true
        _latestResult.value = null
        _partialText.value = ""
        _error.value = null

        try {
            val recognizer = Recognizer(currentModel, SAMPLE_RATE)
            speechService = SpeechService(recognizer, SAMPLE_RATE)
            speechService?.startListening(recognitionListener)
        } catch (e: Exception) {
            Log.e(TAG, "Recognizer initialization failed", e)
            _error.value = "Mic initialization failed"
            _isActive.value = false
        }
    }

    fun stopListening() {
        if (!_isActive.value) return
        _isActive.value = false
        speechService?.stop()
        speechService = null
    }

    fun destroy() {
        speechService?.stop()
        speechService?.shutdown()
    }
}
