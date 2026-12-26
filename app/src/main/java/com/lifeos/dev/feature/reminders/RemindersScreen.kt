package com.lifeos.dev.feature.reminders

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

private fun format(time: Long) =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(time))

@Composable
fun RemindersScreen(viewModel: RemindersViewModel = viewModel()) {
    val context = LocalContext.current
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    var allowed by remember { mutableStateOf(true) }
    LifecycleResumeEffect(Unit) {
        allowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!allowed) {
            Text("Notifications are off, so reminders will not alert you.", color = MaterialTheme.colorScheme.error)
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            }) { Text("Open notification settings") }
        }
        Button(
            onClick = { viewModel.error = null; viewModel.draft = ReminderDraft() },
            modifier = Modifier.fillMaxWidth()
        ) { Text("New reminder") }
        if (reminders.isEmpty()) Text("No reminders yet.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(reminders, key = { it.id }) { item ->
                Card(
                    onClick = {
                        viewModel.error = null
                        viewModel.draft = ReminderDraft(item.id, item.title, item.description, item.scheduledAt)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(item.completed, { viewModel.toggleDone(item) })
                        Column(Modifier.padding(8.dp)) {
                            Text(item.title, style = MaterialTheme.typography.titleMedium)
                            Text(format(item.scheduledAt))
                        }
                    }
                }
            }
        }
    }

    val draft = viewModel.draft ?: return
    fun pickTime() {
        val calendar = Calendar.getInstance().apply { timeInMillis = draft.scheduledAt }
        DatePickerDialog(context, { _, year, month, day ->
            TimePickerDialog(context, { _, hour, minute ->
                calendar.set(year, month, day, hour, minute, 0)
                calendar.set(Calendar.MILLISECOND, 0)
                viewModel.draft = draft.copy(scheduledAt = calendar.timeInMillis)
            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), false).show()
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)).show()
    }
    AlertDialog(
        onDismissRequest = { viewModel.draft = null },
        text = {
            Column {
                OutlinedTextField(draft.title, { viewModel.draft = draft.copy(title = it) }, label = { Text("Title") })
                OutlinedTextField(draft.description, { viewModel.draft = draft.copy(description = it) }, label = { Text("Description") })
                TextButton(onClick = ::pickTime) { Text(format(draft.scheduledAt)) }
                draft.id?.let { id -> TextButton(onClick = { viewModel.delete(id) }) { Text("Delete reminder") } }
                viewModel.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = { TextButton(onClick = viewModel::save) { Text("Save") } },
        dismissButton = { TextButton(onClick = { viewModel.draft = null }) { Text("Cancel") } }
    )
}
