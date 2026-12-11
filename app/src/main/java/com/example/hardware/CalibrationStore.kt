package com.example.hardware

import android.content.Context

data class PhCalibrationRecord(
    val offsetPh: Double = 0.0,
    val lastCalibratedAtMs: Long = 0L
)

object CalibrationStore {
    private const val PREFS_NAME = "soilsense_calibration"
    private const val DEFAULT_KEY = "default_probe"

    private fun keyFor(deviceId: String?): String =
        deviceId?.takeIf { it.isNotBlank() } ?: DEFAULT_KEY

    fun loadPhCalibration(context: Context, deviceId: String? = null): PhCalibrationRecord {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = keyFor(deviceId)
        val offsetBits = prefs.getLong("ph_offset_$key", java.lang.Double.doubleToRawLongBits(0.0))
        val offset = java.lang.Double.longBitsToDouble(offsetBits)
            .takeIf { it.isFinite() }
            ?.coerceIn(-3.0, 3.0) ?: 0.0
        val timestamp = prefs.getLong("ph_ts_$key", 0L)
        return PhCalibrationRecord(offsetPh = offset, lastCalibratedAtMs = timestamp)
    }

    fun getPhOffset(context: Context, deviceId: String? = null): Double {
        val deviceCal = loadPhCalibration(context, deviceId)
        if (deviceId != null && deviceCal.lastCalibratedAtMs == 0L) {
            return loadPhCalibration(context, null).offsetPh
        }
        return deviceCal.offsetPh
    }

    fun savePhCalibration(context: Context, deviceId: String?, measuredInPh7Buffer: Double): PhCalibrationRecord {
        val offset = (7.0 - measuredInPh7Buffer).coerceIn(-3.0, 3.0)
        val now = System.currentTimeMillis()
        val key = keyFor(deviceId)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong("ph_offset_$key", java.lang.Double.doubleToRawLongBits(offset))
            .putLong("ph_ts_$key", now)
            .apply()
        return PhCalibrationRecord(offsetPh = offset, lastCalibratedAtMs = now)
    }

    fun resetPhCalibration(context: Context, deviceId: String?) {
        val key = keyFor(deviceId)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove("ph_offset_$key")
            .remove("ph_ts_$key")
            .apply()
    }
}
