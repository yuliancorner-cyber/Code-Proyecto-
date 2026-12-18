package com.jarvis.app.capture

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Dictado: convierte lo que dices en texto con el reconocimiento de voz de
 * Android (normalmente el de Google). Es gratis. Funciona sin internet si el
 * paquete de idioma esta descargado en el celular; si no, usa el de Google
 * por internet.
 *
 * Hay que llamar a todo desde el hilo principal, y a [destroy] al terminar.
 */
class Dictation(
    context: Context,
    private val onListening: (Boolean) -> Unit,
    private val onPartial: (String) -> Unit,
    private val onResult: (String) -> Unit,
    private val onError: (String) -> Unit,
    /** Volumen de tu voz mientras hablas, de 0 a 1 (para animar la pantalla). */
    private val onLevel: (Float) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private var recognizer: SpeechRecognizer? = null

    /** ¿Hay algun servicio de reconocimiento de voz en el celular? */
    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun start(language: String) {
        if (!isAvailable()) {
            onError("Voice recognition isn't available on this phone. Install or update the Google app.")
            return
        }
        stopAndRelease()
        val r = SpeechRecognizer.createSpeechRecognizer(appContext)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = onListening(true)
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = onLevel(OrbMath.micLevel(rmsdB))
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                onLevel(0f)
                onListening(false)
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onPartialResults(partialResults: Bundle?) {
                best(partialResults)?.let(onPartial)
            }

            override fun onResults(results: Bundle?) {
                onListening(false)
                val text = best(results)
                if (text.isNullOrBlank()) onError(NOT_HEARD) else onResult(text)
            }

            override fun onError(error: Int) {
                onListening(false)
                onError(message(error))
            }
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
        r.startListening(intent)
    }

    /** Deja de escuchar y entrega lo que se oyo hasta ahora. */
    fun stop() {
        recognizer?.stopListening()
    }

    fun destroy() = stopAndRelease()

    private fun stopAndRelease() {
        recognizer?.let {
            try {
                it.cancel()
                it.destroy()
            } catch (e: Exception) {
                // Ya estaba cerrado.
            }
        }
        recognizer = null
    }

    private fun best(bundle: Bundle?): String? =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()

    companion object {
        const val NOT_HEARD = "I didn't catch that. Please try again."

        fun message(error: Int): String = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> NOT_HEARD
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "JARVIS needs microphone permission to hear you."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED ->
                "Voice recognition needs internet right now. Check your connection, or download the offline language pack."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                "That voice language isn't available on this phone. Change it in Settings › Quick capture."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The microphone is busy. Try again in a moment."
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "Too many voice requests. Wait a moment and try again."
            else -> "Voice recognition failed. Try again."
        }
    }
}
