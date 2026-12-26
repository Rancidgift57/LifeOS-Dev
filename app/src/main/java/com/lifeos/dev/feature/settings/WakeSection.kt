package com.lifeos.dev.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lifeos.dev.integrations.wake.WakeWordService

@Composable
fun WakeSection() {
    val context = LocalContext.current
    val status by WakeWordService.status.collectAsStateWithLifecycle()
    var message by remember { mutableStateOf("") }
    val service = Intent(context, WakeWordService::class.java)
    fun start() = ContextCompat.startForegroundService(context, service)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) start() else message = "Microphone permission denied."
    }

    Text("Wake word", style = MaterialTheme.typography.titleMedium)
    Text("Listens on the phone for “Hey LifeOS” until you stop it. This uses battery.")
    Button(onClick = {
        message = ""
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        if (granted) start() else permission.launch(Manifest.permission.RECORD_AUDIO)
    }) { Text("Start listening") }
    OutlinedButton(onClick = { context.stopService(service) }) { Text("Stop") }
    Text("Status: $status $message")
}
