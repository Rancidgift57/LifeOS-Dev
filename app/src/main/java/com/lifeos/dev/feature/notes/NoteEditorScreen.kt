package com.lifeos.dev.feature.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lifeos.dev.core.common.EmptyState

@Composable
fun NoteEditorScreen(id: String?, onDone: () -> Unit) {
    val viewModel: NoteEditorViewModel = viewModel(factory = NoteEditorViewModel.factory(id))
    val draft = viewModel.draft
    val context = LocalContext.current
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel.done) { if (viewModel.done) onDone() }
    BackHandler(enabled = viewModel.isDirty && !viewModel.done) { confirmDiscard = true }

    if (viewModel.missing) {
        EmptyState(viewModel.error ?: "Note not found.")
        return
    }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            draft.title, { viewModel.onChange(draft.copy(title = it)) },
            label = { Text("Title") }, enabled = !viewModel.busy, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            draft.category, { viewModel.onChange(draft.copy(category = it)) },
            label = { Text("Category") }, enabled = !viewModel.busy, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            draft.content, { viewModel.onChange(draft.copy(content = it)) },
            label = { Text("Content") }, enabled = !viewModel.busy, minLines = 8,
            modifier = Modifier.fillMaxWidth()
        )
        viewModel.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(onClick = viewModel::save, enabled = !viewModel.busy, modifier = Modifier.fillMaxWidth()) {
            Text("Save")
        }
        if (id != null) {
            Attachments(id)
            TextButton(onClick = { confirmDelete = true }, enabled = !viewModel.busy) { Text("Delete note") }
        }
    }

    if (confirmDelete) {
        Confirm("Delete this note permanently?", "Delete", { confirmDelete = false }) {
            confirmDelete = false
            id?.let { attachmentFolder(context, it).deleteRecursively() }
            viewModel.delete()
        }
    }
    if (confirmDiscard) {
        Confirm("Discard unsaved changes?", "Discard", { confirmDiscard = false }) {
            confirmDiscard = false
            onDone()
        }
    }
}

@Composable
private fun Confirm(message: String, action: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(action) } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } }
    )
}
