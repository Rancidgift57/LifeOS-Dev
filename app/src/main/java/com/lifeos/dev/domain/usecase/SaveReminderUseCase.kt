package com.lifeos.dev.domain.usecase

import com.lifeos.dev.domain.model.Reminder
import com.lifeos.dev.domain.repository.ReminderRepository
import java.util.UUID

sealed interface SaveReminderResult {
    data class Saved(val id: String) : SaveReminderResult
    data object BlankTitle : SaveReminderResult
    data object TimeInPast : SaveReminderResult
    data object NotFound : SaveReminderResult
}

/** Stores a reminder only. Notification scheduling arrives in Phase 4. */
class SaveReminderUseCase(
    private val repository: ReminderRepository,
    private val now: () -> Long = System::currentTimeMillis
) {
    suspend operator fun invoke(
        id: String?,
        title: String,
        description: String,
        scheduledAt: Long,
        completed: Boolean = false
    ): SaveReminderResult {
        if (title.isBlank()) return SaveReminderResult.BlankTitle
        val existing = id?.let { repository.getReminder(it) ?: return SaveReminderResult.NotFound }
        val time = now()
        // An old reminder can still be edited or completed if its time is unchanged
        if (scheduledAt != existing?.scheduledAt && scheduledAt <= time) {
            return SaveReminderResult.TimeInPast
        }
        val reminder = Reminder(
            existing?.id ?: UUID.randomUUID().toString(), title.trim(), description,
            scheduledAt, completed, existing?.createdAt ?: time
        )
        repository.saveReminder(reminder)
        return SaveReminderResult.Saved(reminder.id)
    }
}
