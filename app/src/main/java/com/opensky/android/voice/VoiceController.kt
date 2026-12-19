package com.opensky.android.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class VoiceController(private val context: Context) {

    private val recognizer: SpeechRecognizer? = SpeechRecognizer.createSpeechRecognizer(context)
    private var isListening: Boolean = false
    private var onResult: ((String) -> Unit)? = null
    private var onError: ((String) -> Unit)? = null

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            isListening = false
            val msg = when (error) {
                SpeechRecognizer.ERROR_NETWORK -> "Network error"
                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                SpeechRecognizer.ERROR_SERVER -> "Server error"
                SpeechRecognizer.ERROR_NO_MATCH -> "No match"
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Speech timeout"
                else -> "Recognition error ($error)"
            }
            onError?.invoke(msg)
        }

        override fun onPartialResults(results: Bundle?) {
            firstResult(results)?.let { onResult?.invoke(it) }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onResults(results: Bundle?) {
            isListening = false
            firstResult(results)?.let { onResult?.invoke(it) }
        }

        private fun firstResult(results: Bundle?): String? {
            @Suppress("DEPRECATION")
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            return matches?.firstOrNull()
        }
    }

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(
        language: String = "en-US",
        onResult: (String) -> Unit,
        onError: (String) -> Unit,
    ): Boolean {
        if (isListening) return false
        val rec = recognizer ?: return false

        this.onResult = onResult
        this.onError = onError
        rec.setRecognitionListener(listener)

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        rec.startListening(intent)
        isListening = true
        return true
    }

    fun stopListening() {
        isListening = false
        recognizer?.stopListening()
        recognizer?.cancel()
    }

    fun cancel() {
        isListening = false
        recognizer?.cancel()
    }
}
