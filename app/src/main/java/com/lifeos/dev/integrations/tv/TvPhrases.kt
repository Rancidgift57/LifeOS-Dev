package com.lifeos.dev.integrations.tv

/** Allowlisted TV phrases. Power off works only with the explicit confirmation phrase. */
fun tvCommand(input: String): TvCommand? {
    val text = input.lowercase().trim().trimEnd('.', '!', '?')
        .replace("television", "tv").replace(Regex("\\b(the|my) "), "").replace(Regex("\\s+"), " ")
    return when (text) {
        "tv volume up", "increase tv volume", "turn up tv volume", "turn up volume on tv" -> TvCommand.VOLUME_UP
        "tv volume down", "decrease tv volume", "turn down tv volume", "turn down volume on tv" -> TvCommand.VOLUME_DOWN
        "mute tv" -> TvCommand.MUTE
        "unmute tv" -> TvCommand.UNMUTE
        "go home on tv", "tv home" -> TvCommand.HOME
        "tv back", "go back on tv" -> TvCommand.BACK
        "press ok on tv", "tv ok" -> TvCommand.OK
        "pause tv" -> TvCommand.PAUSE
        "resume tv", "play tv" -> TvCommand.PLAY
        "confirm turn off tv" -> TvCommand.POWER_OFF
        else -> null
    }
}
