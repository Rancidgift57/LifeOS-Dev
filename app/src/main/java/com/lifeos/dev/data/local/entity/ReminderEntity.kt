package com.lifeos.dev.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "reminders", indices = [Index("scheduledAt")])
data class ReminderEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val scheduledAt: Long,
    val completed: Boolean,
    val createdAt: Long
)
