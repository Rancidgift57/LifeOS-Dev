package com.lifeos.dev.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.lifeos.dev.core.automation.Action
import com.lifeos.dev.core.automation.matches
import com.lifeos.dev.data.local.entity.EventEntity
import com.lifeos.dev.data.local.entity.RuleEntity
import com.lifeos.dev.data.local.entity.TaskEntity
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Dao
interface AutomationDao {
    @Query("SELECT * FROM rules ORDER BY `trigger`")
    fun observeRules(): Flow<List<RuleEntity>>

    @Query("SELECT * FROM rules WHERE enabled = 1")
    suspend fun enabledRules(): List<RuleEntity>

    @Upsert
    suspend fun saveRule(rule: RuleEntity)

    @Query("DELETE FROM rules WHERE id = :id")
    suspend fun deleteRule(id: String)

    @Query("SELECT COUNT(*) FROM events WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT * FROM events WHERE status = 'PENDING' ORDER BY id")
    suspend fun pending(): List<EventEntity>

    @Query("SELECT * FROM events ORDER BY id DESC LIMIT 20")
    fun observeHistory(): Flow<List<EventEntity>>

    @Query("SELECT status FROM events WHERE id = :id")
    suspend fun status(id: Long): String?

    @Insert
    suspend fun insertEvent(event: EventEntity)

    @Insert
    suspend fun insertTask(task: TaskEntity)

    @Query("UPDATE events SET status = 'DONE', result = :result WHERE id = :id")
    suspend fun markDone(id: Long, result: String)

    /** The third failure parks the event as FAILED. */
    @Query(
        "UPDATE events SET status = CASE WHEN attempts >= 2 THEN 'FAILED' ELSE 'PENDING' END, " +
                "attempts = attempts + 1 WHERE id = :id"
    )
    suspend fun markFailure(id: Long)

    /** Actions and completion commit together, so an event cannot create a task twice. */
    @Transaction
    suspend fun process(event: EventEntity, now: Long, goIds: Set<String>?): List<String> {
        if (status(event.id) != "PENDING") return emptyList()
        val notices = mutableListOf<String>()
        var count = 0
        enabledRules().filter { goIds?.contains(it.id) ?: matches(it, event.type, event.subject) }.forEach { rule ->
            if (rule.action == Action.CREATE_TASK.name) {
                // The "automation" category does not raise events, which prevents loops
                insertTask(
                    TaskEntity(
                        UUID.randomUUID().toString(), rule.actionText, "From: ${event.subject}",
                        "automation", "MEDIUM", "PENDING", null, now, now
                    )
                )
            } else {
                notices.add("${rule.actionText}: ${event.subject}")
            }
            saveRule(rule.copy(lastRunAt = now))
            count++
        }
        markDone(event.id, "$count rule(s) ran" + if (goIds != null) " (Go)" else "")
        return notices
    }
}
