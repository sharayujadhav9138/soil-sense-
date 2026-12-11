package com.example.data

import android.content.Context
import com.example.R
import com.example.data.model.ConnectionType
import com.example.data.model.Esp32Device
import com.example.data.model.FarmScale
import com.example.data.model.ReadingSource
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.data.model.SoilType
import com.example.data.model.TempUnit
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SoilSenseRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : SoilSenseDataSource {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("Signed-in user changed; refusing cross-user access.")
        }
        return uid
    }

    override fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else {
                        null
                    }
                }
                .catch { error ->
                    handleStreamError(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    override suspend fun createUserProfile(
        userId: String,
        fullName: String,
        email: String,
        farmName: String,
        location: String,
        soilType: SoilType,
        farmScale: FarmScale,
        tempUnit: TempUnit
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val cleanName = fullName.trim().take(80)
            val cleanFarm = farmName.trim().take(100)
            val cleanEmail = email.trim().take(120)
            val cleanLocation = location.trim().take(120)
            require(cleanName.isNotEmpty()) { "Full name is required." }
            require(cleanFarm.isNotEmpty()) { "Farm or garden name is required." }

            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "fullName" to cleanName,
                        "email" to cleanEmail,
                        "farmName" to cleanFarm,
                        "location" to cleanLocation,
                        "soilType" to soilType.name,
                        "farmScale" to farmScale.name,
                        "tempUnit" to tempUnit.name,
                        "profileCompleted" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "fullName" to cleanName,
                        "email" to cleanEmail,
                        "farmName" to cleanFarm,
                        "location" to cleanLocation,
                        "soilType" to soilType.name,
                        "farmScale" to farmScale.name,
                        "tempUnit" to tempUnit.name,
                        "profileCompleted" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override fun observePlots(userId: String): Flow<List<SoilPlot>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/plots"
        emitAll(
            db.collection("users").document(uid).collection("plots")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SoilPlot::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleStreamError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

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
    ): Result<String> {
        var path = "users/$userId/plots"
        return try {
            val uid = requireUserId(userId)
            val cleanName = name.trim().take(80)
            val cleanCrop = cropType.trim().take(60)
            require(cleanName.isNotEmpty()) { "Plot name is required." }
            require(cleanCrop.isNotEmpty()) { "Crop type is required." }
            val safeArea = areaSqm.coerceIn(0.0, 10_000_000.0)
            val safeMMin = moistureMin.coerceIn(0.0, 100.0)
            val safeMMax = moistureMax.coerceIn(safeMMin, 100.0)
            val safePhMin = phMin.coerceIn(0.0, 14.0)
            val safePhMax = phMax.coerceIn(safePhMin, 14.0)

            val docRef = db.collection("users").document(uid).collection("plots").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "cropType" to cleanCrop,
                "soilType" to soilType.name,
                "areaSqm" to safeArea,
                "moistureMin" to safeMMin,
                "moistureMax" to safeMMax,
                "phMin" to safePhMin,
                "phMax" to safePhMax,
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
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
    ): Result<Unit> {
        val path = "users/$userId/plots/$plotId"
        return try {
            val uid = requireUserId(userId)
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

            val updates = mutableMapOf<String, Any?>(
                "name" to cleanName,
                "cropType" to cleanCrop,
                "soilType" to soilType.name,
                "areaSqm" to safeArea,
                "moistureMin" to safeMMin,
                "moistureMax" to safeMMax,
                "phMin" to safePhMin,
                "phMax" to safePhMax,
                "linkedDeviceId" to linkedDeviceId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
                "notes" to notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).collection("plots").document(plotId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deletePlot(userId: String, plotId: String): Result<Unit> {
        val path = "users/$userId/plots/$plotId"
        return try {
            val uid = requireUserId(userId)
            require(plotId.isNotBlank()) { "Plot ID cannot be blank." }
            db.collection("users").document(uid).collection("plots").document(plotId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override fun observeDevices(userId: String): Flow<List<Esp32Device>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/devices"
        emitAll(
            db.collection("users").document(uid).collection("devices")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Esp32Device::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleStreamError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    override suspend fun addDevice(
        userId: String,
        name: String,
        connectionType: ConnectionType,
        address: String,
        assignedPlotId: String?,
        firmwareVersion: String?,
        dryCalibrationRaw: Double,
        wetCalibrationRaw: Double
    ): Result<String> {
        var path = "users/$userId/devices"
        return try {
            val uid = requireUserId(userId)
            val cleanName = name.trim().take(80)
            val cleanAddress = address.trim().take(200)
            require(cleanName.isNotEmpty()) { "Device name is required." }
            require(cleanAddress.isNotEmpty()) { "Device address or endpoint is required." }

            val docRef = db.collection("users").document(uid).collection("devices").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "connectionType" to connectionType.name,
                "address" to cleanAddress,
                "assignedPlotId" to assignedPlotId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
                "firmwareVersion" to firmwareVersion?.trim()?.take(40)?.takeIf { it.isNotEmpty() },
                "batteryPercent" to 100.0,
                "dryCalibrationRaw" to dryCalibrationRaw.coerceIn(0.0, 4095.0),
                "wetCalibrationRaw" to wetCalibrationRaw.coerceIn(0.0, 4095.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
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
    ): Result<Unit> {
        val path = "users/$userId/devices/$deviceId"
        return try {
            val uid = requireUserId(userId)
            require(deviceId.isNotBlank()) { "Device ID cannot be blank." }
            val cleanName = name.trim().take(80)
            val cleanAddress = address.trim().take(200)
            require(cleanName.isNotEmpty()) { "Device name is required." }
            require(cleanAddress.isNotEmpty()) { "Device address is required." }

            val updates = mapOf(
                "name" to cleanName,
                "address" to cleanAddress,
                "assignedPlotId" to assignedPlotId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
                "firmwareVersion" to firmwareVersion?.trim()?.take(40)?.takeIf { it.isNotEmpty() },
                "batteryPercent" to batteryPercent.coerceIn(0.0, 100.0),
                "dryCalibrationRaw" to dryCalibrationRaw.coerceIn(0.0, 4095.0),
                "wetCalibrationRaw" to wetCalibrationRaw.coerceIn(0.0, 4095.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).collection("devices").document(deviceId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteDevice(userId: String, deviceId: String): Result<Unit> {
        val path = "users/$userId/devices/$deviceId"
        return try {
            val uid = requireUserId(userId)
            require(deviceId.isNotBlank()) { "Device ID cannot be blank." }
            db.collection("users").document(uid).collection("devices").document(deviceId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override fun observeReadings(userId: String): Flow<List<SensorReading>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/readings"
        emitAll(
            db.collection("users").document(uid).collection("readings")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SensorReading::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    handleStreamError(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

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
    ): Result<String> {
        var path = "users/$userId/readings"
        return try {
            val uid = requireUserId(userId)
            require(plotId.isNotBlank()) { "A valid plot must be selected for this reading." }
            val docRef = db.collection("users").document(uid).collection("readings").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "plotId" to plotId.trim(),
                "deviceId" to deviceId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
                "source" to source.name,
                "moisturePercent" to moisturePercent.coerceIn(0.0, 100.0),
                "temperatureC" to temperatureC.coerceIn(-40.0, 85.0),
                "ph" to ph.coerceIn(0.0, 14.0),
                "nitrogenPpm" to nitrogenPpm.coerceIn(0.0, 2000.0),
                "phosphorusPpm" to phosphorusPpm.coerceIn(0.0, 2000.0),
                "potassiumPpm" to potassiumPpm.coerceIn(0.0, 2000.0),
                "batteryPercent" to batteryPercent?.coerceIn(0.0, 100.0),
                "note" to note?.trim()?.take(300)?.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteReading(userId: String, readingId: String): Result<Unit> {
        val path = "users/$userId/readings/$readingId"
        return try {
            val uid = requireUserId(userId)
            require(readingId.isNotBlank()) { "Reading ID cannot be blank." }
            db.collection("users").document(uid).collection("readings").document(readingId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun handleStreamError(
        error: Throwable,
        uid: String,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
