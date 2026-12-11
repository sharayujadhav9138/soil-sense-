package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SoilSenseDao {

    // --- Profile ---
    @Query("SELECT * FROM user_profiles WHERE userId = :userId LIMIT 1")
    fun observeProfile(userId: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profiles WHERE userId = :userId LIMIT 1")
    suspend fun getProfileOnce(userId: String): UserProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfileEntity)

    // --- Plots ---
    @Query("SELECT * FROM soil_plots WHERE userId = :userId ORDER BY createdAtMs DESC")
    fun observePlots(userId: String): Flow<List<SoilPlotEntity>>

    @Query("SELECT * FROM soil_plots WHERE userId = :userId ORDER BY createdAtMs DESC")
    suspend fun getPlotsOnce(userId: String): List<SoilPlotEntity>

    @Query("SELECT * FROM soil_plots WHERE id = :plotId LIMIT 1")
    suspend fun getPlotById(plotId: String): SoilPlotEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlot(plot: SoilPlotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlots(plots: List<SoilPlotEntity>)

    @Query("DELETE FROM soil_plots WHERE userId = :userId AND id = :plotId")
    suspend fun deletePlot(userId: String, plotId: String)

    @Query("DELETE FROM soil_plots WHERE userId = :userId")
    suspend fun clearPlotsForUser(userId: String)

    // --- Devices ---
    @Query("SELECT * FROM esp32_devices WHERE userId = :userId ORDER BY updatedAtMs DESC, createdAtMs DESC")
    fun observeDevices(userId: String): Flow<List<Esp32DeviceEntity>>

    @Query("SELECT * FROM esp32_devices WHERE userId = :userId ORDER BY updatedAtMs DESC, createdAtMs DESC")
    suspend fun getDevicesOnce(userId: String): List<Esp32DeviceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevice(device: Esp32DeviceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDevices(devices: List<Esp32DeviceEntity>)

    @Query("DELETE FROM esp32_devices WHERE userId = :userId AND id = :deviceId")
    suspend fun deleteDevice(userId: String, deviceId: String)

    @Query("DELETE FROM esp32_devices WHERE userId = :userId")
    suspend fun clearDevicesForUser(userId: String)

    // --- Readings ---
    @Query("SELECT * FROM sensor_readings WHERE userId = :userId ORDER BY createdAtMs DESC")
    fun observeReadings(userId: String): Flow<List<SensorReadingEntity>>

    @Query("SELECT * FROM sensor_readings WHERE userId = :userId ORDER BY createdAtMs DESC")
    suspend fun getReadingsOnce(userId: String): List<SensorReadingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReading(reading: SensorReadingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReadings(readings: List<SensorReadingEntity>)

    @Query("DELETE FROM sensor_readings WHERE userId = :userId AND id = :readingId")
    suspend fun deleteReading(userId: String, readingId: String)

    @Query("DELETE FROM sensor_readings WHERE userId = :userId")
    suspend fun clearReadingsForUser(userId: String)

    // --- Farm Activity Logs ---
    @Query("SELECT * FROM farm_activity_logs WHERE userId = :userId ORDER BY createdAtMs DESC")
    fun observeActivities(userId: String): Flow<List<FarmActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActivity(log: FarmActivityLogEntity)

    @Query("DELETE FROM farm_activity_logs WHERE userId = :userId AND id = :logId")
    suspend fun deleteActivity(userId: String, logId: String)

    // --- Farm Share Members ---
    @Query("SELECT * FROM farm_share_members WHERE ownerUserId = :ownerUserId ORDER BY createdAtMs DESC")
    fun observeShareMembers(ownerUserId: String): Flow<List<FarmShareMemberEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShareMember(member: FarmShareMemberEntity)

    @Query("DELETE FROM farm_share_members WHERE ownerUserId = :ownerUserId AND id = :memberId")
    suspend fun deleteShareMember(ownerUserId: String, memberId: String)

    // --- Offline Sync Queue ---
    @Query("SELECT COUNT(*) FROM pending_sync_ops WHERE userId = :userId")
    fun observePendingSyncCount(userId: String): Flow<Int>

    @Query("SELECT * FROM pending_sync_ops WHERE userId = :userId ORDER BY opId ASC")
    suspend fun getPendingSyncOps(userId: String): List<PendingSyncOpEntity>

    @Query("SELECT * FROM pending_sync_ops ORDER BY opId ASC")
    suspend fun getAllPendingSyncOps(): List<PendingSyncOpEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueSyncOp(op: PendingSyncOpEntity)

    @Query("DELETE FROM pending_sync_ops WHERE opId = :opId")
    suspend fun deleteSyncOp(opId: Long)

    @Query("UPDATE pending_sync_ops SET retryCount = retryCount + 1 WHERE opId = :opId")
    suspend fun incrementRetryCount(opId: Long)
}
