package com.lifeos.dev.domain.usecase

import com.lifeos.dev.domain.model.Task
import com.lifeos.dev.domain.model.TaskPriority
import com.lifeos.dev.domain.model.TaskStatus
import com.lifeos.dev.domain.repository.TaskRepository
import java.util.UUID

sealed interface SaveTaskResult {
    data class Saved(val id: String) : SaveTaskResult
    data object BlankTitle : SaveTaskResult
    data object NotFound : SaveTaskResult
}

class SaveTaskUseCase(
    private val repository: TaskRepository,
    private val now: () -> Long = System::currentTimeMillis
) {
    /** Pass id = null to create. */
    suspend operator fun invoke(
        id: String?,
        title: String,
        description: String = "",
        category: String = "",
        priority: TaskPriority = TaskPriority.MEDIUM,
        status: TaskStatus = TaskStatus.PENDING,
        dueAt: Long? = null
    ): SaveTaskResult {
        if (title.isBlank()) return SaveTaskResult.BlankTitle
        val existing = id?.let { repository.getTask(it) ?: return SaveTaskResult.NotFound }
        val time = now()
        val task = Task(
            existing?.id ?: UUID.randomUUID().toString(), title.trim(), description,
            category.trim(), priority, status, dueAt, existing?.createdAt ?: time, time
        )
        repository.saveTask(task)
        return SaveTaskResult.Saved(task.id)
    }
}
