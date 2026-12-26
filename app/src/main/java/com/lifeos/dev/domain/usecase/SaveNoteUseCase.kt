package com.lifeos.dev.domain.usecase

import com.lifeos.dev.domain.model.Note
import com.lifeos.dev.domain.repository.NoteRepository
import java.util.UUID

sealed interface SaveNoteResult {
    data class Saved(val id: String) : SaveNoteResult
    data object BlankTitle : SaveNoteResult
    data object NotFound : SaveNoteResult
}

class SaveNoteUseCase(
    private val repository: NoteRepository,
    private val now: () -> Long = System::currentTimeMillis
) {
    /** Pass id = null to create. Database errors are thrown to the caller. */
    suspend operator fun invoke(
        id: String?,
        title: String,
        content: String,
        category: String
    ): SaveNoteResult {
        if (title.isBlank()) return SaveNoteResult.BlankTitle
        val existing = id?.let { repository.getNote(it) ?: return SaveNoteResult.NotFound }
        val time = now()
        val note = Note(
            id = existing?.id ?: UUID.randomUUID().toString(),
            title = title.trim(),
            content = content,
            category = category.trim(),
            createdAt = existing?.createdAt ?: time,
            updatedAt = time,
            pinned = existing?.pinned ?: false,
            favorite = existing?.favorite ?: false
        )
        repository.saveNote(note)
        return SaveNoteResult.Saved(note.id)
    }
}
