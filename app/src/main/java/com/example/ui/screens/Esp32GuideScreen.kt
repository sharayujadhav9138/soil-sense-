package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Esp32Device
import com.example.hardware.BleHardwareState
import com.example.hardware.BleLinkStatus
import com.example.hardware.Esp32BleManager
import com.example.localization.LocalAppStrings
import com.example.ui.components.SoilSenseTopBar
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun Esp32GuideScreen(
    devices: List<Esp32Device>,
    bleState: BleHardwareState,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val sampleJson = """{"humidity":48.5,"temp":24.2,"ph":6.6,"n":45,"p":22,"k":38,"battery":94,"fw":"1.0"}"""
    val arduinoSnippet = """
// SoilSense ESP32 Telemetry Contract (BLE + Wi-Fi HTTP)
// BLE Service UUID:  ${Esp32BleManager.SOILSENSE_SERVICE_UUID}
// Telemetry Char:    ${Esp32BleManager.SOILSENSE_TELEMETRY_CHAR_UUID}
// Also supports Nordic UART Service (6e400001-...)
//
// Recommended ESP32 Pinout (4 Sensors):
// - Soil Humidity Sensor -> GPIO 34 (ADC1_CH6)
// - Soil Temp (DS18B20 1-Wire) -> GPIO 4 (4.7k pull-up)
// - Soil pH Probe Module -> GPIO 35 (ADC1_CH7)
// - NPK RS485 Sensor -> UART2 RX=GPIO16, TX=GPIO17
//
// JSON Response (GET /api/sensors or BLE Notify):
// $sampleJson
""".trimIndent()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
    ) {
        SoilSenseTopBar(
            title = strings.esp32GuideTitle,
            esp32Connected = bleState.status == BleLinkStatus.CONNECTED,
            pairedDevicesCount = devices.size,
            onBack = onBack
        )

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "4-Sensor ESP32 Pinout",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Connect your Soil Humidity, Soil Temperature, Soil pH, and NPK sensors to the ESP32 as shown below:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "• Soil Humidity Sensor: GPIO 34 (ADC1_CH6)\n• Soil Temperature (DS18B20): GPIO 4 (4.7k pull-up)\n• Soil pH Probe Module: GPIO 35 (ADC1_CH7)\n• NPK RS485 Sensor: GPIO 16 (RX) / GPIO 17 (TX)",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Bluetooth LE GATT UUIDs",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Service UUID:\n${Esp32BleManager.SOILSENSE_SERVICE_UUID}\n\nTelemetry Characteristic (Read / Notify):\n${Esp32BleManager.SOILSENSE_TELEMETRY_CHAR_UUID}\n\nFallback: Nordic UART Service (6e400001-...)",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "JSON / Wi-Fi HTTP Contract",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Return this JSON from GET /api/sensors over local Wi-Fi or send it via BLE Notify:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = sampleJson,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("ESP32 SoilSense Spec", arduinoSnippet))
                            onShowMessage("ESP32 wiring & firmware spec copied to clipboard.")
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("esp32_guide_copy_button")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.copyFirmwareSpec)
                    }
                }
            }
        }
    }
}
