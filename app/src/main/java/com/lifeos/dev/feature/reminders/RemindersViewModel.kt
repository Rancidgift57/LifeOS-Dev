package com.lifeos.dev.feature.reminders

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.core.notifications.ReminderScheduler
import com.lifeos.dev.data.repository.ReminderRepositoryImpl
import com.lifeos.dev.domain.model.Reminder
import com.lifeos.dev.domain.usecase.SaveReminderResult
import com.lifeos.dev.domain.usecase.SaveReminderUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ReminderDraft(
    val id: String? = null,
    val title: String = "",
    val description: String = "",
    val scheduledAt: Long = System.currentTimeMillis() + 60 * 60_000
)

class RemindersViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = ReminderRepositoryImpl(AppDatabase.get(app).reminderDao())
    private val saveReminder = SaveReminderUseCase(repository)
    private val scheduler = ReminderScheduler(app)
    private var saving = false

    var draft by mutableStateOf<ReminderDraft?>(null)
    var error by mutableStateOf<String?>(null)

    val reminders = repository.observeReminders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        // A force stop removes alarms; restore the future ones without re-notifying old ones
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.observeReminders().first()
                .filter { it.scheduledAt > now }
                .forEach(scheduler::schedule)
        }
    }

    fun save() {
        val current = draft ?: return
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                val result = saveReminder(current.id, current.title, current.description, current.scheduledAt)
                when (result) {
                    is SaveReminderResult.Saved -> {
                        repository.getReminder(result.id)?.let(scheduler::schedule)
                        draft = null
                    }
                    SaveReminderResult.BlankTitle -> error = "Enter a title."
                    SaveReminderResult.TimeInPast -> error = "Choose a time in the future."
                    SaveReminderResult.NotFound -> error = "This reminder no longer exists."
                }
            } catch (e: SQLiteException) {
                error = "Could not save the reminder."
            } finally {
                saving = false
            }
        }
    }

    fun toggleDone(reminder: Reminder) {
        viewModelScope.launch {
            val changed = reminder.copy(completed = !reminder.completed)
            repository.saveReminder(changed)
            // Reopening a past reminder must not notify at once
            if (changed.scheduledAt > System.currentTimeMillis()) scheduler.schedule(changed)
            else scheduler.cancel(changed.id)
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            scheduler.cancel(id)
            repository.deleteReminder(id)
            draft = null
        }
    }
}
