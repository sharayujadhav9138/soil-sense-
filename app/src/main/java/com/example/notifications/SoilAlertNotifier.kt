package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.AgronomyAdvisor
import com.example.data.model.InsightSeverity
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.localization.AppStrings
import com.example.localization.LanguagePreferences
import com.example.localization.stringsForLanguage
import java.util.Locale

object SoilAlertNotifier {
    private const val CHANNEL_ID = "soilsense_soil_alerts"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Soil Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Alerts when soil humidity, pH, or temperature drifts outside plot targets."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyIfOutOfRange(
        context: Context,
        plot: SoilPlot,
        reading: SensorReading,
        strings: AppStrings = stringsForLanguage(LanguagePreferences.load(context))
    ) {
        if (!LanguagePreferences.loadSoilAlertsEnabled(context)) return
        if (!hasNotificationPermission(context)) return

        val phStatus = AgronomyAdvisor.phStatus(reading.ph, plot, strings)
        val humidityStatus = AgronomyAdvisor.humidityStatus(reading.moisturePercent, plot, strings)
        val tempStatus = AgronomyAdvisor.tempStatus(reading.temperatureC, strings)

        val alerts = buildList {
            if (humidityStatus.severity != InsightSeverity.OPTIMAL) {
                add("${strings.soilHumidity}: ${String.format(Locale.US, "%.1f", reading.moisturePercent)}% (${humidityStatus.label})")
            }
            if (phStatus.severity != InsightSeverity.OPTIMAL) {
                add("${strings.soilPh}: ${String.format(Locale.US, "%.1f", reading.ph)} (${phStatus.label})")
            }
            if (tempStatus.severity != InsightSeverity.OPTIMAL) {
                add("${strings.soilTemperature}: ${String.format(Locale.US, "%.1f", reading.temperatureC)}°C (${tempStatus.label})")
            }
        }
        if (alerts.isEmpty()) return

        ensureChannel(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            plot.id.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isCritical = humidityStatus.severity == InsightSeverity.CRITICAL
        val title = if (isCritical) {
            "Critical Soil Alert — ${plot.name}"
        } else {
            "Soil Attention Needed — ${plot.name}"
        }
        val body = alerts.joinToString(" • ")

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (isCritical) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(plot.id.hashCode(), notification)
        }
    }
}
