package com.lifeos.dev.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.lifeos.dev.data.local.entity.MusicTrackEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MusicDao {
    @Query("SELECT * FROM music_tracks ORDER BY lastPlayedAt DESC")
    fun observeTracks(): Flow<List<MusicTrackEntity>>

    @Query("SELECT * FROM music_tracks WHERE trackKey = :key")
    suspend fun track(key: String): MusicTrackEntity?

    @Upsert
    suspend fun save(track: MusicTrackEntity)

    @Query("DELETE FROM music_tracks")
    suspend fun clear()
}
