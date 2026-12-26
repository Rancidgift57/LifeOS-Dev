package com.lifeos.dev.feature.tasks

import com.lifeos.dev.domain.model.Task
import com.lifeos.dev.domain.model.TaskStatus
import java.time.LocalDate
import java.time.ZoneId

/** A task is due until the last millisecond of its local date. month is 1 to 12. */
fun endOfDay(year: Int, month: Int, day: Int, zone: ZoneId = ZoneId.systemDefault()): Long =
    LocalDate.of(year, month, day).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1

fun isOverdue(task: Task, now: Long): Boolean =
    task.status != TaskStatus.COMPLETED && task.dueAt != null && task.dueAt < now
