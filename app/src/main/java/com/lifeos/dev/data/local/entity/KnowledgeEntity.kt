package com.lifeos.dev.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "knowledge")
data class KnowledgeEntity(
    @PrimaryKey val id: String,
    val title: String,
    val content: String,
    val tags: String,
    val category: String,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long
)
