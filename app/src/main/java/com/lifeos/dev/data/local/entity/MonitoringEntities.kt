package com.lifeos.dev.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "endpoints")
data class EndpointEntity(
    @PrimaryKey val id: String,
    val name: String,
    val url: String,
    val state: String,
    val lastMillis: Long,
    val lastCheckedAt: Long?
)

@Entity(tableName = "checks")
data class CheckEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val endpointId: String,
    val state: String,
    val millis: Long,
    val checkedAt: Long
)
