package com.example.hardware

import com.example.data.model.Esp32TelemetryParser
import com.example.data.model.ParsedTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

class Esp32WifiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun fetchTelemetry(rawEndpoint: String): Result<ParsedTelemetry> = withContext(Dispatchers.IO) {
        val normalized = normalizeUrl(rawEndpoint)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid ESP32 endpoint such as http://192.168.4.1/api/sensors")
            )

        try {
            val request = Request.Builder()
                .url(normalized)
                .header("Accept", "application/json, text/plain")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("ESP32 responded with HTTP ${response.code}.")
                    )
                }
                val body = response.body?.string().orEmpty().trim()
                val parsed = Esp32TelemetryParser.parse(body)
                    ?: return@withContext Result.failure(
                        IllegalStateException("ESP32 payload could not be parsed. Expected JSON with moisture, temp, and ph fields.")
                    )
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Unable to reach ESP32 at $normalized. Verify your phone and ESP32 are on the same Wi-Fi network (${e.localizedMessage ?: "connection failed"})."
                )
            )
        }
    }

    fun normalizeUrl(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = when {
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> "http://$trimmed"
        }
        return if (withScheme.length <= 200 && !withScheme.contains(" ")) withScheme else null
    }
}
