package com.lifeos.dev.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.lifeos.dev.data.local.entity.CheckEntity
import com.lifeos.dev.data.local.entity.EndpointEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MonitoringDao {
    @Query("SELECT * FROM endpoints ORDER BY name")
    fun observeEndpoints(): Flow<List<EndpointEntity>>

    @Query("SELECT * FROM endpoints")
    suspend fun endpoints(): List<EndpointEntity>

    @Query("SELECT * FROM checks WHERE endpointId = :id ORDER BY id DESC LIMIT 10")
    fun observeHistory(id: String): Flow<List<CheckEntity>>

    @Upsert
    suspend fun save(endpoint: EndpointEntity)

    @Insert
    suspend fun insert(check: CheckEntity)

    /** Does nothing if the endpoint was removed while it was being checked. */
    @Query("UPDATE endpoints SET state = :state, lastMillis = :millis, lastCheckedAt = :at WHERE id = :id")
    suspend fun update(id: String, state: String, millis: Long, at: Long): Int

    @Query(
        "DELETE FROM checks WHERE endpointId = :id AND id NOT IN " +
                "(SELECT id FROM checks WHERE endpointId = :id ORDER BY id DESC LIMIT 50)"
    )
    suspend fun prune(id: String)

    @Transaction
    suspend fun record(check: CheckEntity) {
        if (update(check.endpointId, check.state, check.millis, check.checkedAt) == 0) return
        insert(check)
        prune(check.endpointId)
    }

    @Query("DELETE FROM endpoints WHERE id = :id")
    suspend fun deleteEndpoint(id: String)

    @Query("DELETE FROM checks WHERE endpointId = :id")
    suspend fun deleteChecks(id: String)

    @Transaction
    suspend fun remove(id: String) {
        deleteChecks(id)
        deleteEndpoint(id)
    }
}
