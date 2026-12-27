package com.lifeos.dev.feature.assistant

import android.content.Context
import com.lifeos.dev.integrations.tv.TvCommand
import com.lifeos.dev.integrations.tv.LgTv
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
    private val context = app.applicationContext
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

    suspend fun execute(command: Command, text: String): String {
        val asked = question?.takeIf { System.currentTimeMillis() < it.expires }
        question = null
        asked?.answer?.invoke(text.lowercase().trim().trimEnd('.', '!', '?'))?.let { return it }
        return run(command, text)
    }

    private fun ask(prompt: String, answer: suspend (String) -> String?): String {
        question = Question(System.currentTimeMillis() + 30_000, answer)
        return prompt
    }

    private suspend fun sendTv(command: TvCommand): String {
        val all = LgTv(context).list()
        if (all.size < 2) return LgTv(context).send(command)
        return ask("Which TV: ${all.joinToString(" or ") { it.name }}?") { reply ->
            all.firstOrNull { it.name.lowercase() in reply }?.let { LgTv(context, it.id).send(command) }
        }
    }

    private fun phoneVolume(up: Boolean): String {
        val direction = if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
        return if (up) "Phone media volume raised." else "Phone media volume lowered."
    }

    private suspend fun run(command: Command, text: String): String = when (command) {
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
        is Command.Volume ->
            if (LgTv(context).current == null) phoneVolume(command.up)
            else ask("Do you mean phone volume or TV volume?") { reply ->
                when {
                    "phone" in reply -> phoneVolume(command.up)
                    "tv" in reply || "television" in reply ->
                        sendTv(if (command.up) TvCommand.VOLUME_UP else TvCommand.VOLUME_DOWN)
                    else -> null
                }
            }
        is Command.Tv -> sendTv(command.command)
        Command.ConfirmTvOff -> "To turn off the TV, say: confirm turn off the TV."
        Command.CheckNetwork -> connectivity.current().label
        Command.Unknown -> {
            val found = searchKnowledge(
                knowledge.observeItems().first(), text, System.currentTimeMillis()
            )
            if (found.isEmpty()) "That is not a command I know. You can send it to cloud AI."
            else list("Found in your knowledge base", found.map { it.title })
        }
    }

    private class Question(val expires: Long, val answer: suspend (String) -> String?)

    companion object {
        private var question: Question? = null
        val awaitingAnswer get() = question != null
    }
}
