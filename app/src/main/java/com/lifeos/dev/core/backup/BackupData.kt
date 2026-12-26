package com.lifeos.dev.core.backup

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.lifeos.dev.core.database.AppDatabase
import com.lifeos.dev.core.monitoring.scheduleHealthChecks
import com.lifeos.dev.core.notifications.ReminderScheduler
import com.lifeos.dev.data.repository.ReminderRepositoryImpl
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

// Tokens, API keys, caches and history are deliberately not included
private val TABLES = listOf("notes", "tasks", "reminders", "knowledge", "rules", "endpoints")

fun exportData(context: Context): JSONObject {
    val db = AppDatabase.get(context)
    val tables = JSONObject()
    var version = 0
    db.runInTransaction { // one consistent snapshot
        val sql = db.openHelper.writableDatabase
        version = sql.version
        TABLES.forEach { table ->
            val rows = JSONArray()
            sql.query("SELECT * FROM $table").use { cursor ->
                while (cursor.moveToNext()) {
                    val row = JSONObject()
                    for (i in 0 until cursor.columnCount) {
                        row.put(
                            cursor.getColumnName(i),
                            when (cursor.getType(i)) {
                                Cursor.FIELD_TYPE_NULL -> JSONObject.NULL
                                Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(i)
                                else -> cursor.getString(i)
                            }
                        )
                    }
                    rows.put(row)
                }
            }
            tables.put(table, rows)
        }
    }
    return JSONObject().put("schema", version).put("created", System.currentTimeMillis()).put("tables", tables)
}

/** Replaces the current data. Any error rolls the whole restore back. */
suspend fun restoreData(context: Context, backup: JSONObject) {
    val db = AppDatabase.get(context)
    val reminders = ReminderRepositoryImpl(db.reminderDao())
    val oldReminders = reminders.observeReminders().first()
    val tables = backup.getJSONObject("tables")
    db.runInTransaction {
        val sql = db.openHelper.writableDatabase
        require(backup.getInt("schema") <= sql.version) { "This backup is from a newer app version." }
        TABLES.forEach { table ->
            val columns = mutableSetOf<String>()
            sql.query("PRAGMA table_info($table)").use {
                while (it.moveToNext()) columns.add(it.getString(1))
            }
            sql.execSQL("DELETE FROM $table")
            val rows = tables.getJSONArray(table)
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val values = ContentValues()
                row.keys().forEach { key ->
                    require(key in columns) { "Unknown field in backup." }
                    when (val value = row.get(key)) {
                        JSONObject.NULL -> values.putNull(key)
                        is Number -> values.put(key, value.toLong())
                        else -> values.put(key, value.toString())
                    }
                }
                sql.insert(table, SQLiteDatabase.CONFLICT_ABORT, values)
            }
        }
        sql.execSQL("DELETE FROM checks")
        // Restored rows must not trigger automation rules
        sql.execSQL("DELETE FROM events")
    }
    val scheduler = ReminderScheduler(context)
    oldReminders.forEach { scheduler.cancel(it.id) }
    val now = System.currentTimeMillis()
    reminders.observeReminders().first().filter { it.scheduledAt > now }.forEach(scheduler::schedule)
    scheduleHealthChecks(context, db.monitoringDao().endpoints().isNotEmpty())
}
