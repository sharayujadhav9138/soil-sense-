package com.example.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class WeatherForecastSummary(
    val locationLabel: String,
    val currentTempC: Double,
    val currentHumidityPct: Int,
    val maxRainProbabilityNext6h: Int,
    val expectedRainMmNext6h: Double,
    val todayEt0Mm: Double,
    val shouldSkipIrrigation: Boolean,
    val advisoryText: String
)

class OpenMeteoWeatherClient {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetchForLocation(locationQuery: String): Result<WeatherForecastSummary> = withContext(Dispatchers.IO) {
        val query = locationQuery.trim()
        if (query.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Set a farm location in Profile to fetch weather."))
        }
        try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val geoReq = Request.Builder()
                .url("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json")
                .get()
                .build()
            val (lat, lon, resolvedName) = httpClient.newCall(geoReq).execute().use { resp ->
                if (!resp.isSuccessful) error("Geocoding HTTP ${resp.code}")
                val json = JSONObject(resp.body?.string().orEmpty())
                val results = json.optJSONArray("results")
                    ?: return@withContext Result.failure(IllegalStateException("Location \"$query\" not found."))
                if (results.length() == 0) {
                    return@withContext Result.failure(IllegalStateException("Location \"$query\" not found."))
                }
                val first = results.getJSONObject(0)
                val name = listOfNotNull(
                    first.optString("name").takeIf { it.isNotBlank() },
                    first.optString("admin1").takeIf { it.isNotBlank() }
                ).joinToString(", ")
                Triple(first.getDouble("latitude"), first.getDouble("longitude"), name.ifBlank { query })
            }
            fetchByCoordinates(lat, lon, resolvedName)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Unable to load weather: ${e.localizedMessage ?: "network error"}"))
        }
    }

    suspend fun fetchByCoordinates(
        latitude: Double,
        longitude: Double,
        label: String = "Farm GPS"
    ): Result<WeatherForecastSummary> = withContext(Dispatchers.IO) {
        try {
            val url = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=${String.format(Locale.US, "%.4f", latitude)}" +
                "&longitude=${String.format(Locale.US, "%.4f", longitude)}" +
                "&current=temperature_2m,relative_humidity_2m,precipitation" +
                "&hourly=precipitation_probability,precipitation" +
                "&daily=et0_fao_evapotranspiration" +
                "&forecast_days=2&timezone=auto"
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("Weather HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                Result.success(parseForecastJson(body, label))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Weather fetch failed: ${e.localizedMessage ?: "error"}"))
        }
    }

    fun parseForecastJson(jsonText: String, locationLabel: String): WeatherForecastSummary {
        val root = JSONObject(jsonText)
        val current = root.optJSONObject("current")
        val currentTemp = current?.optDouble("temperature_2m", 26.0) ?: 26.0
        val currentHum = current?.optInt("relative_humidity_2m", 55) ?: 55

        val hourly = root.optJSONObject("hourly")
        val probs = hourly?.optJSONArray("precipitation_probability")
        val rains = hourly?.optJSONArray("precipitation")
        var maxProb = 0
        var rainSum6h = 0.0
        val window = minOf(6, probs?.length() ?: 0)
        for (i in 0 until window) {
            maxProb = maxOf(maxProb, probs?.optInt(i, 0) ?: 0)
            rainSum6h += rains?.optDouble(i, 0.0) ?: 0.0
        }

        val daily = root.optJSONObject("daily")
        val et0Arr = daily?.optJSONArray("et0_fao_evapotranspiration")
        val et0 = et0Arr?.optDouble(0, 3.5) ?: 3.5

        val skip = maxProb >= 55 || rainSum6h >= 2.0
        val advisory = when {
            skip -> "Rain expected within 6h ($maxProb% chance, ${String.format(Locale.US, "%.1f", rainSum6h)} mm) — skip irrigation."
            et0 >= 5.0 -> "High evaporation today (ET0 ${String.format(Locale.US, "%.1f", et0)} mm) — monitor soil moisture closely."
            else -> "Dry window ahead ($maxProb% rain chance). Safe for planned irrigation or spraying."
        }

        return WeatherForecastSummary(
            locationLabel = locationLabel,
            currentTempC = currentTemp,
            currentHumidityPct = currentHum,
            maxRainProbabilityNext6h = maxProb,
            expectedRainMmNext6h = rainSum6h,
            todayEt0Mm = et0,
            shouldSkipIrrigation = skip,
            advisoryText = advisory
        )
    }
}
