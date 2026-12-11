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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AgronomyAdvisor
import com.example.data.model.Esp32Device
import com.example.data.model.SoilPlot
import com.example.data.model.TempUnit
import com.example.hardware.BleHardwareState
import com.example.hardware.BleLinkStatus
import com.example.localization.LocalAppStrings
import com.example.ui.components.SoilSenseTopBar
import com.example.ui.components.StatusBadgePill

@Composable
fun LogReadingScreen(
    plots: List<SoilPlot>,
    initialPlotId: String?,
    devices: List<Esp32Device>,
    bleState: BleHardwareState,
    isBusy: Boolean,
    tempUnit: TempUnit = TempUnit.CELSIUS,
    onBack: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenPlots: () -> Unit,
    onSubmit: (
        plotId: String,
        moisturePercent: Double,
        temperatureC: Double,
        ph: Double,
        nitrogenPpm: Double,
        phosphorusPpm: Double,
        potassiumPpm: Double,
        note: String?
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    var selectedPlotId by rememberSaveable(initialPlotId) {
        mutableStateOf(
            plots.firstOrNull { it.id == initialPlotId }?.id ?: plots.firstOrNull()?.id
        )
    }
    val activePlot = plots.firstOrNull { it.id == selectedPlotId } ?: plots.firstOrNull()

    var humidityText by rememberSaveable { mutableStateOf("") }
    var tempText by rememberSaveable { mutableStateOf("") }
    var phText by rememberSaveable { mutableStateOf("") }
    var nText by rememberSaveable { mutableStateOf("0") }
    var pText by rememberSaveable { mutableStateOf("0") }
    var kText by rememberSaveable { mutableStateOf("0") }
    var noteText by rememberSaveable { mutableStateOf("") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    val parsedHumidity = humidityText.toDoubleOrNull()?.takeIf { it in 0.0..100.0 }
    val parsedTempC = tempText.toDoubleOrNull()?.let { tempUnit.toCelsius(it) }?.takeIf { it in -40.0..85.0 }
    val parsedPh = phText.toDoubleOrNull()?.takeIf { it in 0.0..14.0 }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
    ) {
        SoilSenseTopBar(
            title = strings.logReadingTitle,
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
                                Text(strings.emptyPlotsTitle, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = strings.emptyPlotsBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = onOpenPlots,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("log_reading_create_plot_button")
                                ) {
                                    Text(strings.fieldPlots)
                                }
                            }
                        }
                    }
                } else {
                    // Zone selector
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = strings.selectFieldPlot,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(plots, key = { it.id }) { plot ->
                                    FilterChip(
                                        selected = activePlot.id == plot.id,
                                        onClick = { selectedPlotId = plot.id },
                                        label = { Text(plot.name) },
                                        modifier = Modifier.testTag("log_plot_chip_${plot.id}")
                                    )
                                }
                            }
                        }
                    }

                    // Primary 3 physical sensors: Humidity, Temp, pH
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = strings.coreSoilSensors,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )

                                OutlinedTextField(
                                    value = humidityText,
                                    onValueChange = { humidityText = it; errorText = null },
                                    label = { Text("${strings.soilHumidity} (%) *") },
                                    placeholder = { Text("0 – 100") },
                                    leadingIcon = { Icon(Icons.Rounded.WaterDrop, contentDescription = null) },
                                    trailingIcon = {
                                        if (parsedHumidity != null) {
                                            StatusBadgePill(
                                                status = AgronomyAdvisor.humidityStatus(parsedHumidity, activePlot, strings),
                                                modifier = Modifier.padding(end = 8.dp)
                                            )
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("reading_moisture_input")
                                )

                                OutlinedTextField(
                                    value = tempText,
                                    onValueChange = { tempText = it; errorText = null },
                                    label = { Text("${strings.soilTemperature} (${tempUnit.symbol}) *") },
                                    placeholder = { Text(if (tempUnit == TempUnit.FAHRENHEIT) "e.g., 76.0" else "e.g., 24.5") },
                                    leadingIcon = { Icon(Icons.Rounded.DeviceThermostat, contentDescription = null) },
                                    trailingIcon = {
                                        if (parsedTempC != null) {
                                            StatusBadgePill(
                                                status = AgronomyAdvisor.tempStatus(parsedTempC, strings),
                                                modifier = Modifier.padding(end = 8.dp)
                                            )
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("reading_temp_input")
                                )

                                OutlinedTextField(
                                    value = phText,
                                    onValueChange = { phText = it; errorText = null },
                                    label = { Text("${strings.soilPh} (0–14) *") },
                                    placeholder = { Text("e.g., 6.5") },
                                    leadingIcon = { Icon(Icons.Rounded.Science, contentDescription = null) },
                                    trailingIcon = {
                                        if (parsedPh != null) {
                                            StatusBadgePill(
                                                status = AgronomyAdvisor.phStatus(parsedPh, activePlot, strings),
                                                modifier = Modifier.padding(end = 8.dp)
                                            )
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("reading_ph_input")
                                )
                            }
                        }
                    }

                    // NPK Nutrients card
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "${strings.nutrientsNpk} (mg/kg)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = nText,
                                        onValueChange = { nText = it },
                                        label = { Text("N") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("reading_n_input")
                                    )
                                    OutlinedTextField(
                                        value = pText,
                                        onValueChange = { pText = it },
                                        label = { Text("P") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("reading_p_input")
                                    )
                                    OutlinedTextField(
                                        value = kText,
                                        onValueChange = { kText = it },
                                        label = { Text("K") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("reading_k_input")
                                    )
                                }

                                OutlinedTextField(
                                    value = noteText,
                                    onValueChange = { noteText = it },
                                    label = { Text(strings.fieldNoteOptional) },
                                    maxLines = 3,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("reading_note_input")
                                )
                            }
                        }
                    }

                    if (errorText != null) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorText!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                val h = humidityText.toDoubleOrNull()
                                val tC = tempText.toDoubleOrNull()?.let { tempUnit.toCelsius(it) }
                                val ph = phText.toDoubleOrNull()
                                val n = nText.toDoubleOrNull() ?: 0.0
                                val p = pText.toDoubleOrNull() ?: 0.0
                                val k = kText.toDoubleOrNull() ?: 0.0

                                when {
                                    h == null || h !in 0.0..100.0 -> errorText = "Soil humidity must be between 0 and 100%."
                                    tC == null || tC !in -40.0..85.0 -> errorText = if (tempUnit == TempUnit.FAHRENHEIT) {
                                        "Soil temperature must be between -40 and 185 °F."
                                    } else {
                                        "Soil temperature must be between -40 and 85 °C."
                                    }
                                    ph == null || ph !in 0.0..14.0 -> errorText = "Soil pH must be between 0 and 14."
                                    else -> {
                                        onSubmit(
                                            activePlot.id,
                                            h,
                                            tC,
                                            ph,
                                            n.coerceIn(0.0, 2000.0),
                                            p.coerceIn(0.0, 2000.0),
                                            k.coerceIn(0.0, 2000.0),
                                            noteText.trim().takeIf { it.isNotEmpty() }
                                        )
                                        onBack()
                                    }
                                }
                            },
                            enabled = !isBusy,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("reading_submit_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.saveReadingToCloud)
                        }
                    }
                }
            }
        }
    }
}
