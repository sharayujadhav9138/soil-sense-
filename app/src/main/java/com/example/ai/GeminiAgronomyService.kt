package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.example.auth.isFirebaseConfigured
import com.example.data.model.CropPresets
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.localization.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AiAgronomyResponse(
    val sourceLabel: String,
    val summary: String,
    val dosagePlan: String,
    val irrigationAdvice: String
)

object GeminiApiKeyPrefs {
    private const val PREFS_NAME = "soilsense_prefs"
    private const val KEY_GEMINI = "gemini_api_key"

    fun load(context: Context): String =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_GEMINI, "")
            .orEmpty()
            .trim()

    fun save(context: Context, key: String) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GEMINI, key.trim())
            .apply()
    }
}

class GeminiAgronomyService {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun generateSoilDosagePlan(
        context: Context,
        plot: SoilPlot,
        latest: SensorReading,
        recentReadings: List<SensorReading>,
        language: AppLanguage
    ): AiAgronomyResponse = withContext(Dispatchers.IO) {
        val prompt = buildSoilPrompt(plot, latest, recentReadings, language)
        val apiKey = resolveApiKey(context)

        val aiText = when {
            apiKey.isNotBlank() -> callGeminiRestText(apiKey, prompt).getOrNull()
            isFirebaseConfigured(context) -> callFirebaseAiText(prompt).getOrNull()
            else -> null
        }

        if (!aiText.isNullOrBlank()) {
            parseAiSections(aiText, sourceLabel = "Gemini AI")
        } else {
            buildOfflineDosagePlan(plot, latest, language)
        }
    }

    suspend fun diagnoseCropOrSoilImage(
        context: Context,
        bitmap: Bitmap,
        plot: SoilPlot?,
        latest: SensorReading?,
        symptomNote: String,
        language: AppLanguage
    ): AiAgronomyResponse = withContext(Dispatchers.IO) {
        val langName = when (language) {
            AppLanguage.ENGLISH -> "English"
            AppLanguage.HINDI -> "Hindi"
            AppLanguage.MARATHI -> "Marathi"
        }
        val plotCtx = if (plot != null && latest != null) {
            "Plot: ${plot.name}, Crop: ${plot.cropType}, Soil: ${plot.soilType}, Humidity: ${latest.moisturePercent}%, pH: ${latest.ph}, Temp: ${latest.temperatureC}C, N: ${latest.nitrogenPpm} P: ${latest.phosphorusPpm} K: ${latest.potassiumPpm} mg/kg."
        } else {
            "No sensor telemetry linked yet."
        }
        val prompt = """
            You are an expert agronomist. Respond strictly in $langName.
            Analyze this leaf or soil photo. $plotCtx
            Farmer note: ${symptomNote.ifBlank { "Check for nutrient deficiency, fungal disease, or soil stress." }}
            Format response as JSON with keys: "summary", "dosagePlan", "irrigationAdvice".
        """.trimIndent()

        val apiKey = resolveApiKey(context)
        val aiText = when {
            apiKey.isNotBlank() -> callGeminiRestVision(apiKey, prompt, bitmap).getOrNull()
            isFirebaseConfigured(context) -> callFirebaseAiVision(prompt, bitmap).getOrNull()
            else -> null
        }

        if (!aiText.isNullOrBlank()) {
            parseAiSections(aiText, sourceLabel = "Gemini Vision")
        } else {
            val offlineMsg = when (language) {
                AppLanguage.HINDI -> "Gemini AI कुंजी या Firebase कॉन्फ़िगर नहीं है। Profile / Settings में अपनी Gemini API कुंजी जोड़ें या google-services.json लगाएं। ऑफ़लाइन सलाह: पीली पत्तियां नाइट्रोजन/लौह कमी या जड़ में अधिक नमी का संकेत हो सकती हैं।"
                AppLanguage.MARATHI -> "Gemini AI की किंवा Firebase सेटअप केलेले नाही. Settings मध्ये Gemini API key जोडा किंवा google-services.json टाका. ऑफलाइन सल्ला: पिवळी पाने नायट्रोजन कमतरता किंवा जास्त पाण्याचे लक्षण असू शकतात."
                AppLanguage.ENGLISH -> "Gemini AI requires either app/google-services.json (Firebase AI) or a Gemini API key saved in Profile settings. Offline guidance: yellowing lower leaves typically indicate Nitrogen deficiency or over-irrigation; brown necrotic edges often indicate Potassium stress."
            }
            AiAgronomyResponse(
                sourceLabel = "Offline Agronomy Guide",
                summary = offlineMsg,
                dosagePlan = if (plot != null && latest != null) buildOfflineDosagePlan(plot, latest, language).dosagePlan else "Add a plot reading to calculate area-based dosage.",
                irrigationAdvice = "Avoid waterlogging and inspect leaf undersides for pests."
            )
        }
    }

    private fun resolveApiKey(context: Context): String {
        val saved = GeminiApiKeyPrefs.load(context)
        if (saved.isNotBlank()) return saved
        return runCatching {
            val clazz = Class.forName("${context.packageName}.BuildConfig")
            val field = clazz.getDeclaredField("GEMINI_API_KEY")
            (field.get(null) as? String).orEmpty().trim()
        }.getOrDefault("")
    }

    private suspend fun callFirebaseAiText(prompt: String): Result<String> = runCatching {
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel("gemini-2.5-flash")
        model.generateContent(prompt).text.orEmpty()
    }

    private suspend fun callFirebaseAiVision(prompt: String, bitmap: Bitmap): Result<String> = runCatching {
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel("gemini-2.5-flash")
        val input = content {
            image(bitmap)
            text(prompt)
        }
        model.generateContent(input).text.orEmpty()
    }

    private fun callGeminiRestText(apiKey: String, prompt: String): Result<String> = runCatching {
        val bodyObj = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
        }
        executeGeminiRest(apiKey, bodyObj)
    }

    private fun callGeminiRestVision(apiKey: String, prompt: String, bitmap: Bitmap): Result<String> = runCatching {
        val scaled = scaleBitmap(bitmap, 1024)
        val stream = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, stream)
        val b64 = Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)

        val parts = JSONArray()
            .put(JSONObject().put("text", prompt))
            .put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().apply {
                        put("mime_type", "image/jpeg")
                        put("data", b64)
                    }
                )
            )
        val bodyObj = JSONObject().put(
            "contents",
            JSONArray().put(JSONObject().put("parts", parts))
        )
        executeGeminiRest(apiKey, bodyObj)
    }

    private fun executeGeminiRest(apiKey: String, bodyObj: JSONObject): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(bodyObj.toString().toRequestBody("application/json".toMediaType()))
            .build()
        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) error("Gemini HTTP ${resp.code}")
            val json = JSONObject(resp.body?.string().orEmpty())
            val candidates = json.optJSONArray("candidates") ?: return ""
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            return parts.optJSONObject(0)?.optString("text", "").orEmpty()
        }
    }

    private fun buildSoilPrompt(
        plot: SoilPlot,
        latest: SensorReading,
        recentReadings: List<SensorReading>,
        language: AppLanguage
    ): String {
        val langName = when (language) {
            AppLanguage.ENGLISH -> "English"
            AppLanguage.HINDI -> "Hindi"
            AppLanguage.MARATHI -> "Marathi"
        }
        val historyAvgMoist = if (recentReadings.isNotEmpty()) recentReadings.map { it.moisturePercent }.average() else latest.moisturePercent
        return """
            You are a precision agriculture soil scientist. Reply strictly in $langName.
            Plot: ${plot.name}, Crop: ${plot.cropType}, Soil: ${plot.soilType}, Area: ${plot.areaSqm} m².
            Targets: Humidity ${plot.moistureMin}-${plot.moistureMax}%, pH ${plot.phMin}-${plot.phMax}.
            Latest reading: Humidity ${latest.moisturePercent}%, Temp ${latest.temperatureC}C, pH ${latest.ph}, N=${latest.nitrogenPpm} mg/kg, P=${latest.phosphorusPpm} mg/kg, K=${latest.potassiumPpm} mg/kg.
            Recent avg humidity (${recentReadings.size} readings): ${String.format(Locale.US, "%.1f", historyAvgMoist)}%.
            Give practical dosage scaled for ${plot.areaSqm} m² (Urea/DAP/MOP/Compost/Lime/Gypsum as needed) and irrigation guidance.
            Return ONLY JSON: {"summary":"...","dosagePlan":"...","irrigationAdvice":"..."}
        """.trimIndent()
    }

    private fun parseAiSections(rawText: String, sourceLabel: String): AiAgronomyResponse {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        return runCatching {
            val start = cleaned.indexOf('{')
            val end = cleaned.lastIndexOf('}')
            val json = JSONObject(if (start >= 0 && end > start) cleaned.substring(start, end + 1) else cleaned)
            AiAgronomyResponse(
                sourceLabel = sourceLabel,
                summary = json.optString("summary").ifBlank { cleaned },
                dosagePlan = json.optString("dosagePlan"),
                irrigationAdvice = json.optString("irrigationAdvice")
            )
        }.getOrElse {
            AiAgronomyResponse(
                sourceLabel = sourceLabel,
                summary = cleaned,
                dosagePlan = "",
                irrigationAdvice = ""
            )
        }
    }

    fun buildOfflineDosagePlan(
        plot: SoilPlot,
        latest: SensorReading,
        language: AppLanguage
    ): AiAgronomyResponse {
        val preset = CropPresets.findForCrop(plot.cropType)
        val nTarget = preset?.nitrogenTargetPpm ?: 250.0
        val pTarget = preset?.phosphorusTargetPpm ?: 20.0
        val kTarget = preset?.potassiumTargetPpm ?: 160.0
        val areaHa = (plot.areaSqm.coerceAtLeast(1.0) / 10_000.0)

        val nDeficitKg = ((nTarget - latest.nitrogenPpm).coerceAtLeast(0.0) * 0.25 * areaHa)
        val ureaKg = nDeficitKg / 0.46
        val pDeficitKg = ((pTarget - latest.phosphorusPpm).coerceAtLeast(0.0) * 0.5 * areaHa)
        val dapKg = pDeficitKg / 0.46
        val kDeficitKg = ((kTarget - latest.potassiumPpm).coerceAtLeast(0.0) * 0.25 * areaHa)
        val mopKg = kDeficitKg / 0.60

        val dosageLines = mutableListOf<String>()
        if (latest.nitrogenPpm in 0.1..(nTarget - 1)) {
            dosageLines.add("• Urea (~46% N): ${String.format(Locale.US, "%.2f", ureaKg.coerceAtLeast(0.1))} kg for ${plot.areaSqm.toInt()} m² (or ${String.format(Locale.US, "%.1f", (plot.areaSqm * 0.25))} kg vermicompost)")
        }
        if (latest.phosphorusPpm in 0.1..(pTarget - 1)) {
            dosageLines.add("• DAP / SSP (~46% P2O5): ${String.format(Locale.US, "%.2f", dapKg.coerceAtLeast(0.1))} kg for ${plot.areaSqm.toInt()} m²")
        }
        if (latest.potassiumPpm in 0.1..(kTarget - 1)) {
            dosageLines.add("• MOP (~60% K2O): ${String.format(Locale.US, "%.2f", mopKg.coerceAtLeast(0.1))} kg for ${plot.areaSqm.toInt()} m²")
        }
        if (latest.ph < plot.phMin) {
            val limeKg = ((plot.phMin - latest.ph) * 0.15 * plot.areaSqm).coerceAtLeast(0.5)
            dosageLines.add("• Agricultural Lime: ${String.format(Locale.US, "%.1f", limeKg)} kg to raise pH toward ${plot.phMin}")
        } else if (latest.ph > plot.phMax) {
            val gypsumKg = ((latest.ph - plot.phMax) * 0.12 * plot.areaSqm).coerceAtLeast(0.5)
            dosageLines.add("• Gypsum + Organic Compost: ${String.format(Locale.US, "%.1f", gypsumKg)} kg to buffer pH down")
        }
        if (dosageLines.isEmpty()) {
            dosageLines.add("• NPK and pH are well balanced for ${plot.cropType}. Continue maintenance compost (${String.format(Locale.US, "%.1f", (plot.areaSqm * 0.15).coerceAtLeast(1.0))} kg).")
        }

        val irrigationMsg = when {
            latest.moisturePercent < plot.moistureMin -> "Humidity is ${latest.moisturePercent.toInt()}% (below ${plot.moistureMin.toInt()}%). Run drip/watering to bring root zone to ${(plot.moistureMin + plot.moistureMax).toInt() / 2}%."
            latest.moisturePercent > plot.moistureMax -> "Soil is saturated (${latest.moisturePercent.toInt()}%). Skip next irrigation cycle and verify drainage."
            else -> "Moisture (${latest.moisturePercent.toInt()}%) is optimal inside ${plot.moistureMin.toInt()}–${plot.moistureMax.toInt()}%."
        }

        val summaryText = when (language) {
            AppLanguage.HINDI -> "${plot.cropType} (${plot.areaSqm.toInt()} m²) के लिए क्षेत्रफल-आधारित पोषक और pH विश्लेषण तैयार है।"
            AppLanguage.MARATHI -> "${plot.cropType} (${plot.areaSqm.toInt()} m²) साठी क्षेत्रफळानुसार खत व pH विश्लेषण तयार आहे."
            AppLanguage.ENGLISH -> "Area-calibrated dosage plan for ${plot.cropType} (${plot.areaSqm.toInt()} m²) based on latest NPK, pH, and humidity."
        }

        return AiAgronomyResponse(
            sourceLabel = "Offline Agronomy Calculator",
            summary = summaryText,
            dosagePlan = dosageLines.joinToString("\n"),
            irrigationAdvice = irrigationMsg
        )
    }

    private fun scaleBitmap(source: Bitmap, maxDim: Int): Bitmap {
        val w = source.width
        val h = source.height
        if (w <= maxDim && h <= maxDim) return source
        val ratio = maxDim.toFloat() / maxOf(w, h)
        return Bitmap.createScaledBitmap(source, (w * ratio).toInt(), (h * ratio).toInt(), true)
    }
}
