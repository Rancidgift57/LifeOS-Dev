package com.lifeos.dev.feature.tasks

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lifeos.dev.core.common.EmptyState
import com.lifeos.dev.core.common.LoadingState
import com.lifeos.dev.domain.model.TaskPriority
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

private fun format(time: Long) = DateFormat.getDateInstance().format(Date(time))

@Composable
fun TasksScreen(viewModel: TasksViewModel = viewModel(factory = TasksViewModel.Factory)) {
    val result by viewModel.tasks.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ viewModel.edit(TaskDraft()) }, Modifier.fillMaxWidth()) { Text("New task") }
        FilterChip(
            selected = viewModel.showCompleted,
            onClick = { viewModel.showCompleted = !viewModel.showCompleted },
            label = { Text("Completed") }
        )
        if (viewModel.draft == null) {
            viewModel.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }

        val tasks = result?.getOrNull()
        when {
            result == null -> LoadingState()
            tasks == null -> EmptyState("Could not load tasks. Close and reopen this screen.")
            tasks.isEmpty() -> EmptyState("No tasks here.")
            else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(tasks, key = { it.id }) { task ->
                    Card({ viewModel.edit(task.toDraft()) }, Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = viewModel.showCompleted,
                                onCheckedChange = { viewModel.toggleDone(task) }
                            )
                            Column(Modifier.padding(8.dp)) {
                                Text(task.title, style = MaterialTheme.typography.titleMedium)
                                val overdue = isOverdue(task, System.currentTimeMillis())
                                val due = task.dueAt?.let {
                                    (if (overdue) "Overdue: " else "Due: ") + format(it)
                                } ?: "No due date"
                                Text(
                                    "$due · ${task.priority.name.lowercase()} priority",
                                    color = if (overdue) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    viewModel.draft?.let { TaskDialog(it, viewModel) }
}

@Composable
private fun TaskDialog(draft: TaskDraft, viewModel: TasksViewModel) {
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { viewModel.edit(null) },
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(if (draft.id == null) "New task" else "Edit task") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(draft.title, { viewModel.edit(draft.copy(title = it)) }, label = { Text("Title") })
                OutlinedTextField(draft.description, { viewModel.edit(draft.copy(description = it)) }, label = { Text("Description") })
                OutlinedTextField(draft.category, { viewModel.edit(draft.copy(category = it)) }, label = { Text("Category") })
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TaskPriority.entries.forEach { priority ->
                        FilterChip(
                            selected = draft.priority == priority,
                            onClick = { viewModel.edit(draft.copy(priority = priority)) },
                            label = { Text(priority.name.lowercase()) }
                        )
                    }
                }
                TextButton(onClick = {
                    val calendar = Calendar.getInstance()
                    draft.dueAt?.let { calendar.timeInMillis = it }
                    DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            viewModel.edit(draft.copy(dueAt = endOfDay(year, month + 1, day)))
                        },
                        calendar.get(Calendar.YEAR),
                        calendar.get(Calendar.MONTH),
                        calendar.get(Calendar.DAY_OF_MONTH)
                    ).show()
                }) { Text(draft.dueAt?.let { "Due: ${format(it)}" } ?: "Set due date") }
                if (draft.dueAt != null) {
                    TextButton({ viewModel.edit(draft.copy(dueAt = null)) }) { Text("Clear due date") }
                }
                if (draft.id != null) {
                    TextButton({
                        if (confirmDelete) viewModel.delete(draft.id) else confirmDelete = true
                    }) { Text(if (confirmDelete) "Tap again to delete" else "Delete task") }
                }
                viewModel.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(viewModel::save) { Text("Save") } },
        dismissButton = { TextButton({ viewModel.edit(null) }) { Text("Cancel") } }
    )
}
