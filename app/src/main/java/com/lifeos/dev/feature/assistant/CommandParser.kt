package com.lifeos.dev.feature.assistant

import com.lifeos.dev.integrations.music.MusicAction
import com.lifeos.dev.integrations.tv.TvCommand
import com.lifeos.dev.integrations.tv.tvCommand

sealed interface Command {
    data class CreateNote(val title: String) : Command
    data object ShowNotes : Command
    data class Search(val query: String) : Command
    data class CreateTask(val title: String) : Command
    data class CompleteTask(val title: String) : Command
    data object ShowTasks : Command
    data class CreateReminder(val title: String, val minutes: Long) : Command
    data class ShowReminders(val todayOnly: Boolean) : Command
    data object CheckNetwork : Command
    data class PlayMusic(val query: String) : Command
    data class SearchMusic(val query: String) : Command
    data class MusicControl(val action: MusicAction) : Command
    data class Volume(val up: Boolean) : Command
    data class Tv(val command: TvCommand) : Command
    data object ConfirmTvOff : Command
    data object Unknown : Command
}

private fun match(pattern: String, text: String) =
    Regex(pattern, RegexOption.IGNORE_CASE).matchEntire(text)?.groupValues

fun parseCommand(input: String): Command {
    val text = input.trim().trimEnd('.', '!', '?').replace(Regex("\\s+"), " ")

    tvCommand(text)?.let { return Command.Tv(it) }
    if (match("turn off (?:the |my )?(?:tv|television)", text) != null) return Command.ConfirmTvOff

    match("remind me to (.+) in (\\d{1,4}|a|an|one) (minute|hour)s?", text)?.let {
        val amount = it[2].toLongOrNull() ?: 1
        return Command.CreateReminder(it[1], if (it[3].lowercase() == "hour") amount * 60 else amount)
    }
    match("(?:create|add|make) (?:a )?note (?:about |called )?(.+)", text)
        ?.let { return Command.CreateNote(it[1]) }
    match("(?:create|add|make) (?:a )?task (?:to |called )?(.+)", text)
        ?.let { return Command.CreateTask(it[1]) }
    match("(?:complete|finish) (?:the )?task (.+)", text)?.let { return Command.CompleteTask(it[1]) }
    match("mark (?:the )?task (.+?) (?:as )?(?:completed|done)", text)
        ?.let { return Command.CompleteTask(it[1]) }
    match("(pause|stop|resume|skip|next|previous)(?: the| this)?(?: music| song)?", text)?.let {
        return Command.MusicControl(
            when (it[1].lowercase()) {
                "pause", "stop" -> MusicAction.PAUSE
                "resume" -> MusicAction.RESUME
                "previous" -> MusicAction.PREVIOUS
                else -> MusicAction.NEXT
            }
        )
    }
    if (match("(?:(?:increase|raise|turn up)(?: the)? volume|volume up)", text) != null) {
        return Command.Volume(true)
    }
    if (match("(?:(?:decrease|lower|turn down)(?: the)? volume|volume down)", text) != null) {
        return Command.Volume(false)
    }
    match("(?:search|find) (?:youtube music|music|songs?) for (.+)", text)
        ?.let { return Command.SearchMusic(it[1]) }
    match("play (.+?)(?: on youtube music)?", text)?.let { return Command.PlayMusic(it[1]) }
    match("(?:search|find)(?: for)? (.+)", text)?.let { return Command.Search(it[1]) }
    if (match("show (?:my )?notes", text) != null) return Command.ShowNotes
    if (match("show (?:my )?(?:pending )?tasks", text) != null) return Command.ShowTasks
    match("show (?:my )?(today'?s |upcoming )?reminders", text)
        ?.let { return Command.ShowReminders(it[1].lowercase().startsWith("today")) }
    if (match("check (?:the |my )?(?:internet|network|connection)", text) != null) {
        return Command.CheckNetwork
    }
    return Command.Unknown
}

/** null: no wake phrase. Empty: only the wake phrase. Otherwise the command after it. */
fun afterWakePhrase(heard: String): String? =
    Regex("(?:hey|hi|ok|okay) (?:life|live)\\b[ ,]*(.*)", RegexOption.IGNORE_CASE)
        .matchEntire(heard.trim())?.groupValues?.get(1)
