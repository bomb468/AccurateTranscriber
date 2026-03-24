package com.example.accuratetranscriber

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import java.util.Locale

class SpeechRecognizerManager(private val context: Context) {

    private val speechRecognizer: SpeechRecognizer = SpeechRecognizer.createSpeechRecognizer(context)
    private val mainHandler = Handler(Looper.getMainLooper())
    
    private val _isListening = mutableStateOf(false)
    val isListening: State<Boolean> = _isListening

    private val _isStarting = mutableStateOf(false)
    val isStarting: State<Boolean> = _isStarting

    // This represents the overall "ON" state of the transcriber
    private val _isActive = mutableStateOf(false)
    val isActive: State<Boolean> = _isActive

    private val _latestResult = mutableStateOf<TranscriptionResult?>(null)
    val latestResult: State<TranscriptionResult?> = _latestResult

    private val _partialText = mutableStateOf("")
    val partialText: State<String> = _partialText

    private var recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isStarting.value = false
            _isListening.value = true
        }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {
            _isListening.value = false
        }
        override fun onError(error: Int) {
            _isListening.value = false
            _isStarting.value = false
            Log.d("SpeechManager", "Error: $error")
            
            // If the user hasn't tapped "Stop", restart automatically after a pause or error
            if (_isActive.value) {
                restartListening()
            }
        }

        override fun onResults(results: Bundle?) {
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (!matches.isNullOrEmpty()) {
                _latestResult.value = TranscriptionResult(matches[0])
                _partialText.value = ""
            }
            _isListening.value = false
            
            // Continue listening if the mode is still active
            if (_isActive.value) {
                restartListening()
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (!matches.isNullOrEmpty()) {
                _partialText.value = matches[0]
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    init {
        speechRecognizer.setRecognitionListener(recognitionListener)
    }

    fun toggleListening() {
        if (_isActive.value) {
            stopListening()
        } else {
            startListening()
        }
    }

    private fun startListening() {
        _isActive.value = true
        _latestResult.value = null
        _partialText.value = ""
        startListeningInternal()
    }

    private fun startListeningInternal() {
        speechRecognizer.cancel()
        _isStarting.value = true
        
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try {
            speechRecognizer.startListening(intent)
        } catch (e: Exception) {
            _isStarting.value = false
            if (_isActive.value) restartListening()
        }
    }

    private fun restartListening() {
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.postDelayed({
            if (_isActive.value) {
                startListeningInternal()
            }
        }, 100) 
    }

    fun stopListening() {
        _isActive.value = false
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer.stopListening()
        speechRecognizer.cancel()
        _isListening.value = false
        _isStarting.value = false
    }
    
    fun destroy() {
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer.destroy()
    }
}
