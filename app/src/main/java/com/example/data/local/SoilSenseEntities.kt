package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.Esp32Device
import com.example.data.model.FarmActivityLog
import com.example.data.model.FarmShareMember
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.data.model.UserProfile
import com.google.firebase.Timestamp
import java.util.Date

@Entity(tableName = "user_profiles")
data class UserProfileEntity(
    @PrimaryKey val userId: String,
    val fullName: String,
    val email: String,
    val farmName: String,
    val location: String,
    val soilType: String,
    val farmScale: String,
    val tempUnit: String,
    val profileCompleted: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long
) {
    fun toModel(): UserProfile = UserProfile(
        id = userId,
        userId = userId,
        fullName = fullName,
        email = email,
        farmName = farmName,
        location = location,
        soilType = soilType,
        farmScale = farmScale,
        tempUnit = tempUnit,
        profileCompleted = profileCompleted,
        createdAt = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null,
        updatedAt = if (updatedAtMs > 0L) Timestamp(Date(updatedAtMs)) else null
    )
}

@Entity(tableName = "soil_plots")
data class SoilPlotEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val cropType: String,
    val soilType: String,
    val areaSqm: Double,
    val moistureMin: Double,
    val moistureMax: Double,
    val phMin: Double,
    val phMax: Double,
    val linkedDeviceId: String?,
    val notes: String?,
    val pumpOn: Boolean,
    val autoIrrigation: Boolean,
    val createdAtMs: Long,
    val updatedAtMs: Long
) {
    fun toModel(): SoilPlot = SoilPlot(
        id = id,
        userId = userId,
        name = name,
        cropType = cropType,
        soilType = soilType,
        areaSqm = areaSqm,
        moistureMin = moistureMin,
        moistureMax = moistureMax,
        phMin = phMin,
        phMax = phMax,
        linkedDeviceId = linkedDeviceId,
        notes = notes,
        pumpOn = pumpOn,
        autoIrrigation = autoIrrigation,
        createdAt = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null,
        updatedAt = if (updatedAtMs > 0L) Timestamp(Date(updatedAtMs)) else null
    )
}

@Entity(tableName = "esp32_devices")
data class Esp32DeviceEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val name: String,
    val connectionType: String,
    val address: String,
    val assignedPlotId: String?,
    val firmwareVersion: String?,
    val batteryPercent: Double,
    val dryCalibrationRaw: Double,
    val wetCalibrationRaw: Double,
    val createdAtMs: Long,
    val updatedAtMs: Long
) {
    fun toModel(): Esp32Device = Esp32Device(
        id = id,
        userId = userId,
        name = name,
        connectionType = connectionType,
        address = address,
        assignedPlotId = assignedPlotId,
        firmwareVersion = firmwareVersion,
        batteryPercent = batteryPercent,
        dryCalibrationRaw = dryCalibrationRaw,
        wetCalibrationRaw = wetCalibrationRaw,
        createdAt = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null,
        updatedAt = if (updatedAtMs > 0L) Timestamp(Date(updatedAtMs)) else null
    )
}

@Entity(tableName = "sensor_readings")
data class SensorReadingEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val plotId: String,
    val deviceId: String?,
    val source: String,
    val moisturePercent: Double,
    val temperatureC: Double,
    val ph: Double,
    val nitrogenPpm: Double,
    val phosphorusPpm: Double,
    val potassiumPpm: Double,
    val batteryPercent: Double?,
    val note: String?,
    val createdAtMs: Long,
    val updatedAtMs: Long
) {
    fun toModel(): SensorReading = SensorReading(
        id = id,
        userId = userId,
        plotId = plotId,
        deviceId = deviceId,
        source = source,
        moisturePercent = moisturePercent,
        temperatureC = temperatureC,
        ph = ph,
        nitrogenPpm = nitrogenPpm,
        phosphorusPpm = phosphorusPpm,
        potassiumPpm = potassiumPpm,
        batteryPercent = batteryPercent,
        note = note,
        createdAt = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null,
        updatedAt = if (updatedAtMs > 0L) Timestamp(Date(updatedAtMs)) else null
    )
}

@Entity(tableName = "farm_activity_logs")
data class FarmActivityLogEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val plotId: String,
    val activityType: String,
    val title: String,
    val quantityLabel: String,
    val durationMinutes: Int,
    val costInr: Double,
    val notes: String?,
    val createdAtMs: Long
) {
    fun toModel(): FarmActivityLog = FarmActivityLog(
        id = id,
        userId = userId,
        plotId = plotId,
        activityType = activityType,
        title = title,
        quantityLabel = quantityLabel,
        durationMinutes = durationMinutes,
        costInr = costInr,
        notes = notes,
        createdAt = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null
    )
}

@Entity(tableName = "farm_share_members")
data class FarmShareMemberEntity(
    @PrimaryKey val id: String,
    val ownerUserId: String,
    val memberEmail: String,
    val memberName: String,
    val role: String,
    val inviteCode: String,
    val createdAtMs: Long
) {
    fun toModel(): FarmShareMember = FarmShareMember(
        id = id,
        ownerUserId = ownerUserId,
        memberEmail = memberEmail,
        memberName = memberName,
        role = role,
        inviteCode = inviteCode,
        createdAt = if (createdAtMs > 0L) Timestamp(Date(createdAtMs)) else null
    )
}

@Entity(tableName = "pending_sync_ops")
data class PendingSyncOpEntity(
    @PrimaryKey(autoGenerate = true) val opId: Long = 0,
    val userId: String,
    val entityType: String, // PROFILE, PLOT, DEVICE, READING, ACTIVITY, SHARE
    val entityId: String,
    val action: String,     // UPSERT, DELETE
    val payloadJson: String,
    val createdAtMs: Long,
    val retryCount: Int = 0
)
