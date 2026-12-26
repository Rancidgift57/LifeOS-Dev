package com.lifeos.dev.domain.repository

import com.lifeos.dev.domain.model.Reminder
import kotlinx.coroutines.flow.Flow

interface ReminderRepository {
    fun observeReminders(): Flow<List<Reminder>>
    fun observeUpcoming(from: Long): Flow<List<Reminder>>
    suspend fun getReminder(id: String): Reminder?
    suspend fun saveReminder(reminder: Reminder)
    suspend fun deleteReminder(id: String)
}
