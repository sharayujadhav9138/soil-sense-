package com.example.data.model

import androidx.annotation.Keep
import com.example.localization.AppStrings
import com.example.localization.EnglishStrings
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONObject
import java.util.Locale

enum class SoilType(val label: String) {
    LOAM("Loam"),
    CLAY("Clay"),
    SANDY("Sandy"),
    SILT("Silt"),
    PEAT("Peat"),
    CHALKY("Chalky");

    companion object {
        fun fromRaw(raw: String?): SoilType =
            entries.firstOrNull { it.name == raw } ?: LOAM
    }
}

enum class FarmScale(val label: String) {
    HOME_GARDEN("Home Garden"),
    GREENHOUSE("Greenhouse"),
    SMALLHOLDER("Smallholder Farm"),
    COMMERCIAL("Commercial Farm");

    companion object {
        fun fromRaw(raw: String?): FarmScale =
            entries.firstOrNull { it.name == raw } ?: HOME_GARDEN
    }
}

enum class TempUnit(val symbol: String, val label: String) {
    CELSIUS("°C", "Celsius (°C)"),
    FAHRENHEIT("°F", "Fahrenheit (°F)");

    fun format(tempC: Double): String {
        val value = if (this == FAHRENHEIT) tempC * 9.0 / 5.0 + 32.0 else tempC
        return String.format("%.1f%s", value, symbol)
    }

    companion object {
        fun fromRaw(raw: String?): TempUnit =
            entries.firstOrNull { it.name == raw } ?: CELSIUS
    }
}

enum class ConnectionType(val label: String) {
    BLE("Bluetooth LE"),
    WIFI("Wi-Fi HTTP");

    companion object {
        fun fromRaw(raw: String?): ConnectionType =
            entries.firstOrNull { it.name == raw } ?: BLE
    }
}

enum class ReadingSource(val label: String) {
    MANUAL("Manual Log"),
    ESP32_BLE("ESP32 BLE"),
    ESP32_WIFI("ESP32 Wi-Fi");

    companion object {
        fun fromRaw(raw: String?): ReadingSource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val farmName: String = "",
    val location: String = "",
    val soilType: String = SoilType.LOAM.name,
    val farmScale: String = FarmScale.HOME_GARDEN.name,
    val tempUnit: String = TempUnit.CELSIUS.name,
    val profileCompleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedSoilType(): SoilType = SoilType.fromRaw(soilType)
    fun resolvedFarmScale(): FarmScale = FarmScale.fromRaw(farmScale)
    fun resolvedTempUnit(): TempUnit = TempUnit.fromRaw(tempUnit)
}

@Keep
@IgnoreExtraProperties
data class SoilPlot(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val cropType: String = "",
    val soilType: String = SoilType.LOAM.name,
    val areaSqm: Double = 25.0,
    val moistureMin: Double = 35.0,
    val moistureMax: Double = 65.0,
    val phMin: Double = 6.0,
    val phMax: Double = 7.2,
    val linkedDeviceId: String? = null,
    val notes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedSoilType(): SoilType = SoilType.fromRaw(soilType)
}

@Keep
@IgnoreExtraProperties
data class Esp32Device(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val connectionType: String = ConnectionType.BLE.name,
    val address: String = "",
    val assignedPlotId: String? = null,
    val firmwareVersion: String? = null,
    val batteryPercent: Double = 100.0,
    val dryCalibrationRaw: Double = 3200.0,
    val wetCalibrationRaw: Double = 1350.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedConnectionType(): ConnectionType = ConnectionType.fromRaw(connectionType)
}

@Keep
@IgnoreExtraProperties
data class SensorReading(
    @DocumentId val id: String = "",
    val userId: String = "",
    val plotId: String = "",
    val deviceId: String? = null,
    val source: String = ReadingSource.MANUAL.name,
    val moisturePercent: Double = 0.0,
    val temperatureC: Double = 22.0,
    val ph: Double = 6.5,
    val nitrogenPpm: Double = 0.0,
    val phosphorusPpm: Double = 0.0,
    val potassiumPpm: Double = 0.0,
    val batteryPercent: Double? = null,
    val note: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedSource(): ReadingSource = ReadingSource.fromRaw(source)
}

data class ParsedTelemetry(
    val moisturePercent: Double,
    val temperatureC: Double,
    val ph: Double,
    val nitrogenPpm: Double = 0.0,
    val phosphorusPpm: Double = 0.0,
    val potassiumPpm: Double = 0.0,
    val batteryPercent: Double? = null,
    val firmwareVersion: String? = null
)

object Esp32TelemetryParser {
    /**
     * Parses ESP32 BLE or Wi-Fi payloads in JSON format:
     * {"humidity":48.5,"temp":24.2,"ph":6.6,"n":42,"p":18,"k":35,"battery":92,"fw":"1.0.0"}
     * (Also accepts "moisture" or "moisturePercent" for humidity.)
     * or compact CSV format:
     * humidity,temp,ph[,n,p,k,battery]
     */
    fun parse(rawPayload: String): ParsedTelemetry? {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.startsWith("{")) {
            parseJson(trimmed)
        } else {
            parseCsv(trimmed)
        }
    }

    private fun parseJson(jsonText: String): ParsedTelemetry? {
        return try {
            val obj = JSONObject(jsonText)
            val humidity = obj.optDouble(
                "humidity",
                obj.optDouble("humidityPercent", obj.optDouble("moisture", obj.optDouble("moisturePercent", Double.NaN)))
            )
            val temp = obj.optDouble("temp", obj.optDouble("temperatureC", obj.optDouble("temperature", Double.NaN)))
            val ph = obj.optDouble("ph", Double.NaN)
            if (humidity.isNaN() || temp.isNaN() || ph.isNaN()) return null

            val n = obj.optDouble("n", obj.optDouble("nitrogen", obj.optDouble("nitrogenPpm", 0.0)))
            val p = obj.optDouble("p", obj.optDouble("phosphorus", obj.optDouble("phosphorusPpm", 0.0)))
            val k = obj.optDouble("k", obj.optDouble("potassium", obj.optDouble("potassiumPpm", 0.0)))
            val battery = when {
                obj.has("battery") -> obj.optDouble("battery", Double.NaN).takeUnless { it.isNaN() }
                obj.has("batteryPercent") -> obj.optDouble("batteryPercent", Double.NaN).takeUnless { it.isNaN() }
                else -> null
            }
            val fw = obj.optString("fw", obj.optString("firmwareVersion", "")).takeIf { it.isNotBlank() }

            ParsedTelemetry(
                moisturePercent = humidity.coerceIn(0.0, 100.0),
                temperatureC = temp.coerceIn(-40.0, 85.0),
                ph = ph.coerceIn(0.0, 14.0),
                nitrogenPpm = n.coerceIn(0.0, 2000.0),
                phosphorusPpm = p.coerceIn(0.0, 2000.0),
                potassiumPpm = k.coerceIn(0.0, 2000.0),
                batteryPercent = battery?.coerceIn(0.0, 100.0),
                firmwareVersion = fw?.take(40)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseCsv(csvText: String): ParsedTelemetry? {
        val parts = csvText.split(",").map { it.trim() }
        if (parts.size < 3) return null
        val humidity = parts[0].toDoubleOrNull() ?: return null
        val temp = parts[1].toDoubleOrNull() ?: return null
        val ph = parts[2].toDoubleOrNull() ?: return null
        return ParsedTelemetry(
            moisturePercent = humidity.coerceIn(0.0, 100.0),
            temperatureC = temp.coerceIn(-40.0, 85.0),
            ph = ph.coerceIn(0.0, 14.0),
            nitrogenPpm = (parts.getOrNull(3)?.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 2000.0),
            phosphorusPpm = (parts.getOrNull(4)?.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 2000.0),
            potassiumPpm = (parts.getOrNull(5)?.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 2000.0),
            batteryPercent = parts.getOrNull(6)?.toDoubleOrNull()?.coerceIn(0.0, 100.0)
        )
    }
}

enum class InsightSeverity { OPTIMAL, WARNING, CRITICAL }

data class AgronomyInsight(
    val title: String,
    val detail: String,
    val severity: InsightSeverity
)

data class MetricStatus(
    val label: String,
    val severity: InsightSeverity
)

data class OverallSoilHealth(
    val grade: String,
    val summary: String,
    val severity: InsightSeverity
)

object AgronomyAdvisor {
    fun phStatus(ph: Double, plot: SoilPlot, strings: AppStrings = EnglishStrings): MetricStatus = when {
        ph < plot.phMin -> MetricStatus(strings.statusAcidic, InsightSeverity.WARNING)
        ph > plot.phMax -> MetricStatus(strings.statusAlkaline, InsightSeverity.WARNING)
        else -> MetricStatus(strings.statusNormal, InsightSeverity.OPTIMAL)
    }

    fun humidityStatus(humidity: Double, plot: SoilPlot, strings: AppStrings = EnglishStrings): MetricStatus = when {
        humidity < plot.moistureMin - 10.0 -> MetricStatus(strings.statusDry, InsightSeverity.CRITICAL)
        humidity < plot.moistureMin -> MetricStatus(strings.statusDry, InsightSeverity.WARNING)
        humidity > plot.moistureMax -> MetricStatus(strings.statusTooWet, InsightSeverity.WARNING)
        else -> MetricStatus(strings.statusGood, InsightSeverity.OPTIMAL)
    }

    fun tempStatus(tempC: Double, strings: AppStrings = EnglishStrings): MetricStatus = when {
        tempC < 10.0 -> MetricStatus(strings.statusCold, InsightSeverity.WARNING)
        tempC > 34.0 -> MetricStatus(strings.statusWarm, InsightSeverity.WARNING)
        else -> MetricStatus(strings.statusOptimal, InsightSeverity.OPTIMAL)
    }

    fun nitrogenStatus(nPpm: Double, strings: AppStrings = EnglishStrings): MetricStatus = when {
        nPpm <= 0.0 -> MetricStatus(strings.statusNotSet, InsightSeverity.OPTIMAL)
        nPpm < 250.0 -> MetricStatus(strings.statusLow, InsightSeverity.WARNING)
        else -> MetricStatus(strings.statusGood, InsightSeverity.OPTIMAL)
    }

    fun phosphorusStatus(pPpm: Double, strings: AppStrings = EnglishStrings): MetricStatus = when {
        pPpm <= 0.0 -> MetricStatus(strings.statusNotSet, InsightSeverity.OPTIMAL)
        pPpm < 15.0 -> MetricStatus(strings.statusLow, InsightSeverity.WARNING)
        else -> MetricStatus(strings.statusGood, InsightSeverity.OPTIMAL)
    }

    fun potassiumStatus(kPpm: Double, strings: AppStrings = EnglishStrings): MetricStatus = when {
        kPpm <= 0.0 -> MetricStatus(strings.statusNotSet, InsightSeverity.OPTIMAL)
        kPpm < 150.0 -> MetricStatus(strings.statusLow, InsightSeverity.WARNING)
        else -> MetricStatus(strings.statusGood, InsightSeverity.OPTIMAL)
    }

    fun overallHealth(
        plot: SoilPlot,
        reading: SensorReading,
        strings: AppStrings = EnglishStrings
    ): OverallSoilHealth {
        val checks = listOf(
            phStatus(reading.ph, plot, strings),
            humidityStatus(reading.moisturePercent, plot, strings),
            tempStatus(reading.temperatureC, strings),
            nitrogenStatus(reading.nitrogenPpm, strings),
            phosphorusStatus(reading.phosphorusPpm, strings),
            potassiumStatus(reading.potassiumPpm, strings)
        )
        val outOfRange = checks.count { it.severity != InsightSeverity.OPTIMAL }
        val hasCritical = checks.any { it.severity == InsightSeverity.CRITICAL }
        return when {
            outOfRange == 0 -> OverallSoilHealth(
                grade = strings.gradeGood,
                summary = strings.healthGoodSummary,
                severity = InsightSeverity.OPTIMAL
            )
            outOfRange <= 2 && !hasCritical -> OverallSoilHealth(
                grade = strings.gradeFair,
                summary = strings.healthFairSummary,
                severity = InsightSeverity.WARNING
            )
            else -> OverallSoilHealth(
                grade = strings.gradePoor,
                summary = strings.healthPoorSummary,
                severity = InsightSeverity.CRITICAL
            )
        }
    }

    fun evaluate(
        plot: SoilPlot,
        reading: SensorReading,
        strings: AppStrings = EnglishStrings
    ): List<AgronomyInsight> {
        val insights = mutableListOf<AgronomyInsight>()
        val humStr = String.format(Locale.US, "%.1f", reading.moisturePercent)
        val phStr = String.format(Locale.US, "%.1f", reading.ph)
        val phMinStr = String.format(Locale.US, "%.1f", plot.phMin)
        val phMaxStr = String.format(Locale.US, "%.1f", plot.phMax)
        val tempStr = String.format(Locale.US, "%.1f", reading.temperatureC)

        // 1. Water / Humidity management
        when {
            reading.moisturePercent < plot.moistureMin - 10.0 -> insights.add(
                AgronomyInsight(
                    title = strings.tipWaterTitle,
                    detail = strings.tipWaterCritical(humStr, plot.moistureMin.toInt(), plot.moistureMax.toInt()),
                    severity = InsightSeverity.CRITICAL
                )
            )
            reading.moisturePercent < plot.moistureMin -> insights.add(
                AgronomyInsight(
                    title = strings.tipWaterTitle,
                    detail = strings.tipWaterLow(humStr, plot.moistureMin.toInt()),
                    severity = InsightSeverity.WARNING
                )
            )
            reading.moisturePercent > plot.moistureMax -> insights.add(
                AgronomyInsight(
                    title = strings.tipWaterTitle,
                    detail = strings.tipWaterWet(humStr),
                    severity = InsightSeverity.WARNING
                )
            )
            else -> insights.add(
                AgronomyInsight(
                    title = strings.tipWaterTitle,
                    detail = strings.tipWaterOk(humStr),
                    severity = InsightSeverity.OPTIMAL
                )
            )
        }

        // 2. Nutrient (NPK) management
        val lowNutrients = mutableListOf<String>()
        if (reading.nitrogenPpm in 0.1..249.9) lowNutrients.add(strings.lowNitrogen)
        if (reading.phosphorusPpm in 0.1..14.9) lowNutrients.add(strings.lowPhosphorus)
        if (reading.potassiumPpm in 0.1..149.9) lowNutrients.add(strings.lowPotassium)

        if (lowNutrients.isNotEmpty()) {
            insights.add(
                AgronomyInsight(
                    title = strings.tipNutrientTitle,
                    detail = strings.tipNutrientLow(lowNutrients.joinToString(", ")),
                    severity = InsightSeverity.WARNING
                )
            )
        } else {
            insights.add(
                AgronomyInsight(
                    title = strings.tipNutrientTitle,
                    detail = strings.tipNutrientOk(plot.cropType),
                    severity = InsightSeverity.OPTIMAL
                )
            )
        }

        // 3. pH correction
        when {
            reading.ph < plot.phMin -> insights.add(
                AgronomyInsight(
                    title = strings.tipPhCorrectionTitle,
                    detail = strings.tipPhAcidic(phStr, plot.cropType),
                    severity = InsightSeverity.WARNING
                )
            )
            reading.ph > plot.phMax -> insights.add(
                AgronomyInsight(
                    title = strings.tipPhCorrectionTitle,
                    detail = strings.tipPhAlkaline(phStr, phMinStr, phMaxStr),
                    severity = InsightSeverity.WARNING
                )
            )
            else -> insights.add(
                AgronomyInsight(
                    title = strings.tipPhBalanceTitle,
                    detail = strings.tipPhOk(phStr, phMinStr, phMaxStr),
                    severity = InsightSeverity.OPTIMAL
                )
            )
        }

        // 4. Soil temperature guidance
        if (reading.temperatureC > 34.0) {
            insights.add(
                AgronomyInsight(
                    title = strings.tipTempTitle,
                    detail = strings.tipTempWarm(tempStr),
                    severity = InsightSeverity.WARNING
                )
            )
        } else if (reading.temperatureC < 10.0) {
            insights.add(
                AgronomyInsight(
                    title = strings.tipTempTitle,
                    detail = strings.tipTempCold(tempStr),
                    severity = InsightSeverity.WARNING
                )
            )
        }

        // 5. Next sensor check
        insights.add(
            AgronomyInsight(
                title = strings.tipSensorTitle,
                detail = strings.tipSensorBody,
                severity = InsightSeverity.OPTIMAL
            )
        )

        return insights
    }
}
