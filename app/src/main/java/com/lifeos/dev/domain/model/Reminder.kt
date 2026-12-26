package com.lifeos.dev.domain.model

data class Reminder(
    val id: String,
    val title: String,
    val description: String,
    val scheduledAt: Long,
    val completed: Boolean,
    val createdAt: Long
)
