package com.lifeos.dev.domain.repository

import com.lifeos.dev.domain.model.Note
import kotlinx.coroutines.flow.Flow

interface NoteRepository {
    fun observeNotes(): Flow<List<Note>>
    fun observeByCategory(category: String): Flow<List<Note>>
    fun searchNotes(query: String): Flow<List<Note>>
    suspend fun getNote(id: String): Note?
    suspend fun saveNote(note: Note)
    suspend fun deleteNote(id: String)
}
