package com.tacticalvision.overlay

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat

/**
 * Lightweight Turkish speech input for the live companion.
 * Recognition is provided by the Android speech service; no audio is stored by this class.
 */
class VoiceInputController(
    context: Context,
    private val onText: (String) -> Unit,
    private val onState: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null
    @Volatile private var listening = false

    fun start() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            android.os.Handler(Looper.getMainLooper()).post { start() }
            return
        }
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            onState("Mikrofon izni gerekli")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onState("Bu cihazda konuşma tanıma kullanılamıyor")
            return
        }
        runCatching {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).also { speech ->
                    speech.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) { listening = true; onState("Dinliyorum…") }
                        override fun onBeginningOfSpeech() { onState("Konuşmanı algılıyorum…") }
                        override fun onRmsChanged(rmsdB: Float) = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() { listening = false; onState("Yorumlanıyor…") }
                        override fun onError(error: Int) {
                            listening = false
                            onState(when (error) {
                                SpeechRecognizer.ERROR_NO_MATCH -> "Ses anlaşılmadı"
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Konuşma algılanmadı"
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mikrofon izni gerekli"
                                else -> "Ses tanıma hatası ($error)"
                            })
                        }
                        override fun onResults(results: Bundle?) {
                            listening = false
                            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                            if (text.isNotBlank()) onText(text) else onState("Ses anlaşılmadı")
                        }
                        override fun onPartialResults(partialResults: Bundle?) = Unit
                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    })
                }
            }
            if (listening) recognizer?.cancel()
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            }
            recognizer?.startListening(intent)
        }.onFailure { onState("Mikrofon başlatılamadı: ${it.javaClass.simpleName}") }
    }

    fun stop() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            android.os.Handler(Looper.getMainLooper()).post { stop() }
            return
        }
        listening = false
        runCatching { recognizer?.cancel() }
        onState("Dinleme kapalı")
    }

    fun destroy() {
        stop()
        runCatching { recognizer?.destroy() }
        recognizer = null
    }
}
