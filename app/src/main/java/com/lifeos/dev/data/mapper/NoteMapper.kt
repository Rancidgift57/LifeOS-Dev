package com.lifeos.dev.data.mapper

import com.lifeos.dev.data.local.entity.NoteEntity
import com.lifeos.dev.domain.model.Note

fun NoteEntity.toDomain() = Note(id, title, content, category, createdAt, updatedAt, pinned, favorite)

fun Note.toEntity() = NoteEntity(id, title, content, category, createdAt, updatedAt, pinned, favorite)
