package com.lifeos.dev.domain.repository

import com.lifeos.dev.domain.model.Task
import kotlinx.coroutines.flow.Flow

interface TaskRepository {
    fun observeTasks(): Flow<List<Task>>
    fun observeIncomplete(): Flow<List<Task>>
    suspend fun getTask(id: String): Task?
    suspend fun saveTask(task: Task)
    suspend fun deleteTask(id: String)
}
