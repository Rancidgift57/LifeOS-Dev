package com.lifeos.dev.feature.settings

import android.app.ActivityManager
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext

@Composable
fun PrivacySection() {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }

    Text("Privacy", style = MaterialTheme.typography.titleMedium)
    OutlinedButton(onClick = { confirm = true }) { Text("Erase all app data") }
    Text(status)

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Erase everything?") },
            text = {
                Text(
                    "Deletes all notes, tasks, reminders, knowledge, settings and saved tokens " +
                            "from this phone, then closes the app. Backup files you saved elsewhere remain."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    // Android removes the app's database, preferences, files and scheduled work
                    val accepted = context.getSystemService(ActivityManager::class.java)
                        .clearApplicationUserData()
                    if (!accepted) status = "Android refused. Use App info → Storage → Clear data."
                }) { Text("Erase") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } }
        )
    }
}
