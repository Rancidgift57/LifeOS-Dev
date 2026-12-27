package com.lifeos.dev.integrations.wake

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.sqlite.SQLiteException
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import com.lifeos.dev.feature.assistant.Command
import com.lifeos.dev.feature.assistant.CommandExecutor
import com.lifeos.dev.feature.assistant.parseCommand
import com.lifeos.dev.integrations.music.musicSearchUrl
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

private const val CHANNEL = "wake"
private const val STOP = "com.lifeos.dev.STOP_WAKE"

/** Offline wake word and command recognition. No audio is stored or sent anywhere. */
class WakeWordService : Service(), RecognitionListener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())
    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var speech: SpeechService? = null
    private var voice: TextToSpeech? = null
    private var awake = false
    private var alive = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP || intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (voice != null) return START_NOT_STICKY // already running
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Wake word", NotificationManager.IMPORTANCE_LOW)
        )
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(7, notification("Starting…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(7, notification("Starting…"))
        }
        voice = TextToSpeech(this) { }.apply {
            setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) { handler.post { resume(id) } }
                @Deprecated("Required by the platform class")
                override fun onError(id: String?) { handler.post { resume(id) } }
            })
        }
        StorageService.unpack(this, "model-en-us", "vosk",
            { loaded: Model -> if (alive) { model = loaded; listen(false) } else loaded.close() },
            { _: IOException -> fail("Speech model is missing from the app.") })
        return START_NOT_STICKY
    }

    private fun notification(text: String): Notification {
        val stop = PendingIntent.getService(
            this, 0, Intent(this, WakeWordService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("LifeOS microphone is on")
            .setContentText(text)
            .setOngoing(true)
            .addAction(0, "Stop", stop)
            .build()
    }

    private fun show(text: String) {
        state.value = text
        getSystemService(NotificationManager::class.java).notify(7, notification(text))
    }

    private fun release() {
        speech?.stop()
        speech?.shutdown()
        speech = null
        recognizer?.close()
        recognizer = null
    }

    /** Only one recognizer runs at a time. */
    private fun listen(command: Boolean) {
        release()
        awake = command
        val current = model ?: return
        try {
            val next = if (command) Recognizer(current, 16_000f)
            else Recognizer(current, 16_000f, """["hey life", "[unk]"]""")
            recognizer = next
            speech = SpeechService(next, 16_000f).also {
                if (command) it.startListening(this, 8_000) else it.startListening(this)
            }
            show(if (command) "Listening for your command" else "Say “Hey LifeOS”")
        } catch (e: IOException) {
            fail("The microphone is unavailable.")
        }
    }

    override fun onResult(hypothesis: String) {
        val text = JSONObject(hypothesis).optString("text").trim()
        if (!awake) {
            if ("hey life" in text) say("Yes?", "wake")
        } else if (text.isNotEmpty()) {
            run(spokenNumbers(text))
        }
    }

    private fun run(text: String) {
        release()
        show("Working on: $text")
        scope.launch {
            val reply = try {
                val command = parseCommand(text)
                // Android blocks a background service from opening another app
                when (command) {
                    is Command.PlayMusic -> offerMusic(command.query)
                    is Command.SearchMusic -> offerMusic(command.query)
                    else -> CommandExecutor(applicationContext).execute(command, text)
                }
            } catch (e: SQLiteException) {
                "The database operation failed."
            } catch (e: SecurityException) {
                "A permission is missing."
            }
            say(reply.take(300), if (CommandExecutor.awaitingAnswer) "wake" else "reply")
        }
    }

    private fun offerMusic(query: String): String {
        val open = PendingIntent.getActivity(
            this, 1, Intent(Intent.ACTION_VIEW, Uri.parse(musicSearchUrl(query))),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        getSystemService(NotificationManager::class.java).notify(
            8,
            NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("Tap to open music: $query")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        )
        return "Tap the notification to open the music."
    }

    /** The microphone stops while speaking so the app does not hear itself. */
    private fun say(text: String, id: String) {
        release()
        show(text)
        if (voice?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) resume(id)
    }

    private fun resume(id: String?) {
        if (alive) listen(command = id == "wake")
    }

    override fun onTimeout() = listen(false)
    override fun onPartialResult(hypothesis: String) = Unit
    override fun onFinalResult(hypothesis: String) = Unit
    override fun onError(exception: Exception) = fail("Recognition failed.")

    private fun fail(message: String) {
        release()
        state.value = message
        stopSelf()
    }

    override fun onDestroy() {
        alive = false
        release()
        model?.close()
        voice?.shutdown()
        scope.cancel()
        if (state.value.startsWith("Say") || state.value.startsWith("Listening")) state.value = "Off"
        super.onDestroy()
    }

    companion object {
        private val state = MutableStateFlow("Off")
        val status = state.asStateFlow()
    }
}
