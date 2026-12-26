package com.lifeos.dev.data.repository

import com.lifeos.dev.data.local.dao.TaskDao
import com.lifeos.dev.data.mapper.toDomain
import com.lifeos.dev.data.mapper.toEntity
import com.lifeos.dev.domain.model.Task
import com.lifeos.dev.domain.repository.TaskRepository
import kotlinx.coroutines.flow.map

class TaskRepositoryImpl(private val dao: TaskDao) : TaskRepository {
    override fun observeTasks() = dao.observeAll().map { list -> list.map { it.toDomain() } }
    override fun observeIncomplete() =
        dao.observeIncomplete().map { list -> list.map { it.toDomain() } }
    override suspend fun getTask(id: String) = dao.getById(id)?.toDomain()
    override suspend fun saveTask(task: Task) = dao.upsert(task.toEntity())
    override suspend fun deleteTask(id: String) = dao.deleteById(id)
}
