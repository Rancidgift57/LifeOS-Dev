package com.lifeos.dev.core.automation

import com.lifeos.dev.data.local.entity.RuleEntity

enum class Trigger(val label: String) {
    NOTE_CREATED("Note created"),
    TASK_CREATED("Task created"),
    TASK_COMPLETED("Task completed"),
    BUILD_FAILED("Jenkins build failed")
}

/** Only allowlisted local actions. Nothing here deletes data or uses the network. */
enum class Action(val label: String) { CREATE_TASK("Create task"), NOTIFY("Notify me") }

fun matches(rule: RuleEntity, type: String, subject: String) =
    rule.enabled && rule.trigger == type && subject.contains(rule.containsText.trim(), ignoreCase = true)
