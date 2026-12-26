package com.lifeos.dev.feature.assistant

import android.content.Context
import android.media.AudioManager
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.core.networking.ConnectivityObserver
import com.lifeos.dev.core.notifications.ReminderScheduler
import com.lifeos.dev.integrations.music.MusicSession
import com.lifeos.dev.integrations.music.YouTubeMusicLauncher
import com.lifeos.dev.data.repository.*
import com.lifeos.dev.domain.model.TaskStatus
import com.lifeos.dev.domain.usecase.*
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/** Runs allowlisted commands. Used by the Assistant screen and the wake word service. */
class CommandExecutor(app: Context) {
    private val db = AppDatabase.get(app)
    private val notes = NoteRepositoryImpl(db.noteDao())
    private val tasks = TaskRepositoryImpl(db.taskDao())
    private val reminders = ReminderRepositoryImpl(db.reminderDao())
    private val knowledge = KnowledgeRepositoryImpl(db.knowledgeDao())
    private val scheduler = ReminderScheduler(app)
    private val connectivity = ConnectivityObserver(app)
    private val music = YouTubeMusicLauncher(app)
    private val session = MusicSession(app)
    private val audio = app.getSystemService(AudioManager::class.java)

    private fun list(heading: String, lines: List<String>) =
        if (lines.isEmpty()) "$heading: none." else "$heading:\n" + lines.take(10).joinToString("\n") { "• $it" }

    suspend fun execute(command: Command, text: String): String = when (command) {
        is Command.CreateNote ->
            if (SaveNoteUseCase(notes)(null, command.title, "", "") is SaveNoteResult.Saved)
                "Note created: ${command.title}" else "Could not create the note."
        Command.ShowNotes -> list("Notes", notes.observeNotes().first().map { it.title })
        is Command.Search -> {
            val found = notes.searchNotes(command.query).first().map { "Note: ${it.title}" } +
                    searchKnowledge(knowledge.observeItems().first(), command.query, System.currentTimeMillis())
                        .map { "Knowledge: ${it.title}" }
            list("Results for ${command.query}", found)
        }
        is Command.CreateTask ->
            if (SaveTaskUseCase(tasks)(null, command.title) is SaveTaskResult.Saved)
                "Task created: ${command.title}" else "Could not create the task."
        is Command.CompleteTask -> {
            val open = tasks.observeIncomplete().first()
            val exact = open.filter { it.title.equals(command.title, ignoreCase = true) }
            val found = exact.ifEmpty { open.filter { it.title.contains(command.title, ignoreCase = true) } }
            when (found.size) {
                0 -> "No pending task matches ${command.title}."
                1 -> {
                    val task = found.single()
                    tasks.saveTask(task.copy(status = TaskStatus.COMPLETED, updatedAt = System.currentTimeMillis()))
                    "Completed: ${task.title}"
                }
                else -> list("Several tasks match, say the full title", found.map { it.title })
            }
        }
        Command.ShowTasks -> list("Pending tasks", tasks.observeIncomplete().first().map { it.title })
        is Command.CreateReminder -> {
            val at = System.currentTimeMillis() + command.minutes * 60_000
            val result = SaveReminderUseCase(reminders)(null, command.title, "", at)
            if (result is SaveReminderResult.Saved) {
                reminders.getReminder(result.id)?.let(scheduler::schedule)
                "Reminder set in ${command.minutes} minutes: ${command.title}"
            } else "Could not set the reminder. Give at least 1 minute."
        }
        is Command.ShowReminders -> {
            val tomorrow = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val upcoming = reminders.observeUpcoming(System.currentTimeMillis()).first()
                .filter { !command.todayOnly || it.scheduledAt < tomorrow }
            list("Reminders", upcoming.map { it.title })
        }
        is Command.PlayMusic -> music.play(command.query).message
        is Command.SearchMusic -> music.search(command.query).message
        is Command.MusicControl -> session.send(command.action)
        is Command.Volume -> {
            val direction = if (command.up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            if (command.up) "Phone media volume raised." else "Phone media volume lowered."
        }
        Command.CheckNetwork -> connectivity.current().label
        Command.Unknown -> {
            val found = searchKnowledge(
                knowledge.observeItems().first(), text, System.currentTimeMillis()
            )
            if (found.isEmpty()) "That is not a command I know. You can send it to cloud AI."
            else list("Found in your knowledge base", found.map { it.title })
        }
    }
}
