package com.example.assettracker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocation(location: LocationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocations(locations: List<LocationEntity>): List<Long>

    @Query("SELECT * FROM locations WHERE synced = 0 ORDER BY timestamp ASC LIMIT :limit")
    suspend fun getUnsyncedLocations(limit: Int = 100): List<LocationEntity>

    @Query("UPDATE locations SET synced = 1 WHERE id IN (:ids)")
    suspend fun markAsSynced(ids: List<Long>)

    @Query("SELECT * FROM locations ORDER BY timestamp DESC")
    fun getAllLocationsFlow(): Flow<List<LocationEntity>>

    @Query("SELECT * FROM locations ORDER BY timestamp DESC LIMIT 1")
    fun getLatestLocationFlow(): Flow<LocationEntity?>

    @Query("SELECT COUNT(*) FROM locations WHERE synced = 0")
    fun getUnsyncedCountFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM locations")
    fun getTotalCountFlow(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEvent(event: StatusEventEntity)
    @Query("SELECT * FROM status_events ORDER BY timestamp ASC LIMIT 100")
    suspend fun pendingEvents(): List<StatusEventEntity>
    @Query("DELETE FROM status_events WHERE uuid IN (:ids)")
    suspend fun deleteEvents(ids: List<String>)
    @Query("DELETE FROM status_events WHERE type = 'HEARTBEAT'")
    suspend fun deleteHeartbeats()
    @Query("DELETE FROM locations WHERE synced = 1 AND timestamp < :beforeTimestamp")
    suspend fun deleteOldSyncedLocations(beforeTimestamp: Long): Int
}
