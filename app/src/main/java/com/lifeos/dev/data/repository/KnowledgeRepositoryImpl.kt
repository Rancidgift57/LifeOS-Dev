package com.lifeos.dev.data.repository

import com.lifeos.dev.data.local.dao.KnowledgeDao
import com.lifeos.dev.data.local.entity.KnowledgeEntity
import com.lifeos.dev.domain.model.KnowledgeItem
import com.lifeos.dev.domain.repository.KnowledgeRepository
import kotlinx.coroutines.flow.map

class KnowledgeRepositoryImpl(private val dao: KnowledgeDao) : KnowledgeRepository {
    override fun observeItems() = dao.observeAll().map { list ->
        list.map {
            KnowledgeItem(it.id, it.title, it.content, it.tags, it.category, it.source, it.createdAt, it.updatedAt)
        }
    }

    override suspend fun saveItem(item: KnowledgeItem) = with(item) {
        dao.upsert(KnowledgeEntity(id, title, content, tags, category, source, createdAt, updatedAt))
    }

    override suspend fun deleteItem(id: String) = dao.deleteById(id)
}
