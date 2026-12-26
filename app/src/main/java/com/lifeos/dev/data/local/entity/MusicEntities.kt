package com.lifeos.dev.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "music_tracks")
data class MusicTrackEntity(
    @PrimaryKey val trackKey: String,
    val title: String,
    val artist: String,
    val listenedMs: Long,
    val sessions: Int,
    val score: Double,
    val skips: Int,
    val replays: Int,
    val lastPlayedAt: Long,
    val lastSlot: Int
)
