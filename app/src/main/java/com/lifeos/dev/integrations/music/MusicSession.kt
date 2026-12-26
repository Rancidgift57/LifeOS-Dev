package com.lifeos.dev.integrations.music

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.data.local.entity.MusicTrackEntity
import com.lifeos.dev.domain.usecase.ListeningTracker
import com.lifeos.dev.domain.usecase.Sample
import com.lifeos.dev.domain.usecase.nextScore
import com.lifeos.dev.domain.usecase.rewardFor
import com.lifeos.dev.domain.usecase.timeSlot
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Grants media session access and records listening while connected.
 * It reads no notifications.
 */
class MusicNotificationListener : NotificationListenerService() {
    private var scope: CoroutineScope? = null

    override fun onListenerConnected() {
        scope?.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { it.launch { record() } }
    }

    override fun onListenerDisconnected() {
        scope?.cancel()
    }

    override fun onDestroy() {
        scope?.cancel()
        super.onDestroy()
    }

    private suspend fun record() {
        val session = MusicSession(applicationContext)
        val dao = AppDatabase.get(applicationContext).musicDao()
        val prefs = getSharedPreferences("music", Context.MODE_PRIVATE)
        val tracker = ListeningTracker()
        while (true) {
            val sample = session.sample()
            tracker.update(sample)?.let { done ->
                val old = dao.track(done.last.key)
                val penalize = prefs.getBoolean("penalizeSkips", true)
                val base = rewardFor(done.listenedMs, done.last.durationMs, done.changedTrack, penalize)
                // Unknown duration: nothing is recorded
                if (base != null && done.listenedMs > 0) {
                    // A second full listen within 30 minutes counts as a replay
                    val replay = base > 0 && old != null &&
                            System.currentTimeMillis() - old.lastPlayedAt < 30 * 60_000
                    val reward = if (replay) 1.5 else base
                    dao.save(
                        MusicTrackEntity(
                            done.last.key, done.last.title, done.last.artist,
                            (old?.listenedMs ?: 0) + done.listenedMs,
                            (old?.sessions ?: 0) + 1,
                            nextScore(old?.score ?: 0.0, reward),
                            (old?.skips ?: 0) + if (base < 0) 1 else 0,
                            (old?.replays ?: 0) + if (replay) 1 else 0,
                            System.currentTimeMillis(), timeSlot(LocalTime.now().hour)
                        )
                    )
                }
            }
            delay(if (sample?.playing == true) 1_000 else 5_000)
        }
    }
}

data class TrackMetadata(val title: String, val artist: String?, val album: String?, val durationMs: Long?)

data class NowPlaying(val hasAccess: Boolean, val track: TrackMetadata? = null, val playing: Boolean = false)

enum class MusicAction(val flags: Long, val label: String) {
    PAUSE(PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE, "Pause"),
    RESUME(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PLAY_PAUSE, "Resume"),
    NEXT(PlaybackState.ACTION_SKIP_TO_NEXT, "Next"),
    PREVIOUS(PlaybackState.ACTION_SKIP_TO_PREVIOUS, "Previous")
}

class MusicSession(private val context: Context) {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val listener = ComponentName(context, MusicNotificationListener::class.java)

    fun hasAccess() =
        context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    private fun pick(all: List<MediaController>?) =
        all?.firstOrNull { it.packageName == "com.google.android.apps.youtube.music" }

    private fun controller(): MediaController? =
        if (!hasAccess()) null else try {
            pick(manager.getActiveSessions(listener))
        } catch (e: SecurityException) {
            null
        }

    /** The current position, or null without access, a session or a title. */
    fun sample(): Sample? {
        val controller = controller() ?: return null
        val data = controller.metadata ?: return null
        val title = data.getString(MediaMetadata.METADATA_KEY_TITLE) ?: return null
        val artist = data.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()
        val state = controller.playbackState ?: return null
        if (state.position < 0) return null
        val now = SystemClock.elapsedRealtime()
        val playing = state.state == PlaybackState.STATE_PLAYING
        val position = if (playing) {
            state.position + ((now - state.lastPositionUpdateTime) * state.playbackSpeed).toLong()
        } else {
            state.position
        }
        return Sample(
            "$title|$artist".lowercase(), title, artist,
            data.getLong(MediaMetadata.METADATA_KEY_DURATION).takeIf { it > 0 },
            position, playing, now
        )
    }

    /** A message saying what was requested, or why it could not be. */
    fun send(action: MusicAction): String {
        if (!hasAccess()) return "Allow media access on the Music screen first."
        val controller = controller() ?: return "YouTube Music has no active session. Start a song first."
        val offered = controller.playbackState?.actions ?: 0L
        if (offered and action.flags == 0L) return "YouTube Music does not offer ${action.label.lowercase()} now."
        val controls = controller.transportControls
        when (action) {
            MusicAction.PAUSE -> controls.pause()
            MusicAction.RESUME -> controls.play()
            MusicAction.NEXT -> controls.skipToNext()
            MusicAction.PREVIOUS -> controls.skipToPrevious()
        }
        return "${action.label} request sent."
    }

    /** Emits on every change. Collect on the main thread. */
    fun observe(): Flow<NowPlaying> = callbackFlow {
        if (!hasAccess()) {
            trySend(NowPlaying(false))
            awaitClose { }
            return@callbackFlow
        }
        var current: MediaController? = null

        fun publish() {
            val data = current?.metadata
            val title = data?.getString(MediaMetadata.METADATA_KEY_TITLE)
            val track = if (data == null || title == null) null else TrackMetadata(
                title,
                data.getString(MediaMetadata.METADATA_KEY_ARTIST),
                data.getString(MediaMetadata.METADATA_KEY_ALBUM),
                data.getLong(MediaMetadata.METADATA_KEY_DURATION).takeIf { it > 0 }
            )
            trySend(NowPlaying(true, track, current?.playbackState?.state == PlaybackState.STATE_PLAYING))
        }

        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
            override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        }

        fun attach(next: MediaController?) {
            current?.unregisterCallback(callback)
            current = next
            next?.registerCallback(callback)
            publish()
        }

        val sessions = MediaSessionManager.OnActiveSessionsChangedListener { attach(pick(it)) }
        try {
            manager.addOnActiveSessionsChangedListener(sessions, listener)
            attach(controller())
        } catch (e: SecurityException) {
            trySend(NowPlaying(false))
        }
        awaitClose {
            manager.removeOnActiveSessionsChangedListener(sessions)
            current?.unregisterCallback(callback)
        }
    }
}
