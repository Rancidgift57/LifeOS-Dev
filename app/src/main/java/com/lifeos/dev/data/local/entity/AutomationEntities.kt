package com.lifeos.dev.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "events")
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val subject: String,
    val createdAt: Long,
    val status: String,
    val attempts: Int,
    val result: String
)

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey val id: String,
    val trigger: String,
    val containsText: String,
    val action: String,
    val actionText: String,
    val enabled: Boolean,
    val lastRunAt: Long?
)
