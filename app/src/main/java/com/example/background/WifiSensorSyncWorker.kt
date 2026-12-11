package com.example.background

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.auth.isFirebaseConfigured
import com.example.data.LocalSoilSenseStore
import com.example.data.SoilSenseRepository
import com.example.data.local.OfflineFirstRepository
import com.example.data.local.SoilSenseDatabase
import com.example.data.model.ConnectionType
import com.example.data.model.ReadingSource
import com.example.data.model.SensorReading
import com.example.hardware.CalibrationStore
import com.example.hardware.Esp32WifiClient
import com.example.notifications.SoilAlertNotifier
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.concurrent.TimeUnit

class WifiSensorSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val dao = SoilSenseDatabase.getInstance(applicationContext).dao()
        val firebaseUid = if (isFirebaseConfigured(applicationContext)) {
            runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        } else null
        val userId = firebaseUid ?: LocalSoilSenseStore.LOCAL_USER_ID

        val plots = dao.getPlotsOnce(userId)
        val devices = dao.getDevicesOnce(userId).filter { it.connectionType == ConnectionType.WIFI.name }
        if (plots.isEmpty() || devices.isEmpty()) return Result.success()

        val cloudRepo = if (firebaseUid != null) {
            val dbId = applicationContext.getString(R.string.firestore_database_id)
            SoilSenseRepository(FirebaseFirestore.getInstance(dbId))
        } else null
        val repo = OfflineFirstRepository(applicationContext, cloudRepo)
        val wifiClient = Esp32WifiClient()

        for (device in devices) {
            val targetPlotId = device.assignedPlotId ?: plots.first().id
            val plot = plots.firstOrNull { it.id == targetPlotId }?.toModel() ?: continue
            val telemetry = wifiClient.fetchTelemetry(
                rawEndpoint = device.address,
                dryCalibrationRaw = device.dryCalibrationRaw,
                wetCalibrationRaw = device.wetCalibrationRaw
            ).getOrNull() ?: continue

            val phOffset = CalibrationStore.getPhOffset(applicationContext, device.id)
            val calibratedPh = (telemetry.ph + phOffset).coerceIn(0.0, 14.0)
            repo.addReading(
                userId = userId,
                plotId = targetPlotId,
                source = ReadingSource.ESP32_WIFI,
                moisturePercent = telemetry.moisturePercent,
                temperatureC = telemetry.temperatureC,
                ph = calibratedPh,
                nitrogenPpm = telemetry.nitrogenPpm,
                phosphorusPpm = telemetry.phosphorusPpm,
                potassiumPpm = telemetry.potassiumPpm,
                deviceId = device.id,
                batteryPercent = telemetry.batteryPercent,
                note = "Auto-synced in background"
            )
            SoilAlertNotifier.notifyIfOutOfRange(
                context = applicationContext,
                plot = plot,
                reading = SensorReading(
                    plotId = targetPlotId,
                    deviceId = device.id,
                    source = ReadingSource.ESP32_WIFI.name,
                    moisturePercent = telemetry.moisturePercent,
                    temperatureC = telemetry.temperatureC,
                    ph = calibratedPh,
                    nitrogenPpm = telemetry.nitrogenPpm,
                    phosphorusPpm = telemetry.phosphorusPpm,
                    potassiumPpm = telemetry.potassiumPpm
                )
            )
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "soilsense_wifi_periodic_sync"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<WifiSensorSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(
                    androidx.work.Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }
    }
}
