package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AgronomyAdvisor
import com.example.data.model.ConnectionType
import com.example.data.model.Esp32Device
import com.example.data.model.InsightSeverity
import com.example.data.model.MetricStatus
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.data.model.UserProfile
import com.example.hardware.BleHardwareState
import com.example.hardware.BleLinkStatus
import com.example.localization.AppStrings
import com.example.localization.LocalAppStrings
import com.example.ui.components.SoilSenseTopBar
import com.example.ui.components.StatusBadgePill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSoilTelemetryColors
import com.example.weather.WeatherForecastSummary
import java.util.Locale
import java.util.concurrent.TimeUnit

@Composable
fun DashboardScreen(
    profile: UserProfile,
    plots: List<SoilPlot>,
    devices: List<Esp32Device>,
    readings: List<SensorReading>,
    selectedPlotId: String?,
    bleState: BleHardwareState,
    isBusy: Boolean,
    weatherSummary: WeatherForecastSummary? = null,
    pendingSyncCount: Int = 0,
    onSelectPlot: (String?) -> Unit,
    onOpenParameters: () -> Unit,
    onOpenTipsTab: () -> Unit,
    onOpenPlots: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenLogReading: () -> Unit,
    onSyncWifiDevice: (Esp32Device, String?) -> Unit,
    onToggleIrrigation: (SoilPlot, Boolean, Boolean, Esp32Device?) -> Unit = { _, _, _, _ -> },
    onRefreshWeather: (String) -> Unit = {},
    onFlushSync: () -> Unit = {}
) {
    val telemetry = LocalSoilTelemetryColors.current
    val strings = LocalAppStrings.current
    val tempUnit = profile.resolvedTempUnit()
    val activePlot = plots.firstOrNull { it.id == selectedPlotId } ?: plots.firstOrNull()
    val activeReadings = remember(readings, activePlot) {
        if (activePlot == null) emptyList() else readings.filter { it.plotId == activePlot.id }
    }
    val latestReading = activeReadings.firstOrNull()
    val assignedDevice = remember(devices, activePlot) {
        if (activePlot == null) null
        else devices.firstOrNull { it.assignedPlotId == activePlot.id || it.id == activePlot.linkedDeviceId }
            ?: devices.firstOrNull { it.assignedPlotId.isNullOrBlank() }
    }
    val esp32Connected = bleState.status == BleLinkStatus.CONNECTED
    val firstName = profile.fullName.trim().substringBefore(" ").ifBlank { "Grower" }

    Column(modifier = Modifier.fillMaxSize()) {
        SoilSenseTopBar(
            title = strings.appName,
            esp32Connected = esp32Connected,
            pairedDevicesCount = devices.size,
            onEsp32PillClick = onOpenDevices
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Prototype Greeting & Plot Selector
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = strings.greeting(firstName),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (profile.farmName.isNotBlank()) {
                                "${profile.farmName} • ${strings.soilHealthToday}"
                            } else {
                                strings.soilHealthToday
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (plots.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(plots, key = { it.id }) { plot ->
                                    FilterChip(
                                        selected = activePlot?.id == plot.id,
                                        onClick = { onSelectPlot(plot.id) },
                                        label = { Text(plot.name) },
                                        modifier = Modifier.testTag("home_plot_chip_${plot.id}")
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = false,
                                        onClick = onOpenPlots,
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        label = { Text(strings.plotsLabel) },
                                        modifier = Modifier.testTag("home_manage_plots_chip")
                                    )
                                }
                            }
                        }
                    }
                }

                // Case 1: No plots created yet
                if (activePlot == null) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Eco,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = strings.emptyPlotsTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = strings.emptyPlotsBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = onOpenPlots,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("dashboard_add_first_plot_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.createSoilPlot)
                                }
                            }
                        }
                    }
                } else {
                    // Quick Action Row (Log Reading + Sync/Connect ESP32)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onOpenLogReading,
                                enabled = !isBusy,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dashboard_log_reading_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.logReading)
                            }

                            FilledTonalButton(
                                onClick = {
                                    if (assignedDevice != null && assignedDevice.resolvedConnectionType() == ConnectionType.WIFI) {
                                        onSyncWifiDevice(assignedDevice, activePlot.id)
                                    } else {
                                        onOpenDevices()
                                    }
                                },
                                enabled = !isBusy,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dashboard_sync_esp32_button")
                            ) {
                                Icon(
                                    imageVector = if (assignedDevice?.resolvedConnectionType() == ConnectionType.WIFI) {
                                        Icons.Rounded.Sync
                                    } else {
                                        Icons.Rounded.Memory
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (assignedDevice?.resolvedConnectionType() == ConnectionType.WIFI) {
                                        strings.syncEsp32
                                    } else {
                                        strings.esp32Hub
                                    }
                                )
                            }
                        }
                    }

                    // Case 2: Plot exists, waiting for first real sensor reading
                    if (latestReading == null) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(22.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Sensors,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = strings.emptyReadingsTitle,
                                        style = MaterialTheme.typography.titleLarge,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = strings.emptyReadingsBody,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = "Active zone: ${activePlot.name} (${activePlot.cropType}) • Target ${activePlot.moistureMin.toInt()}–${activePlot.moistureMax.toInt()}% humidity • pH ${String.format(Locale.US, "%.1f", activePlot.phMin)}–${String.format(Locale.US, "%.1f", activePlot.phMax)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        val health = AgronomyAdvisor.overallHealth(activePlot, latestReading, strings)
                        val healthColor = when (health.severity) {
                            InsightSeverity.OPTIMAL -> telemetry.optimal
                            InsightSeverity.WARNING -> telemetry.warning
                            InsightSeverity.CRITICAL -> telemetry.critical
                        }
                        val phStatus = AgronomyAdvisor.phStatus(latestReading.ph, activePlot, strings)
                        val humidityStatus = AgronomyAdvisor.humidityStatus(latestReading.moisturePercent, activePlot, strings)
                        val tempStatus = AgronomyAdvisor.tempStatus(latestReading.temperatureC, strings, activePlot)
                        val allTips = AgronomyAdvisor.evaluate(activePlot, latestReading, strings)
                        val topTip = allTips.firstOrNull { it.severity != InsightSeverity.OPTIMAL } ?: allTips.first()

                        // Prototype Overall Soil Health Card
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.5.dp, healthColor.copy(alpha = 0.45f)),
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenParameters)
                                    .testTag("home_overall_health_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 20.dp, horizontal = 18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = health.grade,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 36.sp,
                                        color = healthColor
                                    )
                                    Text(
                                        text = strings.overallSoilHealth,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = health.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        // Prototype 2-Column Tappable Sensor Tiles: Soil pH + Soil Humidity
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                HomeSensorTile(
                                    icon = Icons.Rounded.Science,
                                    iconTint = telemetry.optimal,
                                    label = strings.soilPh,
                                    value = String.format(Locale.US, "%.1f", latestReading.ph),
                                    status = phStatus,
                                    onClick = onOpenParameters,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_ph_tile")
                                )
                                HomeSensorTile(
                                    icon = Icons.Rounded.WaterDrop,
                                    iconTint = telemetry.moisture,
                                    label = strings.soilHumidity,
                                    value = "${String.format(Locale.US, "%.0f", latestReading.moisturePercent)}%",
                                    status = humidityStatus,
                                    onClick = onOpenParameters,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_humidity_tile")
                                )
                            }
                        }

                        // Soil Temperature Tile (tappable -> Soil Parameters)
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenParameters)
                                    .testTag("home_temp_tile")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeviceThermostat,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Column {
                                            Text(
                                                text = strings.soilTemperature,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = tempUnit.format(latestReading.temperatureC),
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 24.sp,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        StatusBadgePill(status = tempStatus)
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = strings.detailsLabel,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Prototype 3-Column Nutrients (NPK) Card
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenParameters)
                                    .testTag("home_npk_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = strings.nutrientsNpk,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = strings.detailsLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        HomeNpkBox("N", latestReading.nitrogenPpm.toInt(), Modifier.weight(1f))
                                        HomeNpkBox("P", latestReading.phosphorusPpm.toInt(), Modifier.weight(1f))
                                        HomeNpkBox("K", latestReading.potassiumPpm.toInt(), Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        // Prototype Today's Recommendation Card
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_recommendation_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = strings.todaysRecommendation,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        TextButton(
                                            onClick = onOpenTipsTab,
                                            modifier = Modifier.testTag("home_all_tips_button")
                                        ) {
                                            Text(strings.allTips)
                                        }
                                    }
                                    Text(
                                        text = topTip.detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Relative Timestamp Footer
                        item {
                            val updatedLabel = formatRelativeTimestamp(latestReading.createdAt?.toDate()?.time, strings)
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenParameters,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("home_inspect_parameters_button")
                                ) {
                                    Text(strings.viewDetailedParameters)
                                }
                                Text(
                                    text = "$updatedLabel • ${latestReading.resolvedSource().label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Smart Irrigation & Pump Relay Card
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = strings.irrigationControlTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = if (activePlot.pumpOn) strings.pumpOnLabel else strings.pumpOffLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (activePlot.pumpOn) telemetry.optimal else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = activePlot.pumpOn,
                                        onCheckedChange = { on ->
                                            onToggleIrrigation(activePlot, on, activePlot.autoIrrigation, assignedDevice)
                                        }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${strings.autoIrrigationLabel} (<${activePlot.moistureMin.toInt()}%)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Switch(
                                        checked = activePlot.autoIrrigation,
                                        onCheckedChange = { auto ->
                                            onToggleIrrigation(activePlot, activePlot.pumpOn, auto, assignedDevice)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Weather & Rain Skip Card
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = if (weatherSummary?.shouldSkipIrrigation == true) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WbSunny,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(
                                        text = strings.weatherRainSkipTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = weatherSummary?.let {
                                            "${it.locationLabel} (${tempUnit.format(it.currentTempC)}) • ${it.advisoryText}"
                                        } ?: if (profile.location.isNotBlank()) {
                                            "Tap refresh for rain-skip forecast (${profile.location})"
                                        } else {
                                            "Set your farm location in Profile for local rain-skip alerts."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (profile.location.isNotBlank()) {
                                IconButton(onClick = { onRefreshWeather(profile.location) }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh weather")
                                }
                            }
                        }
                    }
                }

                if (pendingSyncCount > 0) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onFlushSync)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.CloudQueue, contentDescription = null)
                                Text(
                                    text = "${strings.pendingSyncLabel(pendingSyncCount)} • Tap to sync",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeSensorTile(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    status: MetricStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            StatusBadgePill(status = status)
        }
    }
}

@Composable
private fun HomeNpkBox(
    symbol: String,
    value: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = symbol,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = value.toString(),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "mg/kg",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatRelativeTimestamp(epochMillis: Long?, strings: AppStrings): String {
    if (epochMillis == null) return strings.updatedJustNow
    val diffMs = (System.currentTimeMillis() - epochMillis).coerceAtLeast(0L)
    val mins = TimeUnit.MILLISECONDS.toMinutes(diffMs)
    val hours = TimeUnit.MILLISECONDS.toHours(diffMs)
    val days = TimeUnit.MILLISECONDS.toDays(diffMs)
    return when {
        mins < 1 -> strings.updatedJustNow
        mins < 60 -> strings.updatedMinAgo(mins)
        hours < 24 -> strings.updatedHrAgo(hours)
        else -> strings.updatedDayAgo(days)
    }
}
