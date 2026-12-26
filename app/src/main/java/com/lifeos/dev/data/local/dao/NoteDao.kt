package com.lifeos.dev.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.lifeos.dev.data.local.entity.NoteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE category = :category ORDER BY updatedAt DESC")
    fun observeByCategory(category: String): Flow<List<NoteEntity>>

    @Query(
        """SELECT * FROM notes
        WHERE title LIKE '%' || :query || '%' ESCAPE '\'
           OR content LIKE '%' || :query || '%' ESCAPE '\'
           OR category LIKE '%' || :query || '%' ESCAPE '\'
        ORDER BY updatedAt DESC"""
    )
    fun search(query: String): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE id = :id")
    suspend fun getById(id: String): NoteEntity?

    @Upsert
    suspend fun upsert(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: String)
}
