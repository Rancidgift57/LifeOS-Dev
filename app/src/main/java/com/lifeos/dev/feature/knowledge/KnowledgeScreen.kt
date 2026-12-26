package com.lifeos.dev.feature.knowledge

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lifeos.dev.domain.model.KnowledgeItem

@Composable
fun KnowledgeScreen(viewModel: KnowledgeViewModel = viewModel()) {
    val results by viewModel.results.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            viewModel.query, { viewModel.query = it },
            label = { Text("Search knowledge") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = viewModel::newItem, modifier = Modifier.fillMaxWidth()) { Text("New item") }
        if (results.isEmpty()) {
            Text(if (viewModel.query.isBlank()) "Nothing saved yet." else "No matches.")
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results, key = { it.id }) { item ->
                Card(
                    onClick = { viewModel.error = null; viewModel.draft = item },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                        Text(item.content, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (item.tags.isNotBlank()) Text(item.tags, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    viewModel.draft?.let { Editor(it, viewModel) }
}

@Composable
private fun Editor(item: KnowledgeItem, viewModel: KnowledgeViewModel) {
    var confirmDelete by remember { mutableStateOf(false) }

    @Composable
    fun Field(label: String, value: String, change: (String) -> KnowledgeItem) {
        OutlinedTextField(value, { viewModel.draft = change(it) }, label = { Text(label) })
    }

    AlertDialog(
        onDismissRequest = { viewModel.draft = null },
        properties = DialogProperties(dismissOnClickOutside = false),
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Field("Title", item.title) { item.copy(title = it) }
                Field("Content", item.content) { item.copy(content = it) }
                Field("Tags, separated by commas", item.tags) { item.copy(tags = it) }
                Field("Category", item.category) { item.copy(category = it) }
                Field("Source", item.source) { item.copy(source = it) }
                if (item.id.isNotEmpty()) {
                    TextButton(onClick = {
                        if (confirmDelete) viewModel.delete(item.id) else confirmDelete = true
                    }) { Text(if (confirmDelete) "Tap again to delete" else "Delete item") }
                }
                viewModel.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = viewModel::save) { Text("Save") } },
        dismissButton = { TextButton(onClick = { viewModel.draft = null }) { Text("Cancel") } }
    )
}
