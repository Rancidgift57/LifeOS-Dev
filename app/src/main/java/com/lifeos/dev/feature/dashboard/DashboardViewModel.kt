package com.lifeos.dev.feature.dashboard

import androidx.lifecycle.ViewModel
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DashboardUiState(val greeting: String, val date: String)

fun greetingFor(hour: Int): String = when (hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

private fun currentState(): DashboardUiState {
    val now = LocalDateTime.now()
    return DashboardUiState(
        greeting = greetingFor(now.hour),
        date = now.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))
    )
}

class DashboardViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(currentState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    /** Called on resume so the date does not go stale. */
    fun refresh() {
        _uiState.value = currentState()
    }
}
