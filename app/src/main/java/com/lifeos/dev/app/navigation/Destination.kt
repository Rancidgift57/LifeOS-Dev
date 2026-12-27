package com.lifeos.dev.app.navigation

enum class Destination(val route: String, val title: String) {
    DASHBOARD("dashboard", "LifeOS Dev"),
    NOTES("notes", "Notes"),
    REMINDERS("reminders", "Reminders"),
    TASKS("tasks", "Tasks"),
    KNOWLEDGE("knowledge", "Knowledge"),
    ASSISTANT("assistant", "Assistant"),
    MUSIC("music", "Music"),
    TV("tv", "TV remote"),
    DEVOPS("devops", "DevOps"),
    AUTOMATION("automation", "Automation"),
    MONITORING("monitoring", "Service health"),
    SETTINGS("settings", "Settings")
}
