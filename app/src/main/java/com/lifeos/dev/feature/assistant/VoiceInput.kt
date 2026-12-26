package com.lifeos.dev.feature.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** Main thread only. In hands-free mode it restarts listening after each phrase. */
class VoiceInput(
    private val context: Context,
    private val onCommand: (String) -> Unit,
    private val onStatus: (status: String, handsFree: Boolean) -> Unit
) : RecognitionListener {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var handsFree = false
    private var awakeUntil = 0L
    private var failures = 0

    fun start(continuous: Boolean) {
        stop()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onStatus("No speech recognition service on this device.", false)
            return
        }
        handsFree = continuous
        failures = 0
        recognizer = SpeechRecognizer.createSpeechRecognizer(context).also { it.setRecognitionListener(this) }
        listen()
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        recognizer?.destroy()
        recognizer = null
        handsFree = false
        awakeUntil = 0
        onStatus("", false)
    }

    private fun listen() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        recognizer?.startListening(intent)
        onStatus(if (handsFree) "Say “Hey Life” and a command" else "Listening…", handsFree)
    }

    private fun restart() {
        handler.postDelayed({ listen() }, 700)
    }

    override fun onResults(results: Bundle) {
        failures = 0
        val heard = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
        if (!handsFree) {
            stop()
            onCommand(heard)
            return
        }
        val command = afterWakePhrase(heard)
        val now = System.currentTimeMillis()
        when {
            command == "" -> awakeUntil = now + 10_000
            command != null -> { awakeUntil = 0; onCommand(command) }
            now < awakeUntil -> { awakeUntil = 0; onCommand(heard) }
        }
        restart()
    }

    override fun onError(error: Int) {
        val silence = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
        if (!silence) failures++
        if (handsFree && failures < 4 && error != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            restart()
        } else {
            stop()
            onStatus(if (silence) "I heard nothing." else "Voice input failed (error $error).", false)
        }
    }

    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onPartialResults(partialResults: Bundle?) = Unit
    override fun onEvent(eventType: Int, params: Bundle?) = Unit
}
