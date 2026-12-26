package com.lifeos.dev.feature.knowledge

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.data.repository.KnowledgeRepositoryImpl
import com.lifeos.dev.domain.model.KnowledgeItem
import com.lifeos.dev.domain.usecase.searchKnowledge
import java.util.UUID
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class KnowledgeViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = KnowledgeRepositoryImpl(AppDatabase.get(app).knowledgeDao())
    private var busy = false

    var query by mutableStateOf("")
    /** The item being edited. A blank id means a new item. */
    var draft by mutableStateOf<KnowledgeItem?>(null)
    var error by mutableStateOf<String?>(null)

    val results = combine(repository.observeItems(), snapshotFlow { query }) { items, text ->
        searchKnowledge(items, text, System.currentTimeMillis())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun newItem() {
        error = null
        draft = KnowledgeItem("", "", "", "", "", "", 0, 0)
    }

    fun save() {
        val item = draft ?: return
        if (item.title.isBlank()) {
            error = "Enter a title."
            return
        }
        val now = System.currentTimeMillis()
        val isNew = item.id.isEmpty()
        write {
            repository.saveItem(
                item.copy(
                    id = if (isNew) UUID.randomUUID().toString() else item.id,
                    title = item.title.trim(),
                    createdAt = if (isNew) now else item.createdAt,
                    updatedAt = now
                )
            )
        }
    }

    fun delete(id: String) = write { repository.deleteItem(id) }

    private fun write(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
                draft = null
            } catch (e: SQLiteException) {
                error = "Could not save the change."
            } finally {
                busy = false
            }
        }
    }
}
