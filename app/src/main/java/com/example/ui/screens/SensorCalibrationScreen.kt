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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Esp32Device
import com.example.hardware.BleHardwareState
import com.example.hardware.BleLinkStatus
import com.example.hardware.CalibrationStore
import com.example.localization.LocalAppStrings
import com.example.ui.components.SoilSenseTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SensorCalibrationScreen(
    devices: List<Esp32Device>,
    bleState: BleHardwareState,
    onBack: () -> Unit,
    onOpenDevices: () -> Unit,
    onCalibrationComplete: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var selectedDeviceId by rememberSaveable { mutableStateOf<String?>(devices.firstOrNull()?.id) }
    var calibrationRecord by remember(selectedDeviceId) {
        mutableStateOf(CalibrationStore.loadPhCalibration(context, selectedDeviceId))
    }
    var bufferReadingText by rememberSaveable {
        mutableStateOf(
            bleState.lastTelemetry?.ph?.let { String.format(Locale.US, "%.2f", it) } ?: "7.00"
        )
    }
    var timerRunning by remember { mutableStateOf(false) }
    var remainingSeconds by remember { mutableIntStateOf(30) }

    LaunchedEffect(timerRunning) {
        if (timerRunning) {
            while (remainingSeconds > 0) {
                delay(1000L)
                remainingSeconds--
            }
            timerRunning = false
        }
    }

    val progress = (30 - remainingSeconds) / 30f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        SoilSenseTopBar(
            title = strings.sensorCalibrationTitle,
            esp32Connected = bleState.status == BleLinkStatus.CONNECTED,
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
                    .widthIn(max = 700.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Step 1: Soil pH 7.0 Buffer Calibration
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Science,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = strings.phCalibrationTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text(
                                text = strings.phCalibrationSteps,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (devices.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(devices, key = { it.id }) { dev ->
                                        FilterChip(
                                            selected = selectedDeviceId == dev.id,
                                            onClick = { selectedDeviceId = dev.id },
                                            label = { Text(dev.name) }
                                        )
                                    }
                                    item {
                                        FilterChip(
                                            selected = selectedDeviceId == null,
                                            onClick = { selectedDeviceId = null },
                                            label = { Text("Default Probe") }
                                        )
                                    }
                                }
                            }

                            val parsedBufferPh = bufferReadingText.toDoubleOrNull()?.coerceIn(4.0, 10.0)
                            val previewOffset = parsedBufferPh?.let { (7.0 - it).coerceIn(-3.0, 3.0) }
                            OutlinedTextField(
                                value = bufferReadingText,
                                onValueChange = { bufferReadingText = it },
                                label = { Text("Measured probe value in pH 7.0 buffer") },
                                supportingText = {
                                    val savedText = if (calibrationRecord.lastCalibratedAtMs > 0L) {
                                        val dateStr = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
                                            .format(Date(calibrationRecord.lastCalibratedAtMs))
                                        "Saved offset: ${String.format(Locale.US, "%+.2f", calibrationRecord.offsetPh)} pH ($dateStr)"
                                    } else {
                                        "No saved offset yet (0.00 pH)"
                                    }
                                    val previewText = previewOffset?.let {
                                        " • New offset: ${String.format(Locale.US, "%+.2f", it)} pH"
                                    }.orEmpty()
                                    Text(savedText + previewText)
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (calibrationRecord.lastCalibratedAtMs > 0L) {
                                TextButton(
                                    onClick = {
                                        CalibrationStore.resetPhCalibration(context, selectedDeviceId)
                                        calibrationRecord = CalibrationStore.loadPhCalibration(context, selectedDeviceId)
                                        bufferReadingText = "7.00"
                                    }
                                ) {
                                    Text("Reset saved pH offset")
                                }
                            }

                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = if (remainingSeconds == 0) "READY" else "${remainingSeconds}s",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 36.sp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Text(
                                        text = when {
                                            remainingSeconds == 0 -> "pH 7.0 baseline stabilized"
                                            timerRunning -> "Keep probe still in pH 7.0 buffer..."
                                            else -> "Press Start Timer when probe is submerged"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (remainingSeconds == 0) {
                                    Button(
                                        onClick = {
                                            val measured = (bufferReadingText.toDoubleOrNull() ?: 7.0).coerceIn(4.0, 10.0)
                                            val saved = CalibrationStore.savePhCalibration(context, selectedDeviceId, measured)
                                            calibrationRecord = saved
                                            onCalibrationComplete(
                                                "pH 7.0 calibration saved (${String.format(Locale.US, "%+.2f", saved.offsetPh)} pH offset applied)."
                                            )
                                            onBack()
                                        },
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("calibration_complete_button")
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.confirmCalibration)
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            if (!timerRunning) {
                                                remainingSeconds = 30
                                                timerRunning = true
                                            }
                                        },
                                        enabled = !timerRunning,
                                        shape = MaterialTheme.shapes.medium,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("calibration_start_button")
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (timerRunning) strings.stabilizing else strings.start30sTimer)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        timerRunning = false
                                        remainingSeconds = 30
                                    },
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("calibration_reset_button")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset timer", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Step 2: Soil Humidity Capacitive ADC Calibration
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WaterDrop,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = strings.adcOffsetsTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Each paired ESP32 node stores its Dry Air ADC (0%) and Wet Water ADC (100%) values in your cloud account. Typical 12-bit ESP32 values are Dry ~3200 and Wet ~1350.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (devices.isNotEmpty()) {
                                devices.forEach { device ->
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(device.name, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    text = "Dry ADC: ${device.dryCalibrationRaw.toInt()} • Wet ADC: ${device.wetCalibrationRaw.toInt()}",
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            FilledTonalButton(
                                onClick = onOpenDevices,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("calibration_open_esp32_button")
                            ) {
                                Icon(Icons.Rounded.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.adjustAdcButton)
                            }
                        }
                    }
                }
            }
        }
    }
}
