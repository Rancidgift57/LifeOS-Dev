package com.lifeos.dev.data.repository

import com.lifeos.dev.data.local.dao.NoteDao
import com.lifeos.dev.data.local.entity.NoteEntity
import com.lifeos.dev.data.mapper.toDomain
import com.lifeos.dev.data.mapper.toEntity
import com.lifeos.dev.domain.model.Note
import com.lifeos.dev.domain.repository.NoteRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class NoteRepositoryImpl(private val dao: NoteDao) : NoteRepository {
    override fun observeNotes() = dao.observeAll().toNotes()

    override fun observeByCategory(category: String) = dao.observeByCategory(category).toNotes()

    override fun searchNotes(query: String): Flow<List<Note>> {
        // Treat % and _ typed by the user as ordinary characters
        val escaped = query.trim()
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return dao.search(escaped).toNotes()
    }

    override suspend fun getNote(id: String) = dao.getById(id)?.toDomain()

    override suspend fun saveNote(note: Note) = dao.upsert(note.toEntity())

    override suspend fun deleteNote(id: String) = dao.deleteById(id)

    private fun Flow<List<NoteEntity>>.toNotes() = map { list -> list.map { it.toDomain() } }
}
