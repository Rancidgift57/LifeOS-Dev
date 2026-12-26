package com.lifeos.dev.feature.devops

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lifeos.dev.core.security.SecretStore
import com.lifeos.dev.integrations.github.GitHubClient
import com.lifeos.dev.integrations.github.Listing
import com.lifeos.dev.integrations.github.Section

@Composable
fun GitHubSection() {
    val context = LocalContext.current
    val store = remember { SecretStore(context, "github") }
    val client = remember { GitHubClient(context) }
    var token by remember { mutableStateOf(store.read()) }
    var entry by remember { mutableStateOf("") }
    var repo by rememberSaveable { mutableStateOf<String?>(null) }
    var section by rememberSaveable { mutableStateOf(Section.COMMITS) }
    var refresh by remember { mutableIntStateOf(0) }
    var listing by remember { mutableStateOf<Listing?>(null) }

    // Loads only when the screen opens, the selection changes or Refresh is tapped
    LaunchedEffect(token, repo, section, refresh) {
        val key = token ?: return@LaunchedEffect
        listing = null
        val name = repo
        listing = if (name == null) client.repositories(key) else client.section(key, name, section)
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (token == null) {
            Text("Connect GitHub with a fine-grained token that has read-only access.")
            OutlinedTextField(
                entry, { entry = it }, label = { Text("Token") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth()
            )
            Button(enabled = entry.isNotBlank(), onClick = {
                store.save(entry.trim())
                token = entry.trim()
                entry = ""
            }) { Text("Connect") }
            return@Column
        }

        Row {
            TextButton(onClick = { refresh++ }) { Text("Refresh") }
            if (repo != null) TextButton(onClick = { repo = null }) { Text("All repositories") }
            TextButton(onClick = {
                store.clear()
                client.clearCache()
                token = null
                repo = null
                listing = null
            }) { Text("Disconnect") }
        }
        repo?.let {
            Text(it, style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Section.entries) { item ->
                    FilterChip(selected = section == item, onClick = { section = item }, label = { Text(item.label) })
                }
            }
        }
        val current = listing
        if (current == null) {
            CircularProgressIndicator()
        } else {
            current.note?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (current.rows.isEmpty() && current.note == null) Text("Nothing to show.")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(current.rows) { row ->
                    Card(Modifier.fillMaxWidth()) {
                        val content: @Composable () -> Unit = {
                            Column(Modifier.padding(12.dp)) {
                                Text(row.title)
                                Text(row.detail, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (repo == null) {
                            Surface(onClick = { repo = row.title }, modifier = Modifier.fillMaxWidth()) { content() }
                        } else {
                            content()
                        }
                    }
                }
            }
        }
    }
}
