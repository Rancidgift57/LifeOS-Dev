package com.lifeos.dev.feature.music

import android.content.Intent
import android.provider.Settings
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.dev.integrations.music.MusicAction
import com.lifeos.dev.integrations.music.MusicSession
import com.lifeos.dev.integrations.music.NowPlaying
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.lifeos.dev.integrations.music.YouTubeMusicLauncher

private val MOODS = listOf("Relaxing", "Energetic", "Focus", "Workout", "Romantic", "Sad", "Devotional", "Party")

@Composable
fun MusicScreen() {
    val context = LocalContext.current
    val launcher = remember { YouTubeMusicLauncher(context.applicationContext) }
    var installed by remember { mutableStateOf(launcher.isInstalled()) }
    var query by rememberSaveable { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val session = remember { MusicSession(context.applicationContext) }
    var access by remember { mutableStateOf(session.hasAccess()) }
    // A new flow is created when the access setting changes
    val flow = remember(access) { session.observe() }
    val now by flow.collectAsStateWithLifecycle(NowPlaying(access))
    LifecycleResumeEffect(launcher) {
        installed = launcher.isInstalled()
        access = session.hasAccess()
        onPauseOrDispose { }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!access) {
            Text(
                "To show the current song and control playback, LifeOS needs notification access. " +
                        "Android allows that access to read all notifications; LifeOS does not read them."
            )
            OutlinedButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }) { Text("Open notification access") }
        } else {
            Text(now.track?.title ?: "Nothing detected in YouTube Music", style = MaterialTheme.typography.titleMedium)
            now.track?.let {
                Text(listOfNotNull(it.artist, it.album).joinToString(" · "))
                Text(if (now.playing) "Playing" else "Not playing")
            }
            Row {
                TextButton(onClick = { status = session.send(MusicAction.PREVIOUS) }) { Text("Previous") }
                TextButton(onClick = {
                    status = session.send(if (now.playing) MusicAction.PAUSE else MusicAction.RESUME)
                }) { Text(if (now.playing) "Pause" else "Resume") }
                TextButton(onClick = { status = session.send(MusicAction.NEXT) }) { Text("Next") }
            }
        }
        if (!installed) {
            Text("YouTube Music is not installed or is disabled.")
            Button(onClick = {
                if (!launcher.openStorePage()) status = "Could not open the Play Store."
            }) { Text("Get YouTube Music") }
        } else {
            OutlinedTextField(
                query, { query = it }, label = { Text("Song or artist") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = query.isNotBlank(), onClick = { status = launcher.play(query).message }) { Text("Play") }
                OutlinedButton(enabled = query.isNotBlank(), onClick = { status = launcher.search(query).message }) {
                    Text("Search")
                }
            }
            Text("Moods", style = MaterialTheme.typography.titleMedium)
            MOODS.forEach { mood ->
                TextButton(onClick = { status = launcher.search("$mood music").message }) { Text(mood) }
            }
        }
        Text(status)
        ListeningSection(launcher) { status = it }
    }
}
