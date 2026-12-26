package com.lifeos.dev.feature.music

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.domain.usecase.recommend
import com.lifeos.dev.domain.usecase.timeSlot
import com.lifeos.dev.integrations.music.YouTubeMusicLauncher
import java.time.LocalTime
import kotlinx.coroutines.launch

private val EXTERNAL = setOf(
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_WIRED_HEADSET
)

@Composable
fun ListeningSection(launcher: YouTubeMusicLauncher, onStatus: (String) -> Unit) {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).musicDao() }
    val tracks by remember { dao.observeTracks() }.collectAsStateWithLifecycle(emptyList())
    val prefs = remember { context.getSharedPreferences("music", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    var penalize by remember { mutableStateOf(prefs.getBoolean("penalizeSkips", true)) }
    var outputs by remember { mutableStateOf("") }
    var again by remember { mutableIntStateOf(0) }
    val pick = remember(tracks, again) {
        recommend(tracks, System.currentTimeMillis(), timeSlot(LocalTime.now().hour))
    }
    LifecycleResumeEffect(Unit) {
        outputs = context.getSystemService(AudioManager::class.java)
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type in EXTERNAL }
            .joinToString { it.productName.toString() }
        onPauseOrDispose { }
    }

    Text("Connected audio outputs: " + outputs.ifEmpty { "none detected besides the phone" })
    Text("Suggestion", style = MaterialTheme.typography.titleMedium)
    if (pick == null) {
        Text("Not enough listening history yet.")
    } else {
        val (track, reason) = pick
        Text("${track.title} · ${track.artist}")
        Text(reason, style = MaterialTheme.typography.labelSmall)
        Button(onClick = { onStatus(launcher.play("${track.title} ${track.artist}").message) }) { Text("Play") }
        TextButton(onClick = { again++ }) { Text("Pick again") }
    }
    Text("Recent listening", style = MaterialTheme.typography.titleMedium)
    tracks.take(5).forEach {
        Text("${it.title}: ${it.sessions} plays, score ${"%.2f".format(it.score)}")
    }
    Text("Lower the score of songs skipped early")
    Switch(penalize, {
        penalize = it
        prefs.edit().putBoolean("penalizeSkips", it).apply()
    })
    TextButton(onClick = { scope.launch { dao.clear() } }) { Text("Clear listening history") }
}
