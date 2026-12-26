package com.lifeos.dev.domain.model

data class KnowledgeItem(
    val id: String,
    val title: String,
    val content: String,
    val tags: String,
    val category: String,
    val source: String,
    val createdAt: Long,
    val updatedAt: Long
)
