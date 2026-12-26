package com.lifeos.dev.feature.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lifeos.dev.core.security.AiSettings

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val settings = remember { AiSettings(context) }
    var endpoint by remember { mutableStateOf(settings.endpoint) }
    var model by remember { mutableStateOf(settings.model) }
    var key by remember { mutableStateOf("") } // never saved in instance state
    var hasKey by remember { mutableStateOf(settings.hasKey) }
    var status by remember { mutableStateOf("") }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Cloud AI (optional)", style = MaterialTheme.typography.titleMedium)
        Text("Only a question you choose to send goes to this provider.")
        OutlinedTextField(endpoint, { endpoint = it }, label = { Text("Endpoint") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(model, { model = it }, label = { Text("Model") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            key, { key = it },
            label = { Text(if (hasKey) "API key (saved, blank keeps it)" else "API key") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = {
            status = if (!endpoint.trim().startsWith("https://") || model.isBlank()) {
                "Enter an https endpoint and a model."
            } else {
                settings.save(endpoint, model, key)
                key = ""
                hasKey = settings.hasKey
                "Saved."
            }
        }) { Text("Save") }
        if (hasKey) {
            TextButton(onClick = {
                settings.removeKey()
                hasKey = false
                status = "Key removed."
            }) { Text("Remove key") }
        }
        Text(status)
        HorizontalDivider()
        BackupSection()
        HorizontalDivider()
        PrivacySection()
        HorizontalDivider()
        WakeSection()
    }
}
