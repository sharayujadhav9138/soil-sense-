package com.example.data.local

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.background.FirestoreSyncWorker
import com.example.data.LocalSoilSenseStore
import com.example.data.SoilSenseDataSource
import com.example.data.SoilSenseRepository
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
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

/**
 * Offline-first repository backed by Room (`SoilSenseDatabase`) with an optional Cloud Firestore
 * mirror (`SoilSenseRepository`) and a WorkManager-driven retry queue (`PendingSyncOpEntity`).
 */
class OfflineFirstRepository(
    context: Context,
    private val cloudRepository: SoilSenseRepository? = null
) : SoilSenseDataSource {

    private val appContext = context.applicationContext
    private val dao = SoilSenseDatabase.getInstance(appContext).dao()

    suspend fun importLegacyLocalJsonIfNeeded() {
        val uid = LocalSoilSenseStore.LOCAL_USER_ID
        if (dao.getProfileOnce(uid) != null || dao.getPlotsOnce(uid).isNotEmpty()) return
        val legacy = LocalSoilSenseStore(appContext)
        legacy.observeUserProfile(uid).first()?.let { p ->
            dao.upsertProfile(
                UserProfileEntity(
                    userId = uid,
                    fullName = p.fullName,
                    email = p.email,
                    farmName = p.farmName,
                    location = p.location,
                    soilType = p.soilType,
                    farmScale = p.farmScale,
                    tempUnit = p.tempUnit,
                    profileCompleted = p.profileCompleted,
                    createdAtMs = p.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                    updatedAtMs = p.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            )
        }
        legacy.observePlots(uid).first().forEach { plot ->
            dao.upsertPlot(
                SoilPlotEntity(
                    id = plot.id,
                    userId = uid,
                    name = plot.name,
                    cropType = plot.cropType,
                    soilType = plot.soilType,
                    areaSqm = plot.areaSqm,
                    moistureMin = plot.moistureMin,
                    moistureMax = plot.moistureMax,
                    phMin = plot.phMin,
                    phMax = plot.phMax,
                    linkedDeviceId = plot.linkedDeviceId,
                    notes = plot.notes,
                    pumpOn = plot.pumpOn,
                    autoIrrigation = plot.autoIrrigation,
                    createdAtMs = plot.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                    updatedAtMs = plot.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            )
        }
        legacy.observeDevices(uid).first().forEach { dev ->
            dao.upsertDevice(
                Esp32DeviceEntity(
                    id = dev.id,
                    userId = uid,
                    name = dev.name,
                    connectionType = dev.connectionType,
                    address = dev.address,
                    assignedPlotId = dev.assignedPlotId,
                    firmwareVersion = dev.firmwareVersion,
                    batteryPercent = dev.batteryPercent,
                    dryCalibrationRaw = dev.dryCalibrationRaw,
                    wetCalibrationRaw = dev.wetCalibrationRaw,
                    createdAtMs = dev.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                    updatedAtMs = dev.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            )
        }
        legacy.observeReadings(uid).first().forEach { r ->
            dao.upsertReading(
                SensorReadingEntity(
                    id = r.id,
                    userId = uid,
                    plotId = r.plotId,
                    deviceId = r.deviceId,
                    source = r.source,
                    moisturePercent = r.moisturePercent,
                    temperatureC = r.temperatureC,
                    ph = r.ph,
                    nitrogenPpm = r.nitrogenPpm,
                    phosphorusPpm = r.phosphorusPpm,
                    potassiumPpm = r.potassiumPpm,
                    batteryPercent = r.batteryPercent,
                    note = r.note,
                    createdAtMs = r.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                    updatedAtMs = r.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            )
        }
    }

    /**
     * Copies any offline Local Farm Mode records into the authenticated Google user's Room
     * namespace and schedules Firestore sync if not yet migrated.
     */
    suspend fun migrateLocalFarmToCloudIfNeeded(cloudUserId: String) {
        val localUid = LocalSoilSenseStore.LOCAL_USER_ID
        if (cloudUserId == localUid) return
        val localPlots = dao.getPlotsOnce(localUid)
        if (localPlots.isEmpty()) return
        val existingCloudPlots = dao.getPlotsOnce(cloudUserId)
        if (existingCloudPlots.isNotEmpty()) return

        dao.getProfileOnce(localUid)?.let { lp ->
            if (dao.getProfileOnce(cloudUserId) == null) {
                createUserProfile(
                    userId = cloudUserId,
                    fullName = lp.fullName,
                    email = Firebase.auth.currentUser?.email ?: lp.email,
                    farmName = lp.farmName,
                    location = lp.location,
                    soilType = SoilType.fromRaw(lp.soilType),
                    farmScale = FarmScale.fromRaw(lp.farmScale),
                    tempUnit = TempUnit.fromRaw(lp.tempUnit)
                )
            }
        }
        val plotIdMap = mutableMapOf<String, String>()
        localPlots.forEach { lp ->
            val newPlotId = createPlot(
                userId = cloudUserId,
                name = lp.name,
                cropType = lp.cropType,
                soilType = SoilType.fromRaw(lp.soilType),
                areaSqm = lp.areaSqm,
                moistureMin = lp.moistureMin,
                moistureMax = lp.moistureMax,
                phMin = lp.phMin,
                phMax = lp.phMax,
                notes = lp.notes
            ).getOrNull()
            if (newPlotId != null) {
                plotIdMap[lp.id] = newPlotId
            }
        }
        dao.getDevicesOnce(localUid).forEach { ld ->
            addDevice(
                userId = cloudUserId,
                name = ld.name,
                connectionType = ConnectionType.fromRaw(ld.connectionType),
                address = ld.address,
                assignedPlotId = ld.assignedPlotId?.let { plotIdMap[it] },
                firmwareVersion = ld.firmwareVersion,
                dryCalibrationRaw = ld.dryCalibrationRaw,
                wetCalibrationRaw = ld.wetCalibrationRaw
            )
        }
        dao.getReadingsOnce(localUid).take(50).forEach { lr ->
            val mappedPlot = plotIdMap[lr.plotId] ?: return@forEach
            addReading(
                userId = cloudUserId,
                plotId = mappedPlot,
                source = ReadingSource.fromRaw(lr.source),
                moisturePercent = lr.moisturePercent,
                temperatureC = lr.temperatureC,
                ph = lr.ph,
                nitrogenPpm = lr.nitrogenPpm,
                phosphorusPpm = lr.phosphorusPpm,
                potassiumPpm = lr.potassiumPpm,
                batteryPercent = lr.batteryPercent,
                note = lr.note
            )
        }
        dao.clearReadingsForUser(localUid)
        dao.clearDevicesForUser(localUid)
        dao.clearPlotsForUser(localUid)
    }

    fun startCloudMirror(userId: String, scope: CoroutineScope) {
        val cloud = cloudRepository ?: return
        scope.launch(Dispatchers.IO) {
            runCatching {
                cloud.observeUserProfile(userId).collect { p ->
                    if (p != null) {
                        dao.upsertProfile(
                            UserProfileEntity(
                                userId = userId,
                                fullName = p.fullName,
                                email = p.email,
                                farmName = p.farmName,
                                location = p.location,
                                soilType = p.soilType,
                                farmScale = p.farmScale,
                                tempUnit = p.tempUnit,
                                profileCompleted = p.profileCompleted,
                                createdAtMs = p.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                                updatedAtMs = p.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
        }
        scope.launch(Dispatchers.IO) {
            runCatching {
                cloud.observePlots(userId).collect { list ->
                    val entities = list.map { p ->
                        val local = dao.getPlotById(p.id)
                        SoilPlotEntity(
                            id = p.id,
                            userId = userId,
                            name = p.name,
                            cropType = p.cropType,
                            soilType = p.soilType,
                            areaSqm = p.areaSqm,
                            moistureMin = p.moistureMin,
                            moistureMax = p.moistureMax,
                            phMin = p.phMin,
                            phMax = p.phMax,
                            linkedDeviceId = p.linkedDeviceId,
                            notes = p.notes,
                            pumpOn = local?.pumpOn ?: p.pumpOn,
                            autoIrrigation = local?.autoIrrigation ?: p.autoIrrigation,
                            createdAtMs = p.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                            updatedAtMs = p.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    }
                    dao.upsertPlots(entities)
                }
            }
        }
        scope.launch(Dispatchers.IO) {
            runCatching {
                cloud.observeDevices(userId).collect { list ->
                    dao.upsertDevices(
                        list.map { d ->
                            Esp32DeviceEntity(
                                id = d.id,
                                userId = userId,
                                name = d.name,
                                connectionType = d.connectionType,
                                address = d.address,
                                assignedPlotId = d.assignedPlotId,
                                firmwareVersion = d.firmwareVersion,
                                batteryPercent = d.batteryPercent,
                                dryCalibrationRaw = d.dryCalibrationRaw,
                                wetCalibrationRaw = d.wetCalibrationRaw,
                                createdAtMs = d.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                                updatedAtMs = d.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                            )
                        }
                    )
                }
            }
        }
        scope.launch(Dispatchers.IO) {
            runCatching {
                cloud.observeReadings(userId).collect { list ->
                    dao.upsertReadings(
                        list.map { r ->
                            SensorReadingEntity(
                                id = r.id,
                                userId = userId,
                                plotId = r.plotId,
                                deviceId = r.deviceId,
                                source = r.source,
                                moisturePercent = r.moisturePercent,
                                temperatureC = r.temperatureC,
                                ph = r.ph,
                                nitrogenPpm = r.nitrogenPpm,
                                phosphorusPpm = r.phosphorusPpm,
                                potassiumPpm = r.potassiumPpm,
                                batteryPercent = r.batteryPercent,
                                note = r.note,
                                createdAtMs = r.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                                updatedAtMs = r.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                            )
                        }
                    )
                }
            }
        }
    }

    override fun observeUserProfile(userId: String): Flow<UserProfile?> =
        dao.observeProfile(userId).map { it?.toModel() }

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

        val now = System.currentTimeMillis()
        val existing = dao.getProfileOnce(userId)
        dao.upsertProfile(
            UserProfileEntity(
                userId = userId,
                fullName = cleanName,
                email = cleanEmail,
                farmName = cleanFarm,
                location = cleanLocation,
                soilType = soilType.name,
                farmScale = farmScale.name,
                tempUnit = tempUnit.name,
                profileCompleted = true,
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now
            )
        )

        cloudRepository?.let { cloud ->
            val res = cloud.createUserProfile(userId, cleanName, cleanEmail, cleanFarm, cleanLocation, soilType, farmScale, tempUnit)
            if (res.isFailure) {
                enqueueOp(
                    userId, "PROFILE", userId, "UPSERT",
                    JSONObject().apply {
                        put("fullName", cleanName)
                        put("email", cleanEmail)
                        put("farmName", cleanFarm)
                        put("location", cleanLocation)
                        put("soilType", soilType.name)
                        put("farmScale", farmScale.name)
                        put("tempUnit", tempUnit.name)
                    }.toString()
                )
            }
        }
        Unit
    }

    override fun observePlots(userId: String): Flow<List<SoilPlot>> =
        dao.observePlots(userId).map { list -> list.map { it.toModel() } }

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
        val cleanNotes = notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

        val now = System.currentTimeMillis()
        val cloudId = cloudRepository?.createPlot(
            userId, cleanName, cleanCrop, soilType, safeArea, safeMMin, safeMMax, safePhMin, safePhMax, cleanNotes
        )?.getOrNull()

        val id = cloudId ?: "plot_${UUID.randomUUID().toString().take(8)}"
        dao.upsertPlot(
            SoilPlotEntity(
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
                notes = cleanNotes,
                pumpOn = false,
                autoIrrigation = false,
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        if (cloudRepository != null && cloudId == null) {
            enqueueOp(
                userId, "PLOT", id, "UPSERT",
                JSONObject().apply {
                    put("name", cleanName)
                    put("cropType", cleanCrop)
                    put("soilType", soilType.name)
                    put("areaSqm", safeArea)
                    put("moistureMin", safeMMin)
                    put("moistureMax", safeMMax)
                    put("phMin", safePhMin)
                    put("phMax", safePhMax)
                    cleanNotes?.let { put("notes", it) }
                }.toString()
            )
        }
        id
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
        val existing = dao.getPlotById(plotId)
        val now = System.currentTimeMillis()
        val cleanNotes = notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() }

        dao.upsertPlot(
            SoilPlotEntity(
                id = plotId,
                userId = userId,
                name = cleanName,
                cropType = cleanCrop,
                soilType = soilType.name,
                areaSqm = areaSqm.coerceIn(0.0, 10_000_000.0),
                moistureMin = moistureMin.coerceIn(0.0, 100.0),
                moistureMax = moistureMax.coerceIn(moistureMin.coerceIn(0.0, 100.0), 100.0),
                phMin = phMin.coerceIn(0.0, 14.0),
                phMax = phMax.coerceIn(phMin.coerceIn(0.0, 14.0), 14.0),
                linkedDeviceId = linkedDeviceId,
                notes = cleanNotes,
                pumpOn = existing?.pumpOn ?: false,
                autoIrrigation = existing?.autoIrrigation ?: false,
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now
            )
        )
        cloudRepository?.let { cloud ->
            val res = cloud.updatePlot(userId, plotId, cleanName, cleanCrop, soilType, areaSqm, moistureMin, moistureMax, phMin, phMax, linkedDeviceId, cleanNotes)
            if (res.isFailure) {
                enqueueOp(userId, "PLOT", plotId, "UPSERT", "{}")
            }
        }
        Unit
    }

    override suspend fun updatePlotIrrigation(
        userId: String,
        plotId: String,
        pumpOn: Boolean,
        autoIrrigation: Boolean
    ): Result<Unit> = runCatching {
        val existing = dao.getPlotById(plotId) ?: return@runCatching Unit
        dao.upsertPlot(existing.copy(pumpOn = pumpOn, autoIrrigation = autoIrrigation, updatedAtMs = System.currentTimeMillis()))
    }

    override suspend fun deletePlot(userId: String, plotId: String): Result<Unit> = runCatching {
        dao.deletePlot(userId, plotId)
        cloudRepository?.let { cloud ->
            if (cloud.deletePlot(userId, plotId).isFailure) {
                enqueueOp(userId, "PLOT", plotId, "DELETE", "{}")
            }
        }
        Unit
    }

    override fun observeDevices(userId: String): Flow<List<Esp32Device>> =
        dao.observeDevices(userId).map { list -> list.map { it.toModel() } }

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
        val now = System.currentTimeMillis()
        val cloudId = cloudRepository?.addDevice(
            userId, cleanName, connectionType, cleanAddress, assignedPlotId, firmwareVersion, dryCalibrationRaw, wetCalibrationRaw
        )?.getOrNull()

        val id = cloudId ?: "dev_${UUID.randomUUID().toString().take(8)}"
        dao.upsertDevice(
            Esp32DeviceEntity(
                id = id,
                userId = userId,
                name = cleanName,
                connectionType = connectionType.name,
                address = cleanAddress,
                assignedPlotId = assignedPlotId,
                firmwareVersion = firmwareVersion,
                batteryPercent = 100.0,
                dryCalibrationRaw = dryCalibrationRaw.coerceIn(0.0, 4095.0),
                wetCalibrationRaw = wetCalibrationRaw.coerceIn(0.0, 4095.0),
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        if (cloudRepository != null && cloudId == null) {
            enqueueOp(
                userId, "DEVICE", id, "UPSERT",
                JSONObject().apply {
                    put("name", cleanName)
                    put("connectionType", connectionType.name)
                    put("address", cleanAddress)
                    assignedPlotId?.let { put("assignedPlotId", it) }
                    firmwareVersion?.let { put("firmwareVersion", it) }
                    put("dryCalibrationRaw", dryCalibrationRaw)
                    put("wetCalibrationRaw", wetCalibrationRaw)
                }.toString()
            )
        }
        id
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
        val existing = dao.getDevicesOnce(userId).firstOrNull { it.id == deviceId }
        val now = System.currentTimeMillis()
        dao.upsertDevice(
            Esp32DeviceEntity(
                id = deviceId,
                userId = userId,
                name = name.trim().take(80),
                connectionType = existing?.connectionType ?: ConnectionType.BLE.name,
                address = address.trim().take(200),
                assignedPlotId = assignedPlotId,
                firmwareVersion = firmwareVersion,
                batteryPercent = batteryPercent.coerceIn(0.0, 100.0),
                dryCalibrationRaw = dryCalibrationRaw.coerceIn(0.0, 4095.0),
                wetCalibrationRaw = wetCalibrationRaw.coerceIn(0.0, 4095.0),
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now
            )
        )
        cloudRepository?.let { cloud ->
            if (cloud.updateDevice(userId, deviceId, name, address, assignedPlotId, batteryPercent, firmwareVersion, dryCalibrationRaw, wetCalibrationRaw).isFailure) {
                enqueueOp(userId, "DEVICE", deviceId, "UPSERT", "{}")
            }
        }
        Unit
    }

    override suspend fun deleteDevice(userId: String, deviceId: String): Result<Unit> = runCatching {
        dao.deleteDevice(userId, deviceId)
        cloudRepository?.let { cloud ->
            if (cloud.deleteDevice(userId, deviceId).isFailure) {
                enqueueOp(userId, "DEVICE", deviceId, "DELETE", "{}")
            }
        }
        Unit
    }

    override fun observeReadings(userId: String): Flow<List<SensorReading>> =
        dao.observeReadings(userId).map { list -> list.map { it.toModel() } }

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
        val now = System.currentTimeMillis()
        val cloudId = cloudRepository?.addReading(
            userId, plotId, source, moisturePercent, temperatureC, ph, nitrogenPpm, phosphorusPpm, potassiumPpm, deviceId, batteryPercent, note
        )?.getOrNull()

        val id = cloudId ?: "read_${UUID.randomUUID().toString().take(8)}"
        dao.upsertReading(
            SensorReadingEntity(
                id = id,
                userId = userId,
                plotId = plotId,
                deviceId = deviceId,
                source = source.name,
                moisturePercent = moisturePercent.coerceIn(0.0, 100.0),
                temperatureC = temperatureC.coerceIn(-40.0, 85.0),
                ph = ph.coerceIn(0.0, 14.0),
                nitrogenPpm = nitrogenPpm.coerceIn(0.0, 2000.0),
                phosphorusPpm = phosphorusPpm.coerceIn(0.0, 2000.0),
                potassiumPpm = potassiumPpm.coerceIn(0.0, 2000.0),
                batteryPercent = batteryPercent?.coerceIn(0.0, 100.0),
                note = note?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        if (cloudRepository != null && cloudId == null) {
            enqueueOp(
                userId, "READING", id, "UPSERT",
                JSONObject().apply {
                    put("plotId", plotId)
                    put("source", source.name)
                    put("moisturePercent", moisturePercent)
                    put("temperatureC", temperatureC)
                    put("ph", ph)
                    put("nitrogenPpm", nitrogenPpm)
                    put("phosphorusPpm", phosphorusPpm)
                    put("potassiumPpm", potassiumPpm)
                    deviceId?.let { put("deviceId", it) }
                    batteryPercent?.let { put("batteryPercent", it) }
                    note?.let { put("note", it) }
                }.toString()
            )
        }
        id
    }

    override suspend fun deleteReading(userId: String, readingId: String): Result<Unit> = runCatching {
        dao.deleteReading(userId, readingId)
        cloudRepository?.let { cloud ->
            if (cloud.deleteReading(userId, readingId).isFailure) {
                enqueueOp(userId, "READING", readingId, "DELETE", "{}")
            }
        }
        Unit
    }

    override fun observeActivities(userId: String): Flow<List<FarmActivityLog>> =
        dao.observeActivities(userId).map { list -> list.map { it.toModel() } }

    override suspend fun addActivity(
        userId: String,
        plotId: String,
        activityType: FarmActivityType,
        title: String,
        quantityLabel: String,
        durationMinutes: Int,
        costInr: Double,
        notes: String?
    ): Result<String> = runCatching {
        require(plotId.isNotBlank()) { "Plot is required." }
        require(title.isNotBlank()) { "Activity title is required." }
        val id = "act_${UUID.randomUUID().toString().take(8)}"
        dao.upsertActivity(
            FarmActivityLogEntity(
                id = id,
                userId = userId,
                plotId = plotId,
                activityType = activityType.name,
                title = title.trim().take(80),
                quantityLabel = quantityLabel.trim().take(60),
                durationMinutes = durationMinutes.coerceAtLeast(0),
                costInr = costInr.coerceAtLeast(0.0),
                notes = notes?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
                createdAtMs = System.currentTimeMillis()
            )
        )
        id
    }

    override suspend fun deleteActivity(userId: String, logId: String): Result<Unit> = runCatching {
        dao.deleteActivity(userId, logId)
    }

    override fun observeShareMembers(userId: String): Flow<List<FarmShareMember>> =
        dao.observeShareMembers(userId).map { list -> list.map { it.toModel() } }

    override suspend fun addShareMember(
        userId: String,
        memberEmail: String,
        memberName: String,
        role: FarmShareRole
    ): Result<FarmShareMember> = runCatching {
        val cleanEmail = memberEmail.trim()
        require(cleanEmail.contains("@")) { "Enter a valid collaborator email." }
        val member = FarmShareMemberEntity(
            id = "share_${UUID.randomUUID().toString().take(8)}",
            ownerUserId = userId,
            memberEmail = cleanEmail,
            memberName = memberName.trim().ifBlank { cleanEmail.substringBefore("@") },
            role = role.name,
            inviteCode = "SS-${UUID.randomUUID().toString().take(6).uppercase()}",
            createdAtMs = System.currentTimeMillis()
        )
        dao.upsertShareMember(member)
        member.toModel()
    }

    override suspend fun deleteShareMember(userId: String, memberId: String): Result<Unit> = runCatching {
        dao.deleteShareMember(userId, memberId)
    }

    override fun observePendingSyncCount(userId: String): Flow<Int> =
        dao.observePendingSyncCount(userId)

    override suspend fun flushPendingSync(userId: String): Int {
        val cloud = cloudRepository ?: return 0
        val ops = dao.getPendingSyncOps(userId)
        var synced = 0
        for (op in ops) {
            val ok = runCatching {
                when (op.entityType) {
                    "PROFILE" -> {
                        val json = JSONObject(op.payloadJson)
                        cloud.createUserProfile(
                            userId = op.userId,
                            fullName = json.getString("fullName"),
                            email = json.optString("email"),
                            farmName = json.getString("farmName"),
                            location = json.optString("location"),
                            soilType = SoilType.fromRaw(json.optString("soilType")),
                            farmScale = FarmScale.fromRaw(json.optString("farmScale")),
                            tempUnit = TempUnit.fromRaw(json.optString("tempUnit"))
                        ).isSuccess
                    }
                    "PLOT" -> {
                        if (op.action == "DELETE") {
                            cloud.deletePlot(op.userId, op.entityId).isSuccess
                        } else {
                            val p = dao.getPlotById(op.entityId) ?: return@runCatching true
                            cloud.createPlot(
                                op.userId, p.name, p.cropType, SoilType.fromRaw(p.soilType),
                                p.areaSqm, p.moistureMin, p.moistureMax, p.phMin, p.phMax, p.notes
                            ).isSuccess
                        }
                    }
                    "READING" -> {
                        if (op.action == "DELETE") {
                            cloud.deleteReading(op.userId, op.entityId).isSuccess
                        } else {
                            val json = JSONObject(op.payloadJson)
                            cloud.addReading(
                                userId = op.userId,
                                plotId = json.getString("plotId"),
                                source = ReadingSource.fromRaw(json.optString("source")),
                                moisturePercent = json.getDouble("moisturePercent"),
                                temperatureC = json.getDouble("temperatureC"),
                                ph = json.getDouble("ph"),
                                nitrogenPpm = json.optDouble("nitrogenPpm", 0.0),
                                phosphorusPpm = json.optDouble("phosphorusPpm", 0.0),
                                potassiumPpm = json.optDouble("potassiumPpm", 0.0),
                                deviceId = json.optString("deviceId").takeIf { it.isNotBlank() },
                                batteryPercent = if (json.has("batteryPercent")) json.optDouble("batteryPercent") else null,
                                note = json.optString("note").takeIf { it.isNotBlank() }
                            ).isSuccess
                        }
                    }
                    else -> true
                }
            }.getOrDefault(false)

            if (ok) {
                dao.deleteSyncOp(op.opId)
                synced++
            } else {
                dao.incrementRetryCount(op.opId)
            }
        }
        return synced
    }

    private suspend fun enqueueOp(
        userId: String,
        entityType: String,
        entityId: String,
        action: String,
        payloadJson: String
    ) {
        dao.enqueueSyncOp(
            PendingSyncOpEntity(
                userId = userId,
                entityType = entityType,
                entityId = entityId,
                action = action,
                payloadJson = payloadJson,
                createdAtMs = System.currentTimeMillis()
            )
        )
        scheduleSyncWorker()
    }

    private fun scheduleSyncWorker() {
        runCatching {
            val request = OneTimeWorkRequestBuilder<FirestoreSyncWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(appContext).enqueueUniqueWork(
                "soilsense_firestore_sync",
                ExistingWorkPolicy.KEEP,
                request
            )
        }
    }
}
