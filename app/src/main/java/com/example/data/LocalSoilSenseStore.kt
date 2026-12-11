package com.example.data

import android.content.Context
import com.example.data.model.ConnectionType
import com.example.data.model.Esp32Device
import com.example.data.model.FarmScale
import com.example.data.model.ReadingSource
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.data.model.SoilType
import com.example.data.model.TempUnit
import com.example.data.model.UserProfile
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.UUID

/**
 * Real, file-backed on-device repository implementing [SoilSenseDataSource].
 * Enables full SoilSense functionality (account setup, plots, ESP32 BLE/Wi-Fi devices,
 * readings, charts, and agronomy insights) even when offline or before Firebase is configured.
 */
class LocalSoilSenseStore(context: Context) : SoilSenseDataSource {

    private val storageFile = File(context.applicationContext.filesDir, FILE_NAME)
    private val mutex = Mutex()

    private val profileFlow = MutableStateFlow<UserProfile?>(null)
    private val plotsFlow = MutableStateFlow<List<SoilPlot>>(emptyList())
    private val devicesFlow = MutableStateFlow<List<Esp32Device>>(emptyList())
    private val readingsFlow = MutableStateFlow<List<SensorReading>>(emptyList())

    init {
        loadFromDiskLocked()
    }

    override fun observeUserProfile(userId: String): Flow<UserProfile?> =
        profileFlow.map { profile -> profile?.takeIf { it.userId == userId || userId == LOCAL_USER_ID } }

    override suspend fun createUserProfile(
        userId: String,
        fullName: String,
        email: String,
        farmName: String,
        location: String,
        soilType: SoilType,
        farmScale: FarmScale,
        tempUnit: TempUnit
    ): Result<Unit> = runCatching {
        val cleanName = fullName.trim().take(80)
        val cleanFarm = farmName.trim().take(100)
        val cleanEmail = email.trim().take(120)
        val cleanLocation = location.trim().take(120)
        require(cleanName.isNotEmpty()) { "Full name is required." }
        require(cleanFarm.isNotEmpty()) { "Farm or garden name is required." }

        mutex.withLock {
            val now = Timestamp(Date())
            val existing = profileFlow.value
            profileFlow.value = UserProfile(
                id = userId,
                userId = userId,
                fullName = cleanName,
                email = cleanEmail.ifBlank { existing?.email ?: "Local Farm Workspace" },
                farmName = cleanFarm,
                location = cleanLocation,
                soilType = soilType.name,
                farmScale = farmScale.name,
                tempUnit = tempUnit.name,
                profileCompleted = true,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            saveToDiskLocked()
        }
    }

    override fun observePlots(userId: String): Flow<List<SoilPlot>> = plotsFlow

    override suspend fun createPlot(
        userId: String,
        name: String,
        cropType: String,
        soilType: SoilType,
        areaSqm: Double,
        moistureMin: Double,
        moistureMax: Double,
        phMin: Double,
        phMax: Double,
        notes: String?
    ): Result<String> = runCatching {
        val cleanName = name.trim().take(80)
        val cleanCrop = cropType.trim().take(60)
        require(cleanName.isNotEmpty()) { "Plot name is required." }
        require(cleanCrop.isNotEmpty()) { "Crop type is required." }
        val safeArea = areaSqm.coerceIn(0.0, 10_000_000.0)
        val safeMMin = moistureMin.coerceIn(0.0, 100.0)
        val safeMMax = moistureMax.coerceIn(safeMMin, 100.0)
        val safePhMin = phMin.coerceIn(0.0, 14.0)
        val safePhMax = phMax.coerceIn(safePhMin, 14.0)

        mutex.withLock {
            val id = "plot_${UUID.randomUUID().toString().take(8)}"
            val now = Timestamp(Date())
            val newPlot = SoilPlot(
                id = id,
                userId = userId,
                name = cleanName,
                cropType = cleanCrop,
                soilType = soilType.name,
                areaSqm = safeArea,
                moistureMin = safeMMin,
                moistureMax = safeMMax,
                phMin = safePhMin,
                phMax = safePhMax,
                linkedDeviceId = null,
                notes = notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                createdAt = now,
                updatedAt = now
            )
            plotsFlow.value = listOf(newPlot) + plotsFlow.value
            saveToDiskLocked()
            id
        }
    }

    override suspend fun updatePlot(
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
        linkedDeviceId: String?,
        notes: String?
    ): Result<Unit> = runCatching {
        require(plotId.isNotBlank()) { "Plot ID cannot be blank." }
        val cleanName = name.trim().take(80)
        val cleanCrop = cropType.trim().take(60)
        require(cleanName.isNotEmpty()) { "Plot name is required." }
        require(cleanCrop.isNotEmpty()) { "Crop type is required." }
        val safeArea = areaSqm.coerceIn(0.0, 10_000_000.0)
        val safeMMin = moistureMin.coerceIn(0.0, 100.0)
        val safeMMax = moistureMax.coerceIn(safeMMin, 100.0)
        val safePhMin = phMin.coerceIn(0.0, 14.0)
        val safePhMax = phMax.coerceIn(safePhMin, 14.0)

        mutex.withLock {
            val now = Timestamp(Date())
            plotsFlow.value = plotsFlow.value.map { plot ->
                if (plot.id == plotId) {
                    plot.copy(
                        name = cleanName,
                        cropType = cleanCrop,
                        soilType = soilType.name,
                        areaSqm = safeArea,
                        moistureMin = safeMMin,
                        moistureMax = safeMMax,
                        phMin = safePhMin,
                        phMax = safePhMax,
                        linkedDeviceId = linkedDeviceId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
                        notes = notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                        updatedAt = now
                    )
                } else {
                    plot
                }
            }
            saveToDiskLocked()
        }
    }

    override suspend fun deletePlot(userId: String, plotId: String): Result<Unit> = runCatching {
        require(plotId.isNotBlank()) { "Plot ID cannot be blank." }
        mutex.withLock {
            plotsFlow.value = plotsFlow.value.filterNot { it.id == plotId }
            saveToDiskLocked()
        }
    }

    override fun observeDevices(userId: String): Flow<List<Esp32Device>> = devicesFlow

    override suspend fun addDevice(
        userId: String,
        name: String,
        connectionType: ConnectionType,
        address: String,
        assignedPlotId: String?,
        firmwareVersion: String?,
        dryCalibrationRaw: Double,
        wetCalibrationRaw: Double
    ): Result<String> = runCatching {
        val cleanName = name.trim().take(80)
        val cleanAddress = address.trim().take(200)
        require(cleanName.isNotEmpty()) { "Device name is required." }
        require(cleanAddress.isNotEmpty()) { "Device address or endpoint is required." }

        mutex.withLock {
            val id = "dev_${UUID.randomUUID().toString().take(8)}"
            val now = Timestamp(Date())
            val newDevice = Esp32Device(
                id = id,
                userId = userId,
                name = cleanName,
                connectionType = connectionType.name,
                address = cleanAddress,
                assignedPlotId = assignedPlotId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
                firmwareVersion = firmwareVersion?.trim()?.take(40)?.takeIf { it.isNotEmpty() },
                batteryPercent = 100.0,
                dryCalibrationRaw = dryCalibrationRaw.coerceIn(0.0, 4095.0),
                wetCalibrationRaw = wetCalibrationRaw.coerceIn(0.0, 4095.0),
                createdAt = now,
                updatedAt = now
            )
            devicesFlow.value = listOf(newDevice) + devicesFlow.value
            saveToDiskLocked()
            id
        }
    }

    override suspend fun updateDevice(
        userId: String,
        deviceId: String,
        name: String,
        address: String,
        assignedPlotId: String?,
        batteryPercent: Double,
        firmwareVersion: String?,
        dryCalibrationRaw: Double,
        wetCalibrationRaw: Double
    ): Result<Unit> = runCatching {
        require(deviceId.isNotBlank()) { "Device ID cannot be blank." }
        val cleanName = name.trim().take(80)
        val cleanAddress = address.trim().take(200)
        require(cleanName.isNotEmpty()) { "Device name is required." }
        require(cleanAddress.isNotEmpty()) { "Device address is required." }

        mutex.withLock {
            val now = Timestamp(Date())
            devicesFlow.value = devicesFlow.value.map { dev ->
                if (dev.id == deviceId) {
                    dev.copy(
                        name = cleanName,
                        address = cleanAddress,
                        assignedPlotId = assignedPlotId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
                        firmwareVersion = firmwareVersion?.trim()?.take(40)?.takeIf { it.isNotEmpty() },
                        batteryPercent = batteryPercent.coerceIn(0.0, 100.0),
                        dryCalibrationRaw = dryCalibrationRaw.coerceIn(0.0, 4095.0),
                        wetCalibrationRaw = wetCalibrationRaw.coerceIn(0.0, 4095.0),
                        updatedAt = now
                    )
                } else {
                    dev
                }
            }.sortedByDescending { (it.updatedAt ?: it.createdAt)?.toDate()?.time ?: 0L }
            saveToDiskLocked()
        }
    }

    override suspend fun deleteDevice(userId: String, deviceId: String): Result<Unit> = runCatching {
        require(deviceId.isNotBlank()) { "Device ID cannot be blank." }
        mutex.withLock {
            devicesFlow.value = devicesFlow.value.filterNot { it.id == deviceId }
            saveToDiskLocked()
        }
    }

    override fun observeReadings(userId: String): Flow<List<SensorReading>> = readingsFlow

    override suspend fun addReading(
        userId: String,
        plotId: String,
        source: ReadingSource,
        moisturePercent: Double,
        temperatureC: Double,
        ph: Double,
        nitrogenPpm: Double,
        phosphorusPpm: Double,
        potassiumPpm: Double,
        deviceId: String?,
        batteryPercent: Double?,
        note: String?
    ): Result<String> = runCatching {
        require(plotId.isNotBlank()) { "A valid plot must be selected for this reading." }
        mutex.withLock {
            val id = "read_${UUID.randomUUID().toString().take(8)}"
            val now = Timestamp(Date())
            val reading = SensorReading(
                id = id,
                userId = userId,
                plotId = plotId.trim(),
                deviceId = deviceId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
                source = source.name,
                moisturePercent = moisturePercent.coerceIn(0.0, 100.0),
                temperatureC = temperatureC.coerceIn(-40.0, 85.0),
                ph = ph.coerceIn(0.0, 14.0),
                nitrogenPpm = nitrogenPpm.coerceIn(0.0, 2000.0),
                phosphorusPpm = phosphorusPpm.coerceIn(0.0, 2000.0),
                potassiumPpm = potassiumPpm.coerceIn(0.0, 2000.0),
                batteryPercent = batteryPercent?.coerceIn(0.0, 100.0),
                note = note?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
                createdAt = now,
                updatedAt = now
            )
            readingsFlow.value = listOf(reading) + readingsFlow.value
            saveToDiskLocked()
            id
        }
    }

    override suspend fun deleteReading(userId: String, readingId: String): Result<Unit> = runCatching {
        require(readingId.isNotBlank()) { "Reading ID cannot be blank." }
        mutex.withLock {
            readingsFlow.value = readingsFlow.value.filterNot { it.id == readingId }
            saveToDiskLocked()
        }
    }

    private fun loadFromDiskLocked() {
        if (!storageFile.exists()) return
        runCatching {
            val root = JSONObject(storageFile.readText())
            root.optJSONObject("profile")?.let { obj ->
                profileFlow.value = UserProfile(
                    id = obj.optString("id", LOCAL_USER_ID),
                    userId = obj.optString("userId", LOCAL_USER_ID),
                    fullName = obj.optString("fullName", ""),
                    email = obj.optString("email", ""),
                    farmName = obj.optString("farmName", ""),
                    location = obj.optString("location", ""),
                    soilType = obj.optString("soilType", SoilType.LOAM.name),
                    farmScale = obj.optString("farmScale", FarmScale.HOME_GARDEN.name),
                    tempUnit = obj.optString("tempUnit", TempUnit.CELSIUS.name),
                    profileCompleted = obj.optBoolean("profileCompleted", false),
                    createdAt = timestampFromMillis(obj.optLong("createdAtMs", 0L)),
                    updatedAt = timestampFromMillis(obj.optLong("updatedAtMs", 0L))
                )
            }

            val plotsArr = root.optJSONArray("plots") ?: JSONArray()
            val loadedPlots = buildList {
                for (i in 0 until plotsArr.length()) {
                    val obj = plotsArr.optJSONObject(i) ?: continue
                    add(
                        SoilPlot(
                            id = obj.optString("id"),
                            userId = obj.optString("userId", LOCAL_USER_ID),
                            name = obj.optString("name"),
                            cropType = obj.optString("cropType"),
                            soilType = obj.optString("soilType", SoilType.LOAM.name),
                            areaSqm = obj.optDouble("areaSqm", 25.0),
                            moistureMin = obj.optDouble("moistureMin", 35.0),
                            moistureMax = obj.optDouble("moistureMax", 65.0),
                            phMin = obj.optDouble("phMin", 6.0),
                            phMax = obj.optDouble("phMax", 7.2),
                            linkedDeviceId = obj.optString("linkedDeviceId", "").takeIf { it.isNotBlank() },
                            notes = obj.optString("notes", "").takeIf { it.isNotBlank() },
                            createdAt = timestampFromMillis(obj.optLong("createdAtMs", 0L)),
                            updatedAt = timestampFromMillis(obj.optLong("updatedAtMs", 0L))
                        )
                    )
                }
            }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            plotsFlow.value = loadedPlots

            val devArr = root.optJSONArray("devices") ?: JSONArray()
            val loadedDevices = buildList {
                for (i in 0 until devArr.length()) {
                    val obj = devArr.optJSONObject(i) ?: continue
                    add(
                        Esp32Device(
                            id = obj.optString("id"),
                            userId = obj.optString("userId", LOCAL_USER_ID),
                            name = obj.optString("name"),
                            connectionType = obj.optString("connectionType", ConnectionType.BLE.name),
                            address = obj.optString("address"),
                            assignedPlotId = obj.optString("assignedPlotId", "").takeIf { it.isNotBlank() },
                            firmwareVersion = obj.optString("firmwareVersion", "").takeIf { it.isNotBlank() },
                            batteryPercent = obj.optDouble("batteryPercent", 100.0),
                            dryCalibrationRaw = obj.optDouble("dryCalibrationRaw", 3200.0),
                            wetCalibrationRaw = obj.optDouble("wetCalibrationRaw", 1350.0),
                            createdAt = timestampFromMillis(obj.optLong("createdAtMs", 0L)),
                            updatedAt = timestampFromMillis(obj.optLong("updatedAtMs", 0L))
                        )
                    )
                }
            }.sortedByDescending { (it.updatedAt ?: it.createdAt)?.toDate()?.time ?: 0L }
            devicesFlow.value = loadedDevices

            val readArr = root.optJSONArray("readings") ?: JSONArray()
            val loadedReadings = buildList {
                for (i in 0 until readArr.length()) {
                    val obj = readArr.optJSONObject(i) ?: continue
                    add(
                        SensorReading(
                            id = obj.optString("id"),
                            userId = obj.optString("userId", LOCAL_USER_ID),
                            plotId = obj.optString("plotId"),
                            deviceId = obj.optString("deviceId", "").takeIf { it.isNotBlank() },
                            source = obj.optString("source", ReadingSource.MANUAL.name),
                            moisturePercent = obj.optDouble("moisturePercent", 0.0),
                            temperatureC = obj.optDouble("temperatureC", 22.0),
                            ph = obj.optDouble("ph", 6.5),
                            nitrogenPpm = obj.optDouble("nitrogenPpm", 0.0),
                            phosphorusPpm = obj.optDouble("phosphorusPpm", 0.0),
                            potassiumPpm = obj.optDouble("potassiumPpm", 0.0),
                            batteryPercent = if (obj.has("batteryPercent")) obj.optDouble("batteryPercent") else null,
                            note = obj.optString("note", "").takeIf { it.isNotBlank() },
                            createdAt = timestampFromMillis(obj.optLong("createdAtMs", 0L)),
                            updatedAt = timestampFromMillis(obj.optLong("updatedAtMs", 0L))
                        )
                    )
                }
            }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            readingsFlow.value = loadedReadings
        }
    }

    private suspend fun saveToDiskLocked() = withContext(Dispatchers.IO) {
        val root = JSONObject()
        profileFlow.value?.let { p ->
            root.put(
                "profile",
                JSONObject().apply {
                    put("id", p.id)
                    put("userId", p.userId)
                    put("fullName", p.fullName)
                    put("email", p.email)
                    put("farmName", p.farmName)
                    put("location", p.location)
                    put("soilType", p.soilType)
                    put("farmScale", p.farmScale)
                    put("tempUnit", p.tempUnit)
                    put("profileCompleted", p.profileCompleted)
                    put("createdAtMs", p.createdAt?.toDate()?.time ?: 0L)
                    put("updatedAtMs", p.updatedAt?.toDate()?.time ?: 0L)
                }
            )
        }

        val plotsArr = JSONArray()
        plotsFlow.value.forEach { plot ->
            plotsArr.put(
                JSONObject().apply {
                    put("id", plot.id)
                    put("userId", plot.userId)
                    put("name", plot.name)
                    put("cropType", plot.cropType)
                    put("soilType", plot.soilType)
                    put("areaSqm", plot.areaSqm)
                    put("moistureMin", plot.moistureMin)
                    put("moistureMax", plot.moistureMax)
                    put("phMin", plot.phMin)
                    put("phMax", plot.phMax)
                    plot.linkedDeviceId?.let { put("linkedDeviceId", it) }
                    plot.notes?.let { put("notes", it) }
                    put("createdAtMs", plot.createdAt?.toDate()?.time ?: 0L)
                    put("updatedAtMs", plot.updatedAt?.toDate()?.time ?: 0L)
                }
            )
        }
        root.put("plots", plotsArr)

        val devArr = JSONArray()
        devicesFlow.value.forEach { dev ->
            devArr.put(
                JSONObject().apply {
                    put("id", dev.id)
                    put("userId", dev.userId)
                    put("name", dev.name)
                    put("connectionType", dev.connectionType)
                    put("address", dev.address)
                    dev.assignedPlotId?.let { put("assignedPlotId", it) }
                    dev.firmwareVersion?.let { put("firmwareVersion", it) }
                    put("batteryPercent", dev.batteryPercent)
                    put("dryCalibrationRaw", dev.dryCalibrationRaw)
                    put("wetCalibrationRaw", dev.wetCalibrationRaw)
                    put("createdAtMs", dev.createdAt?.toDate()?.time ?: 0L)
                    put("updatedAtMs", dev.updatedAt?.toDate()?.time ?: 0L)
                }
            )
        }
        root.put("devices", devArr)

        val readArr = JSONArray()
        readingsFlow.value.forEach { r ->
            readArr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("userId", r.userId)
                    put("plotId", r.plotId)
                    r.deviceId?.let { put("deviceId", it) }
                    put("source", r.source)
                    put("moisturePercent", r.moisturePercent)
                    put("temperatureC", r.temperatureC)
                    put("ph", r.ph)
                    put("nitrogenPpm", r.nitrogenPpm)
                    put("phosphorusPpm", r.phosphorusPpm)
                    put("potassiumPpm", r.potassiumPpm)
                    r.batteryPercent?.let { put("batteryPercent", it) }
                    r.note?.let { put("note", it) }
                    put("createdAtMs", r.createdAt?.toDate()?.time ?: 0L)
                    put("updatedAtMs", r.updatedAt?.toDate()?.time ?: 0L)
                }
            )
        }
        root.put("readings", readArr)

        storageFile.parentFile?.mkdirs()
        storageFile.writeText(root.toString())
    }

    private fun timestampFromMillis(ms: Long): Timestamp? =
        if (ms > 0L) Timestamp(Date(ms)) else null

    companion object {
        const val LOCAL_USER_ID = "local_grower"
        private const val FILE_NAME = "soilsense_local_store.json"
    }
}
