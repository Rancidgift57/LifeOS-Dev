package com.lifeos.dev.feature.assistant

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun AssistantScreen(viewModel: AssistantViewModel = viewModel()) {
    val context = LocalContext.current
    val view = LocalView.current
    var input by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var handsFree by remember { mutableStateOf(false) }
    var wantContinuous by remember { mutableStateOf(false) }

    val voice = remember {
        VoiceInput(context, viewModel::submit) { text, continuous ->
            status = text
            handsFree = continuous
            view.keepScreenOn = continuous
        }
    }
    // Leaving the screen or the app always releases the microphone
    LifecycleResumeEffect(voice) { onPauseOrDispose { voice.stop() } }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) voice.start(wantContinuous) else status = "Microphone permission denied. Typing still works."
    }
    fun startVoice(continuous: Boolean) {
        wantContinuous = continuous
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        if (granted) voice.start(continuous) else permission.launch(Manifest.permission.RECORD_AUDIO)
    }

    Column(Modifier.fillMaxSize().imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { startVoice(false) }) { Text("Speak") }
            FilterChip(
                selected = handsFree,
                onClick = { if (handsFree) voice.stop() else startVoice(true) },
                label = { Text("Hands-free") }
            )
            TextButton(onClick = viewModel::clear) { Text("Clear") }
        }
        if (status.isNotEmpty()) Text(status, color = MaterialTheme.colorScheme.primary)
        // Newest message at the bottom, kept in view
        LazyColumn(Modifier.weight(1f), reverseLayout = true) {
            items(viewModel.messages.asReversed()) { Text(it, Modifier.padding(vertical = 4.dp)) }
        }
        viewModel.pending?.let {
            OutlinedButton(onClick = viewModel::askAi, modifier = Modifier.fillMaxWidth()) {
                Text("Send “${it.take(60)}” to cloud AI")
            }
        }
        OutlinedTextField(input, { input = it }, label = { Text("Type a command") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { viewModel.submit(input); input = "" }, modifier = Modifier.fillMaxWidth()) { Text("Send") }
    }
}
