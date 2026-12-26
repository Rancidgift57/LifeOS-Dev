package com.lifeos.dev.feature.notes

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.data.repository.NoteRepositoryImpl
import com.lifeos.dev.domain.repository.NoteRepository
import com.lifeos.dev.domain.usecase.SaveNoteResult
import com.lifeos.dev.domain.usecase.SaveNoteUseCase
import kotlinx.coroutines.launch

data class Draft(val title: String = "", val content: String = "", val category: String = "")

class NoteEditorViewModel(
    private val id: String?,
    private val repository: NoteRepository
) : ViewModel() {
    private val saveNote = SaveNoteUseCase(repository)
    private var original = Draft()

    var draft by mutableStateOf(Draft())
        private set
    var busy by mutableStateOf(id != null)
        private set
    var missing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var done by mutableStateOf(false)
        private set

    val isDirty get() = draft != original

    init {
        if (id != null) run("Could not open the note.") {
            val note = repository.getNote(id)
            if (note == null) {
                missing = true
            } else {
                original = Draft(note.title, note.content, note.category)
                draft = original
            }
        }
    }

    fun onChange(value: Draft) {
        draft = value
        error = null
    }

    fun save() {
        if (busy) return // a double tap must not create two notes
        run("Could not save. Your text is still here.") {
            when (saveNote(id, draft.title, draft.content, draft.category)) {
                is SaveNoteResult.Saved -> done = true
                SaveNoteResult.BlankTitle -> error = "Enter a title."
                SaveNoteResult.NotFound -> error = "This note no longer exists."
            }
            Unit
        }
    }

    fun delete() {
        if (busy || id == null) return
        run("Could not delete the note.") {
            repository.deleteNote(id)
            done = true
        }
    }

    private fun run(failure: String, block: suspend () -> Unit) {
        busy = true
        viewModelScope.launch {
            try {
                block()
            } catch (e: SQLiteException) {
                // A note that failed to load stays locked, so it cannot be overwritten
                if (failure.startsWith("Could not open")) missing = true
                error = failure
            } finally {
                busy = false
            }
        }
    }

    companion object {
        fun factory(id: String?) = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                NoteEditorViewModel(id, NoteRepositoryImpl(AppDatabase.get(app).noteDao()))
            }
        }
    }
}
