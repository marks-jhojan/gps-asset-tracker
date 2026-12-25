package com.example.assettracker.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "locations",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["synced"]),
        Index(value = ["timestamp"])
    ]
)
data class LocationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val uuid: String,
    val deviceId: String,
    val deviceModel: String,
    val androidVersion: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val speed: Float,
    val bearing: Float,
    val altitude: Double = 0.0,
    val batteryLevel: Int,
    val isCharging: Boolean,
    val networkType: String,
    val provider: String,
    val timestamp: Long,
    val synced: Boolean = false
)
