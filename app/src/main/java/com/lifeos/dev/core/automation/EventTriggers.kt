package com.lifeos.dev.core.automation

import androidx.sqlite.db.SupportSQLiteDatabase

/** SQLite triggers record an event in the same transaction as the change that caused it. */
fun createEventTriggers(db: SupportSQLiteDatabase) {
    fun trigger(name: String, on: String, condition: String, type: Trigger) = db.execSQL(
        "CREATE TRIGGER IF NOT EXISTS $name AFTER $on WHEN $condition BEGIN " +
                "INSERT INTO events (type, subject, createdAt, status, attempts, result) VALUES " +
                "('${type.name}', NEW.title, strftime('%s','now') * 1000, 'PENDING', 0, ''); END"
    )
    trigger("note_created", "INSERT ON notes", "1", Trigger.NOTE_CREATED)
    trigger("task_created", "INSERT ON tasks", "NEW.category != 'automation'", Trigger.TASK_CREATED)
    trigger(
        "task_completed", "UPDATE ON tasks",
        "OLD.status != 'COMPLETED' AND NEW.status = 'COMPLETED' AND NEW.category != 'automation'",
        Trigger.TASK_COMPLETED
    )
}
