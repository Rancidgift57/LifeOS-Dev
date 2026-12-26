package com.lifeos.dev.domain.repository

import com.lifeos.dev.domain.model.KnowledgeItem
import kotlinx.coroutines.flow.Flow

interface KnowledgeRepository {
    fun observeItems(): Flow<List<KnowledgeItem>>
    suspend fun saveItem(item: KnowledgeItem)
    suspend fun deleteItem(id: String)
}
