package com.example.hardware

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import com.example.data.model.Esp32TelemetryParser
import com.example.data.model.ParsedTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class Esp32WifiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun fetchTelemetry(
        rawEndpoint: String,
        dryCalibrationRaw: Double? = null,
        wetCalibrationRaw: Double? = null
    ): Result<ParsedTelemetry> = withContext(Dispatchers.IO) {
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
                val parsed = Esp32TelemetryParser.parse(body, dryCalibrationRaw, wetCalibrationRaw)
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

    suspend fun sendPumpCommand(
        rawEndpoint: String,
        pumpOn: Boolean,
        autoMode: Boolean,
        minMoisture: Double,
        maxMoisture: Double,
        dryCalibrationRaw: Double? = null,
        wetCalibrationRaw: Double? = null
    ): Result<ParsedTelemetry?> = withContext(Dispatchers.IO) {
        val baseUrl = normalizeUrl(rawEndpoint)?.toHttpUrlOrNull()
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid ESP32 Wi-Fi endpoint."))
        val pumpUrl = baseUrl.newBuilder()
            .encodedPath("/api/pump")
            .query(null)
            .build()
        val bodyJson = JSONObject().apply {
            put("pump", pumpOn)
            put("auto", autoMode)
            put("min", minMoisture)
            put("max", maxMoisture)
        }.toString()

        try {
            val request = Request.Builder()
                .url(pumpUrl)
                .post(bodyJson.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Pump endpoint returned HTTP ${response.code}"))
                }
                val text = response.body?.string().orEmpty()
                val parsed = Esp32TelemetryParser.parse(text, dryCalibrationRaw, wetCalibrationRaw)
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Unable to reach pump controller at $pumpUrl (${e.localizedMessage ?: "error"})"))
        }
    }

    suspend fun discoverMdnsEndpoint(context: Context, timeoutMs: Long = 3500L): String? =
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val nsdManager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
                if (nsdManager == null) {
                    cont.resume(null)
                    return@suspendCancellableCoroutine
                }
                var resolved = false
                lateinit var discoveryListener: NsdManager.DiscoveryListener
                discoveryListener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(serviceType: String) {}
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        if (!resolved && cont.isActive) {
                            resolved = true
                            cont.resume(null)
                        }
                    }
                    override fun onDiscoveryStopped(serviceType: String) {}
                    override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        if (resolved) return
                        if (!serviceInfo.serviceName.contains("soilsense", ignoreCase = true)) return
                        @Suppress("DEPRECATION")
                        nsdManager.resolveService(
                            serviceInfo,
                            object : NsdManager.ResolveListener {
                                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {}
                                override fun onServiceResolved(info: NsdServiceInfo) {
                                    if (!resolved && cont.isActive) {
                                        resolved = true
                                        @Suppress("DEPRECATION")
                                        val host = info.host?.hostAddress
                                        val url = if (host != null) "http://$host:${info.port}/api/sensors" else null
                                        runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
                                        cont.resume(url)
                                    }
                                }
                            }
                        )
                    }
                }
                runCatching {
                    nsdManager.discoverServices("_http._tcp.", NsdManager.PROTOCOL_DNS_SD, discoveryListener)
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
                cont.invokeOnCancellation {
                    runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
                }
            }
        }

    fun normalizeUrl(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || trimmed.contains(" ")) return null
        val withScheme = when {
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> "http://$trimmed"
        }
        val parsed = withScheme.toHttpUrlOrNull() ?: return null
        val normalized = parsed.toString()
        return normalized.takeIf { it.length <= 200 }
    }
}
