package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.GeminiAgronomyService
import com.example.data.LocalSoilSenseStore
import com.example.data.local.OfflineFirstRepository
import com.example.data.model.AgronomyAdvisor
import com.example.data.model.ConnectionType
import com.example.data.model.CropPresets
import com.example.data.model.Esp32TelemetryParser
import com.example.data.model.FarmActivityType
import com.example.data.model.FarmScale
import com.example.data.model.FarmShareRole
import com.example.data.model.InsightSeverity
import com.example.data.model.ReadingSource
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.data.model.SoilType
import com.example.data.model.TempUnit
import com.example.export.SoilReportExporter
import com.example.hardware.CalibrationStore
import com.example.hardware.Esp32WifiClient
import com.example.localization.AppLanguage
import com.example.localization.stringsForLanguage
import com.example.weather.OpenMeteoWeatherClient
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SoilSenseCoreTest {

    @Test
    fun `parses standard ESP32 JSON telemetry and clamps out of bounds values`() {
        val json = """{"humidity":48.5,"temp":24.2,"ph":6.6,"n":45,"p":22,"k":38,"battery":94,"fw":"1.2"}"""
        val parsed = Esp32TelemetryParser.parse(json)
        assertNotNull(parsed)
        assertEquals(48.5, parsed!!.moisturePercent, 0.01)
        assertEquals(24.2, parsed.temperatureC, 0.01)
        assertEquals(6.6, parsed.ph, 0.01)
        assertEquals(45.0, parsed.nitrogenPpm, 0.01)
        assertEquals(22.0, parsed.phosphorusPpm, 0.01)
        assertEquals(38.0, parsed.potassiumPpm, 0.01)
        assertEquals(94.0, parsed.batteryPercent!!, 0.01)
        assertEquals("1.2", parsed.firmwareVersion)
    }

    @Test
    fun `converts raw ADC moisture using device calibration offsets`() {
        val rawJson = """{"moistureRaw":2275,"temp":22.0,"ph":6.5}"""
        val parsed = Esp32TelemetryParser.parse(rawJson, dryCalibrationRaw = 3200.0, wetCalibrationRaw = 1350.0)
        assertNotNull(parsed)
        // (3200 - 2275) / (3200 - 1350) = 925 / 1850 = 50%
        assertEquals(50.0, parsed!!.moisturePercent, 0.01)
    }

    @Test
    fun `rejects raw ADC moisture when dry equals wet calibration`() {
        val rawJson = """{"moistureRaw":2000,"temp":22.0,"ph":6.5}"""
        val parsed = Esp32TelemetryParser.parse(rawJson, dryCalibrationRaw = 2000.0, wetCalibrationRaw = 2000.0)
        assertNull(parsed)
    }

    @Test
    fun `parses compact CSV telemetry payload`() {
        val parsed = Esp32TelemetryParser.parse("55.0, 26.5, 6.8, 280, 25, 190, 88")
        assertNotNull(parsed)
        assertEquals(55.0, parsed!!.moisturePercent, 0.01)
        assertEquals(26.5, parsed.temperatureC, 0.01)
        assertEquals(6.8, parsed.ph, 0.01)
        assertEquals(280.0, parsed.nitrogenPpm, 0.01)
        assertEquals(88.0, parsed.batteryPercent!!, 0.01)
    }

    @Test
    fun `agronomy advisor detects healthy vs dry acidic soil`() {
        val plot = SoilPlot(
            id = "p1",
            name = "Bed A",
            cropType = "Tomatoes",
            moistureMin = 35.0,
            moistureMax = 65.0,
            phMin = 6.0,
            phMax = 7.2
        )
        val healthy = SensorReading(
            moisturePercent = 50.0,
            temperatureC = 24.0,
            ph = 6.5,
            nitrogenPpm = 280.0,
            phosphorusPpm = 30.0,
            potassiumPpm = 200.0
        )
        val healthyResult = AgronomyAdvisor.overallHealth(plot, healthy)
        assertEquals(InsightSeverity.OPTIMAL, healthyResult.severity)

        val stressed = SensorReading(
            moisturePercent = 18.0,
            temperatureC = 37.0,
            ph = 5.1,
            nitrogenPpm = 100.0,
            phosphorusPpm = 8.0,
            potassiumPpm = 90.0
        )
        val stressedResult = AgronomyAdvisor.overallHealth(plot, stressed)
        assertEquals(InsightSeverity.CRITICAL, stressedResult.severity)
        val tips = AgronomyAdvisor.evaluate(plot, stressed)
        assertTrue(tips.any { it.severity == InsightSeverity.CRITICAL })
    }

    @Test
    fun `temp unit converts round trip cleanly`() {
        val f = TempUnit.FAHRENHEIT.toDisplayValue(25.0)
        assertEquals(77.0, f, 0.01)
        assertEquals(25.0, TempUnit.FAHRENHEIT.toCelsius(f), 0.01)
        assertEquals("77.0°F", TempUnit.FAHRENHEIT.format(25.0))
    }

    @Test
    fun `wifi client normalizes and validates URLs`() {
        val client = Esp32WifiClient()
        assertEquals("http://192.168.4.1/api/sensors", client.normalizeUrl("192.168.4.1/api/sensors"))
        assertEquals("https://soil.local/data", client.normalizeUrl("  https://soil.local/data  "))
        assertNull(client.normalizeUrl("   "))
        assertNull(client.normalizeUrl("http://bad host/api"))
    }

    @Test
    fun `calibration store saves and resets pH offset`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        CalibrationStore.resetPhCalibration(context, "dev_1")
        val saved = CalibrationStore.savePhCalibration(context, "dev_1", 6.65)
        assertEquals(0.35, saved.offsetPh, 0.001)
        assertEquals(0.35, CalibrationStore.getPhOffset(context, "dev_1"), 0.001)
        CalibrationStore.resetPhCalibration(context, "dev_1")
        assertEquals(0.0, CalibrationStore.getPhOffset(context, "dev_1"), 0.001)
    }

    @Test
    fun `local soilsense store persists profile plots devices and readings across reloads`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store1 = LocalSoilSenseStore(context)
        val uid = LocalSoilSenseStore.LOCAL_USER_ID
        assertTrue(
            store1.createUserProfile(
                userId = uid,
                fullName = "Sharayu Patil",
                email = "Local Farm Workspace",
                farmName = "Green Plot",
                location = "Pune",
                soilType = SoilType.LOAM,
                farmScale = FarmScale.SMALLHOLDER,
                tempUnit = TempUnit.CELSIUS
            ).isSuccess
        )
        val plotId = store1.createPlot(uid, "Bed 1", "Tomato", SoilType.LOAM, 50.0, 35.0, 65.0, 6.0, 7.2).getOrThrow()
        val devId = store1.addDevice(uid, "Node 1", ConnectionType.WIFI, "http://192.168.4.1/api/sensors", plotId).getOrThrow()
        store1.addReading(uid, plotId, ReadingSource.ESP32_WIFI, 46.0, 24.0, 6.5, 180.0, 22.0, 160.0, devId).getOrThrow()

        // Reload from disk in a fresh instance
        val store2 = LocalSoilSenseStore(context)
        assertEquals("Sharayu Patil", store2.observeUserProfile(uid).first()?.fullName)
        assertEquals(1, store2.observePlots(uid).first().size)
        assertEquals(1, store2.observeDevices(uid).first().size)
        assertEquals(1, store2.observeReadings(uid).first().size)
    }

    @Test
    fun `crop presets match english hindi and marathi names`() {
        val tomato = CropPresets.findForCrop("टोमॅटो")
        assertNotNull(tomato)
        assertEquals("tomato", tomato!!.id)
        assertEquals("टमाटर", tomato.displayName(AppLanguage.HINDI))
        assertEquals("पोयटा", stringsForLanguage(AppLanguage.MARATHI).soilTypeLabel(SoilType.LOAM))
    }

    @Test
    fun `open meteo parser flags rain skip when probability or rainfall is high`() {
        val client = OpenMeteoWeatherClient()
        val rainyJson = """
            {
              "current": {"temperature_2m": 25.5, "relative_humidity_2m": 82},
              "hourly": {"precipitation_probability": [20, 75, 80, 40, 10, 5], "precipitation": [0.0, 3.2, 4.1, 0.4, 0.0, 0.0]},
              "daily": {"et0_fao_evapotranspiration": [2.8]}
            }
        """.trimIndent()
        val summary = client.parseForecastJson(rainyJson, "Pune, MH")
        assertTrue(summary.shouldSkipIrrigation)
        assertEquals(80, summary.maxRainProbabilityNext6h)
        assertEquals(7.7, summary.expectedRainMmNext6h, 0.01)
    }

    @Test
    fun `offline ai dosage calculator produces area-scaled recommendations`() {
        val plot = SoilPlot(id = "p1", name = "Plot A", cropType = "Tomato", areaSqm = 100.0, moistureMin = 40.0, moistureMax = 68.0, phMin = 6.0, phMax = 7.0)
        val reading = SensorReading(moisturePercent = 30.0, temperatureC = 24.0, ph = 5.4, nitrogenPpm = 120.0, phosphorusPpm = 10.0, potassiumPpm = 90.0)
        val resp = GeminiAgronomyService().buildOfflineDosagePlan(plot, reading, AppLanguage.ENGLISH)
        assertTrue(resp.dosagePlan.contains("Urea"))
        assertTrue(resp.dosagePlan.contains("Lime"))
        assertTrue(resp.irrigationAdvice.contains("30%"))
    }

    @Test
    fun `csv exporter builds valid header and reading rows`() {
        val plot = SoilPlot(id = "p1", name = "Main Bed", cropType = "Tomato")
        val readings = listOf(
            SensorReading(id = "r1", plotId = "p1", moisturePercent = 48.5, temperatureC = 24.2, ph = 6.6, nitrogenPpm = 250.0, phosphorusPpm = 20.0, potassiumPpm = 180.0, note = "Morning check")
        )
        val csv = SoilReportExporter.buildCsvContent(plot, readings)
        assertTrue(csv.contains("Timestamp,Plot,Source,Humidity(%),Temperature(C),pH,Nitrogen(mg/kg)"))
        assertTrue(csv.contains("\"Main Bed\""))
        assertTrue(csv.contains("48.5"))
    }

    @Test
    fun `offline first room repository stores plots activities and share members`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = OfflineFirstRepository(context, null)
        val uid = "room_test_user"
        val plotId = repo.createPlot(uid, "Polyhouse 1", "Chilli", SoilType.LOAM, 120.0, 40.0, 65.0, 6.0, 7.0).getOrThrow()
        repo.updatePlotIrrigation(uid, plotId, pumpOn = true, autoIrrigation = true).getOrThrow()
        val updatedPlot = repo.observePlots(uid).first().first { it.id == plotId }
        assertTrue(updatedPlot.pumpOn)
        assertTrue(updatedPlot.autoIrrigation)

        repo.addActivity(uid, plotId, FarmActivityType.FERTILIZER, "DAP 18-46-0", "5 kg", 20, 450.0, null).getOrThrow()
        assertEquals(1, repo.observeActivities(uid).first().size)

        val member = repo.addShareMember(uid, "advisor@farm.in", "Dr. Deshmukh", FarmShareRole.MANAGER).getOrThrow()
        assertEquals("advisor@farm.in", member.memberEmail)
        assertEquals(1, repo.observeShareMembers(uid).first().size)
    }
}
