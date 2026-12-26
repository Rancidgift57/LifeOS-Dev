package com.lifeos.dev.domain.model

enum class TaskPriority { LOW, MEDIUM, HIGH }

enum class TaskStatus { PENDING, IN_PROGRESS, COMPLETED }

data class Task(
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val priority: TaskPriority,
    val status: TaskStatus,
    val dueAt: Long?,
    val createdAt: Long,
    val updatedAt: Long
)
