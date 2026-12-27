package com.lifeos.dev.feature.assistant

import android.app.Application
import android.database.sqlite.SQLiteException
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lifeos.dev.core.security.AiSettings
import com.lifeos.dev.integrations.ai.*
import kotlinx.coroutines.launch

private const val HELP = "Try: create note about Jenkins · show my notes · search Docker · " +
        "create task renew domain · complete task renew domain · show pending tasks · " +
        "remind me to stretch in 10 minutes · show today's reminders"

class AssistantViewModel(app: Application) : AndroidViewModel(app) {
    private val executor = CommandExecutor(app)

    /** Kept in memory only. */
    val messages = mutableStateListOf(HELP)

    private val aiSettings = AiSettings(app)

    /** A question the person may choose to send to cloud AI. */
    var pending by mutableStateOf<String?>(null)
        private set

    fun askAi() {
        val question = pending ?: return
        pending = null
        messages.add("Asking cloud AI…")
        viewModelScope.launch {
            val key = aiSettings.apiKey()
            messages.add(
                if (key == null) "Add an API key in Settings first."
                else {
                    val provider: AiProvider =
                        OpenAiCompatibleProvider(aiSettings.endpoint, aiSettings.model, key)
                    when (val answer = provider.generateResponse(AiRequest(question))) {
                        is AiResponse.Success -> "AI: ${answer.text}\n(${answer.totalTokens} tokens)"
                        is AiResponse.Failure -> answer.message
                    }
                }
            )
        }
    }

    fun submit(text: String) {
        if (text.isBlank()) return
        messages.add("You: ${text.trim()}")
        viewModelScope.launch {
            val reply = try {
                val command = parseCommand(text)
                pending = if (command == Command.Unknown && !CommandExecutor.awaitingAnswer) text.trim() else null
                executor.execute(command, text.trim())
            } catch (e: SQLiteException) {
                "The database operation failed."
            } catch (e: SecurityException) {
                "A permission is missing from the app manifest."
            }
            messages.add(reply)
        }
    }

    fun clear() {
        messages.clear()
        pending = null
        messages.add(HELP)
    }
}
