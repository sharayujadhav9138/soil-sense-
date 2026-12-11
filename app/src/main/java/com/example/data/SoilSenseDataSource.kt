package com.example.data

import com.example.data.model.ConnectionType
import com.example.data.model.Esp32Device
import com.example.data.model.FarmActivityLog
import com.example.data.model.FarmActivityType
import com.example.data.model.FarmScale
import com.example.data.model.FarmShareMember
import com.example.data.model.FarmShareRole
import com.example.data.model.ReadingSource
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.data.model.SoilType
import com.example.data.model.TempUnit
import com.example.data.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface SoilSenseDataSource {
    fun observeUserProfile(userId: String): Flow<UserProfile?>

    suspend fun createUserProfile(
        userId: String,
        fullName: String,
        email: String,
        farmName: String,
        location: String,
        soilType: SoilType,
        farmScale: FarmScale,
        tempUnit: TempUnit
    ): Result<Unit>

    fun observePlots(userId: String): Flow<List<SoilPlot>>

    suspend fun createPlot(
        userId: String,
        name: String,
        cropType: String,
        soilType: SoilType,
        areaSqm: Double,
        moistureMin: Double,
        moistureMax: Double,
        phMin: Double,
        phMax: Double,
        notes: String? = null
    ): Result<String>

    suspend fun updatePlot(
        userId: String,
        plotId: String,
        name: String,
        cropType: String,
        soilType: SoilType,
        areaSqm: Double,
        moistureMin: Double,
        moistureMax: Double,
        phMin: Double,
        phMax: Double,
        linkedDeviceId: String? = null,
        notes: String? = null
    ): Result<Unit>

    suspend fun deletePlot(userId: String, plotId: String): Result<Unit>

    fun observeDevices(userId: String): Flow<List<Esp32Device>>

    suspend fun addDevice(
        userId: String,
        name: String,
        connectionType: ConnectionType,
        address: String,
        assignedPlotId: String? = null,
        firmwareVersion: String? = null,
        dryCalibrationRaw: Double = 3200.0,
        wetCalibrationRaw: Double = 1350.0
    ): Result<String>

    suspend fun updateDevice(
        userId: String,
        deviceId: String,
        name: String,
        address: String,
        assignedPlotId: String?,
        batteryPercent: Double,
        firmwareVersion: String? = null,
        dryCalibrationRaw: Double = 3200.0,
        wetCalibrationRaw: Double = 1350.0
    ): Result<Unit>

    suspend fun deleteDevice(userId: String, deviceId: String): Result<Unit>

    fun observeReadings(userId: String): Flow<List<SensorReading>>

    suspend fun addReading(
        userId: String,
        plotId: String,
        source: ReadingSource,
        moisturePercent: Double,
        temperatureC: Double,
        ph: Double,
        nitrogenPpm: Double,
        phosphorusPpm: Double,
        potassiumPpm: Double,
        deviceId: String? = null,
        batteryPercent: Double? = null,
        note: String? = null
    ): Result<String>

    suspend fun deleteReading(userId: String, readingId: String): Result<Unit>

    suspend fun updatePlotIrrigation(
        userId: String,
        plotId: String,
        pumpOn: Boolean,
        autoIrrigation: Boolean
    ): Result<Unit> = Result.success(Unit)

    fun observeActivities(userId: String): Flow<List<FarmActivityLog>> = flowOf(emptyList())

    suspend fun addActivity(
        userId: String,
        plotId: String,
        activityType: FarmActivityType,
        title: String,
        quantityLabel: String,
        durationMinutes: Int,
        costInr: Double,
        notes: String? = null
    ): Result<String> = Result.success("")

    suspend fun deleteActivity(userId: String, logId: String): Result<Unit> = Result.success(Unit)

    fun observeShareMembers(userId: String): Flow<List<FarmShareMember>> = flowOf(emptyList())

    suspend fun addShareMember(
        userId: String,
        memberEmail: String,
        memberName: String,
        role: FarmShareRole
    ): Result<FarmShareMember> = Result.failure(UnsupportedOperationException("Not supported"))

    suspend fun deleteShareMember(userId: String, memberId: String): Result<Unit> = Result.success(Unit)

    fun observePendingSyncCount(userId: String): Flow<Int> = flowOf(0)

    suspend fun flushPendingSync(userId: String): Int = 0
}
