package com.example.data.model

import com.example.localization.AppLanguage

data class CropPreset(
    val id: String,
    val englishName: String,
    val hindiName: String,
    val marathiName: String,
    val recommendedSoil: SoilType,
    val moistureMin: Double,
    val moistureMax: Double,
    val phMin: Double,
    val phMax: Double,
    val tempMinC: Double,
    val tempMaxC: Double,
    val nitrogenTargetPpm: Double,
    val phosphorusTargetPpm: Double,
    val potassiumTargetPpm: Double
) {
    fun displayName(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> englishName
        AppLanguage.HINDI -> hindiName
        AppLanguage.MARATHI -> marathiName
    }
}

object CropPresets {
    val all: List<CropPreset> = listOf(
        CropPreset(
            id = "tomato",
            englishName = "Tomato",
            hindiName = "टमाटर",
            marathiName = "टोमॅटो",
            recommendedSoil = SoilType.LOAM,
            moistureMin = 40.0,
            moistureMax = 68.0,
            phMin = 6.0,
            phMax = 7.0,
            tempMinC = 18.0,
            tempMaxC = 30.0,
            nitrogenTargetPpm = 260.0,
            phosphorusTargetPpm = 25.0,
            potassiumTargetPpm = 180.0
        ),
        CropPreset(
            id = "onion",
            englishName = "Onion",
            hindiName = "प्याज",
            marathiName = "कांदा",
            recommendedSoil = SoilType.LOAM,
            moistureMin = 35.0,
            moistureMax = 60.0,
            phMin = 6.0,
            phMax = 7.2,
            tempMinC = 15.0,
            tempMaxC = 28.0,
            nitrogenTargetPpm = 240.0,
            phosphorusTargetPpm = 20.0,
            potassiumTargetPpm = 160.0
        ),
        CropPreset(
            id = "sugarcane",
            englishName = "Sugarcane",
            hindiName = "गन्ना",
            marathiName = "ऊस",
            recommendedSoil = SoilType.CLAY,
            moistureMin = 50.0,
            moistureMax = 78.0,
            phMin = 6.2,
            phMax = 7.6,
            tempMinC = 20.0,
            tempMaxC = 35.0,
            nitrogenTargetPpm = 300.0,
            phosphorusTargetPpm = 22.0,
            potassiumTargetPpm = 200.0
        ),
        CropPreset(
            id = "cotton",
            englishName = "Cotton",
            hindiName = "कपास",
            marathiName = "कापूस",
            recommendedSoil = SoilType.CLAY,
            moistureMin = 35.0,
            moistureMax = 65.0,
            phMin = 6.0,
            phMax = 8.0,
            tempMinC = 20.0,
            tempMaxC = 35.0,
            nitrogenTargetPpm = 250.0,
            phosphorusTargetPpm = 18.0,
            potassiumTargetPpm = 175.0
        ),
        CropPreset(
            id = "wheat",
            englishName = "Wheat",
            hindiName = "गेहूं",
            marathiName = "गहू",
            recommendedSoil = SoilType.LOAM,
            moistureMin = 38.0,
            moistureMax = 62.0,
            phMin = 6.0,
            phMax = 7.5,
            tempMinC = 12.0,
            tempMaxC = 26.0,
            nitrogenTargetPpm = 260.0,
            phosphorusTargetPpm = 20.0,
            potassiumTargetPpm = 160.0
        ),
        CropPreset(
            id = "grapes",
            englishName = "Grapes",
            hindiName = "अंगूर",
            marathiName = "द्राक्षे",
            recommendedSoil = SoilType.SANDY,
            moistureMin = 30.0,
            moistureMax = 58.0,
            phMin = 6.0,
            phMax = 7.2,
            tempMinC = 16.0,
            tempMaxC = 32.0,
            nitrogenTargetPpm = 220.0,
            phosphorusTargetPpm = 22.0,
            potassiumTargetPpm = 210.0
        ),
        CropPreset(
            id = "pomegranate",
            englishName = "Pomegranate",
            hindiName = "अनार",
            marathiName = "डाळिंब",
            recommendedSoil = SoilType.SANDY,
            moistureMin = 28.0,
            moistureMax = 55.0,
            phMin = 6.2,
            phMax = 7.5,
            tempMinC = 18.0,
            tempMaxC = 34.0,
            nitrogenTargetPpm = 230.0,
            phosphorusTargetPpm = 18.0,
            potassiumTargetPpm = 180.0
        ),
        CropPreset(
            id = "chilli",
            englishName = "Chilli",
            hindiName = "मिर्च",
            marathiName = "मिरची",
            recommendedSoil = SoilType.LOAM,
            moistureMin = 40.0,
            moistureMax = 65.0,
            phMin = 5.8,
            phMax = 7.0,
            tempMinC = 18.0,
            tempMaxC = 32.0,
            nitrogenTargetPpm = 250.0,
            phosphorusTargetPpm = 22.0,
            potassiumTargetPpm = 175.0
        )
    )

    fun findForCrop(cropType: String): CropPreset? {
        val needle = cropType.trim().lowercase()
        if (needle.isEmpty()) return null
        return all.firstOrNull { preset ->
            needle.contains(preset.englishName.lowercase()) ||
                needle.contains(preset.hindiName.lowercase()) ||
                needle.contains(preset.marathiName.lowercase())
        }
    }
}
