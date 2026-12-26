package com.lifeos.dev.feature.tasks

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
import com.lifeos.dev.data.repository.TaskRepositoryImpl
import com.lifeos.dev.domain.model.Task
import com.lifeos.dev.domain.model.TaskPriority
import com.lifeos.dev.domain.model.TaskStatus
import com.lifeos.dev.domain.repository.TaskRepository
import com.lifeos.dev.domain.usecase.SaveTaskResult
import com.lifeos.dev.domain.usecase.SaveTaskUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TaskDraft(
    val id: String? = null,
    val title: String = "",
    val description: String = "",
    val category: String = "",
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val status: TaskStatus = TaskStatus.PENDING,
    val dueAt: Long? = null
)

fun Task.toDraft() = TaskDraft(id, title, description, category, priority, status, dueAt)

@OptIn(ExperimentalCoroutinesApi::class)
class TasksViewModel(private val repository: TaskRepository) : ViewModel() {
    private val saveTask = SaveTaskUseCase(repository)

    var showCompleted by mutableStateOf(false)
    var draft by mutableStateOf<TaskDraft?>(null)
    var error by mutableStateOf<String?>(null)
        private set
    private var busy = false

    /** null while loading; a failed Result if the database cannot be read. */
    val tasks = snapshotFlow { showCompleted }
        .flatMapLatest { completed ->
            val source = if (completed) {
                repository.observeTasks().map { all -> all.filter { it.status == TaskStatus.COMPLETED } }
            } else {
                repository.observeIncomplete()
            }
            source.map { Result.success(it) }.catch { emit(Result.failure(it)) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun edit(value: TaskDraft?) {
        draft = value
        error = null
    }

    fun save() {
        val current = draft ?: return
        write {
            val result = saveTask(
                current.id, current.title, current.description, current.category,
                current.priority, current.status, current.dueAt
            )
            when (result) {
                is SaveTaskResult.Saved -> draft = null
                SaveTaskResult.BlankTitle -> error = "Enter a title."
                SaveTaskResult.NotFound -> error = "This task no longer exists."
            }
            Unit
        }
    }

    fun toggleDone(task: Task) = write {
        val status =
            if (task.status == TaskStatus.COMPLETED) TaskStatus.PENDING else TaskStatus.COMPLETED
        repository.saveTask(task.copy(status = status, updatedAt = System.currentTimeMillis()))
    }

    fun delete(id: String) = write {
        repository.deleteTask(id)
        draft = null
    }

    private fun write(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: SQLiteException) {
                error = "Could not save the change."
            } finally {
                busy = false
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                TasksViewModel(TaskRepositoryImpl(AppDatabase.get(app).taskDao()))
            }
        }
    }
}
