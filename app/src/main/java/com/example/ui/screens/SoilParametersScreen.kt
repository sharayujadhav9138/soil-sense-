package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AgronomyAdvisor
import com.example.data.model.Esp32Device
import com.example.data.model.InsightSeverity
import com.example.data.model.MetricStatus
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.data.model.TempUnit
import com.example.hardware.BleHardwareState
import com.example.hardware.BleLinkStatus
import com.example.localization.LocalAppStrings
import com.example.ui.components.LinearGradientScaleBar
import com.example.ui.components.MoistureRadialGauge
import com.example.ui.components.NpkBarGroup
import com.example.ui.components.SoilSenseTopBar
import com.example.ui.components.StatusBadgePill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSoilTelemetryColors
import java.util.Locale

@Composable
fun SoilParametersScreen(
    plot: SoilPlot?,
    latestReading: SensorReading?,
    devices: List<Esp32Device>,
    bleState: BleHardwareState,
    tempUnit: TempUnit,
    onBack: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenLogReading: () -> Unit
) {
    val telemetry = LocalSoilTelemetryColors.current
    val strings = LocalAppStrings.current
    val esp32Connected = bleState.status == BleLinkStatus.CONNECTED
    val isSensorOnline = esp32Connected || devices.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        SoilSenseTopBar(
            title = strings.soilParametersTitle,
            esp32Connected = esp32Connected,
            pairedDevicesCount = devices.size,
            onBack = onBack,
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
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (plot != null) {
                    item {
                        Text(
                            text = "${plot.name} • ${plot.cropType} (${plot.resolvedSoilType().label})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (plot == null || latestReading == null) {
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
                                    text = strings.noLiveParamsTitle,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = strings.noLiveParamsBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (plot != null) {
                                        Button(
                                            onClick = onOpenLogReading,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("params_log_reading_button")
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.logReading)
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = onOpenDevices,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("params_open_esp32_button")
                                    ) {
                                        Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.connectEsp32)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // 1. Soil pH Card
                    item {
                        val phStatus = AgronomyAdvisor.phStatus(latestReading.ph, plot, strings)
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("params_ph_card")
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
                                    Column {
                                        Text(
                                            text = strings.soilPhLevel,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "${String.format(Locale.US, "%.1f", plot.phMin)}–${String.format(Locale.US, "%.1f", plot.phMax)} pH",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusBadgePill(status = phStatus)
                                }
                                Text(
                                    text = String.format(Locale.US, "%.1f", latestReading.ph),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 32.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                LinearGradientScaleBar(
                                    value = latestReading.ph,
                                    min = 4.0,
                                    max = 10.0,
                                    leftLabel = strings.acidicLabel,
                                    rightLabel = strings.alkalineLabel,
                                    gradientColors = listOf(
                                        telemetry.phAcidic,
                                        telemetry.warning,
                                        telemetry.phNeutral,
                                        telemetry.moisture,
                                        telemetry.phAlkaline
                                    )
                                )
                            }
                        }
                    }

                    // 2. Soil Humidity Card
                    item {
                        val humidityStatus = AgronomyAdvisor.humidityStatus(latestReading.moisturePercent, plot, strings)
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("params_humidity_card")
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
                                    Column {
                                        Text(
                                            text = strings.soilHumidity,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "${plot.moistureMin.toInt()}–${plot.moistureMax.toInt()}%",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusBadgePill(status = humidityStatus)
                                }

                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    MoistureRadialGauge(
                                        moisturePercent = latestReading.moisturePercent,
                                        minTarget = plot.moistureMin,
                                        maxTarget = plot.moistureMax
                                    )
                                }

                                LinearGradientScaleBar(
                                    value = latestReading.moisturePercent,
                                    min = 0.0,
                                    max = 100.0,
                                    leftLabel = strings.dryLabel,
                                    rightLabel = strings.wetLabel,
                                    gradientColors = listOf(
                                        telemetry.drySand,
                                        telemetry.optimal,
                                        telemetry.moisture
                                    )
                                )
                            }
                        }
                    }

                    // 3. Soil Temperature Card
                    item {
                        val tempStatus = AgronomyAdvisor.tempStatus(latestReading.temperatureC, strings, plot)
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("params_temp_card")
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
                                    Column {
                                        Text(
                                            text = strings.soilTemperature,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "10–34°C",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusBadgePill(status = tempStatus)
                                }
                                Text(
                                    text = tempUnit.format(latestReading.temperatureC),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 32.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                LinearGradientScaleBar(
                                    value = latestReading.temperatureC,
                                    min = 0.0,
                                    max = 50.0,
                                    leftLabel = strings.coldLabel,
                                    rightLabel = strings.hotLabel,
                                    gradientColors = listOf(
                                        telemetry.moisture,
                                        telemetry.optimal,
                                        telemetry.warning,
                                        telemetry.critical
                                    )
                                )
                            }
                        }
                    }

                    // 4. NPK Nutrients Card
                    item {
                        val nStatus = AgronomyAdvisor.nitrogenStatus(latestReading.nitrogenPpm, strings, plot)
                        val pStatus = AgronomyAdvisor.phosphorusStatus(latestReading.phosphorusPpm, strings, plot)
                        val kStatus = AgronomyAdvisor.potassiumStatus(latestReading.potassiumPpm, strings, plot)

                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("params_npk_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = strings.npkNutrientsTitle,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ParameterNpkTile(
                                        symbol = "N",
                                        value = latestReading.nitrogenPpm.toInt(),
                                        status = nStatus,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ParameterNpkTile(
                                        symbol = "P",
                                        value = latestReading.phosphorusPpm.toInt(),
                                        status = pStatus,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ParameterNpkTile(
                                        symbol = "K",
                                        value = latestReading.potassiumPpm.toInt(),
                                        status = kStatus,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                NpkBarGroup(
                                    nitrogenPpm = latestReading.nitrogenPpm,
                                    phosphorusPpm = latestReading.phosphorusPpm,
                                    potassiumPpm = latestReading.potassiumPpm
                                )
                            }
                        }
                    }
                }

                // 5. Sensor Status Card
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("params_sensor_status_card")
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strings.sensorStatusTitle,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = when {
                                            esp32Connected -> bleState.connectedName ?: bleState.connectedAddress.orEmpty()
                                            devices.isNotEmpty() -> strings.esp32Ready(devices.size)
                                            else -> strings.noEsp32Paired
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadgePill(
                                    status = MetricStatus(
                                        label = if (esp32Connected) strings.statusOnline else if (isSensorOnline) strings.statusReady else strings.statusStandby,
                                        severity = if (esp32Connected) InsightSeverity.OPTIMAL else InsightSeverity.WARNING
                                    )
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (plot != null) {
                                    Button(
                                        onClick = onOpenLogReading,
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("params_quick_log_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.logReading)
                                    }
                                }
                                FilledTonalButton(
                                    onClick = onOpenDevices,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("params_manage_esp32_button")
                                ) {
                                    Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.esp32Hub)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParameterNpkTile(
    symbol: String,
    value: Int,
    status: MetricStatus,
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
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = symbol,
                style = MaterialTheme.typography.titleMedium,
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
            Spacer(modifier = Modifier.height(2.dp))
            StatusBadgePill(status = status)
        }
    }
}
