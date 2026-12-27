package com.lifeos.dev.core.backup

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.lifeos.dev.core.database.AppDatabase
import org.json.JSONObject

enum class Merge { ADD, REPLACE, KEEP, KEEP_BOTH }

/** Never loses an edit: if both sides changed since the last merge, both versions survive. */
fun decide(localAt: Long?, remoteAt: Long, same: Boolean, lastMerge: Long) = when {
    localAt == null -> Merge.ADD
    same -> Merge.KEEP
    localAt > lastMerge && remoteAt > lastMerge -> Merge.KEEP_BOTH
    remoteAt > localAt -> Merge.REPLACE
    else -> Merge.KEEP
}

private fun values(row: JSONObject, columns: Set<String>) = ContentValues().apply {
    row.keys().forEach { key ->
        require(key in columns) { "Unknown field in backup." }
        when (val v = row.get(key)) {
            JSONObject.NULL -> putNull(key)
            is Number -> put(key, v.toLong())
            else -> put(key, v.toString())
        }
    }
}

private fun SupportSQLiteDatabase.columns(table: String) = buildSet {
    query("PRAGMA table_info($table)").use { while (it.moveToNext()) add(it.getString(1)) }
}

/** Adds and updates only. Deletions are not copied between devices. */
fun mergeData(context: Context, backup: JSONObject): String {
    val db = AppDatabase.get(context)
    val prefs = context.getSharedPreferences("merge", Context.MODE_PRIVATE)
    val lastMerge = prefs.getLong("at", 0)
    var added = 0
    var updated = 0
    var copies = 0
    db.runInTransaction {
        val sql = db.openHelper.writableDatabase
        require(backup.getInt("schema") <= sql.version) { "This backup is from a newer app version." }
        val lastEvent = sql.query("SELECT IFNULL(MAX(id), 0) FROM events").use { it.moveToFirst(); it.getLong(0) }
        val tables = backup.getJSONObject("tables")
        listOf("notes", "tasks", "knowledge", "reminders", "rules", "endpoints").forEach { table ->
            val columns = sql.columns(table)
            val rows = tables.getJSONArray(table)
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val id = row.getString("id")
                val versioned = "updatedAt" in columns
                var localAt: Long? = null
                var same = true
                sql.query("SELECT * FROM $table WHERE id = ?", arrayOf<Any>(id)).use { c ->
                    if (c.moveToFirst()) {
                        localAt = if (versioned) c.getLong(c.getColumnIndexOrThrow("updatedAt")) else 0L
                        if (versioned) {
                            same = c.columnNames.filter { it != "createdAt" && it != "updatedAt" }.all { name ->
                                val index = c.getColumnIndexOrThrow(name)
                                if (c.isNull(index)) row.isNull(name) else c.getString(index) == row.optString(name)
                            }
                        }
                    }
                }
                when (decide(localAt, row.optLong("updatedAt"), same, lastMerge)) {
                    Merge.ADD -> { sql.insert(table, SQLiteDatabase.CONFLICT_ABORT, values(row, columns)); added++ }
                    Merge.REPLACE -> { sql.insert(table, SQLiteDatabase.CONFLICT_REPLACE, values(row, columns)); updated++ }
                    Merge.KEEP_BOTH -> {
                        // A repeatable id stops the same file creating a second copy
                        val copy = JSONObject(row.toString())
                            .put("id", "$id-copy-${row.optLong("updatedAt")}")
                            .put("title", row.getString("title") + " (other device)")
                        if (sql.insert(table, SQLiteDatabase.CONFLICT_IGNORE, values(copy, columns)) != -1L) copies++
                    }
                    Merge.KEEP -> Unit
                }
            }
        }
        // Merged rows must not trigger automation rules
        sql.execSQL("DELETE FROM events WHERE id > $lastEvent")
    }
    prefs.edit().putLong("at", System.currentTimeMillis()).apply()
    return "Merged: $added added, $updated updated, $copies conflict copies."
}
