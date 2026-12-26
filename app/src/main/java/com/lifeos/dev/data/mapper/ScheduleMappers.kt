package com.lifeos.dev.data.mapper

import com.lifeos.dev.data.local.entity.ReminderEntity
import com.lifeos.dev.data.local.entity.TaskEntity
import com.lifeos.dev.domain.model.Reminder
import com.lifeos.dev.domain.model.Task
import com.lifeos.dev.domain.model.TaskPriority
import com.lifeos.dev.domain.model.TaskStatus

fun TaskEntity.toDomain() = Task(
    id, title, description, category, TaskPriority.valueOf(priority),
    TaskStatus.valueOf(status), dueAt, createdAt, updatedAt
)

fun Task.toEntity() = TaskEntity(
    id, title, description, category, priority.name, status.name, dueAt, createdAt, updatedAt
)

fun ReminderEntity.toDomain() =
    Reminder(id, title, description, scheduledAt, completed, createdAt)

fun Reminder.toEntity() =
    ReminderEntity(id, title, description, scheduledAt, completed, createdAt)
