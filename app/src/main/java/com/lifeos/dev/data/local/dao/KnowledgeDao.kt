package com.lifeos.dev.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.lifeos.dev.data.local.entity.KnowledgeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface KnowledgeDao {
    @Query("SELECT * FROM knowledge")
    fun observeAll(): Flow<List<KnowledgeEntity>>

    @Upsert
    suspend fun upsert(item: KnowledgeEntity)

    @Query("DELETE FROM knowledge WHERE id = :id")
    suspend fun deleteById(id: String)
}
