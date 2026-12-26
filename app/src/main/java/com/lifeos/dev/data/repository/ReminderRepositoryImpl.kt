package com.lifeos.dev.data.repository

import com.lifeos.dev.data.local.dao.ReminderDao
import com.lifeos.dev.data.mapper.toDomain
import com.lifeos.dev.data.mapper.toEntity
import com.lifeos.dev.domain.model.Reminder
import com.lifeos.dev.domain.repository.ReminderRepository
import kotlinx.coroutines.flow.map

class ReminderRepositoryImpl(private val dao: ReminderDao) : ReminderRepository {
    override fun observeReminders() = dao.observeAll().map { list -> list.map { it.toDomain() } }
    override fun observeUpcoming(from: Long) =
        dao.observeUpcoming(from).map { list -> list.map { it.toDomain() } }
    override suspend fun getReminder(id: String) = dao.getById(id)?.toDomain()
    override suspend fun saveReminder(reminder: Reminder) = dao.upsert(reminder.toEntity())
    override suspend fun deleteReminder(id: String) = dao.deleteById(id)
}
