package com.example.navigation

object SoilSenseRoutes {
    // Top-level bottom navigation tabs
    const val HOME = "home"
    const val HISTORY = "history"
    const val TIPS = "tips"
    const val PROFILE = "profile"

    // Dedicated detail, hardware, and form screens
    const val SOIL_PARAMETERS = "soil_parameters"
    const val LOG_READING = "log_reading"
    const val ESP32_DEVICES = "esp32_devices"
    const val ESP32_GUIDE = "esp32_guide"
    const val PLOTS = "plots"
    const val SENSOR_CALIBRATION = "sensor_calibration"
    const val EDIT_PROFILE = "edit_profile"
    const val CROP_SCAN = "crop_scan"

    val topLevelRoutes = setOf(HOME, HISTORY, TIPS, PROFILE)
}
