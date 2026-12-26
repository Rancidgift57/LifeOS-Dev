package com.lifeos.dev.feature.notes

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.data.repository.NoteRepositoryImpl
import com.lifeos.dev.domain.model.Note
import com.lifeos.dev.domain.repository.NoteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface NotesUiState {
    data object Loading : NotesUiState
    data class Loaded(
        val notes: List<Note>,
        val categories: List<String>,
        val category: String?,
        val sort: NoteSort,
        val favoritesOnly: Boolean
    ) : NotesUiState
    data object Failed : NotesUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
class NotesViewModel(private val repository: NoteRepository) : ViewModel() {
    var query by mutableStateOf("")
        private set

    var actionError by mutableStateOf<String?>(null)
        private set

    private val favoritesOnly = MutableStateFlow(false)
    private val retries = MutableStateFlow(0)
    private val category = MutableStateFlow<String?>(null)
    private val sort = MutableStateFlow(NoteSort.NEWEST)

    val uiState: StateFlow<NotesUiState> =
        combine(snapshotFlow { query }, retries) { text, _ -> text }
            .flatMapLatest { text ->
                combine(
                    repository.searchNotes(text), repository.observeNotes(), category, sort,
                    favoritesOnly
                ) { found, all, chosen, order, favorites ->
                    val categories = categoriesOf(all)
                    // A category disappears when its last note is deleted or moved
                    val selected = chosen?.takeIf { it in categories }
                    NotesUiState.Loaded(
                        arrange(found, selected, order, favorites),
                        categories, selected, order, favorites
                    )
                            as NotesUiState
                }
                    .catch { emit(NotesUiState.Failed) }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotesUiState.Loading)

    fun onQueryChange(value: String) {
        query = value
    }

    fun selectCategory(value: String?) {
        category.value = value
    }

    fun toggleSort() {
        sort.value = if (sort.value == NoteSort.NEWEST) NoteSort.TITLE else NoteSort.NEWEST
    }

    fun toggleFavoritesOnly() {
        favoritesOnly.value = !favoritesOnly.value
    }

    // Pinning and favoriting do not count as editing, so updatedAt stays the same
    fun togglePinned(note: Note) = update(note.copy(pinned = !note.pinned))

    fun toggleFavorite(note: Note) = update(note.copy(favorite = !note.favorite))

    private fun update(note: Note) {
        actionError = null
        viewModelScope.launch {
            try {
                repository.saveNote(note)
            } catch (e: SQLiteException) {
                actionError = "Could not update the note."
            }
        }
    }

    fun retry() {
        retries.value++
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                NotesViewModel(NoteRepositoryImpl(AppDatabase.get(app).noteDao()))
            }
        }
    }
}
