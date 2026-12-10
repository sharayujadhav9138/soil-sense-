package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun LogReadingDialog(
    plotName: String,
    onDismiss: () -> Unit,
    onSubmit: (
        moisturePercent: Double,
        temperatureC: Double,
        ph: Double,
        nitrogenPpm: Double,
        phosphorusPpm: Double,
        potassiumPpm: Double,
        note: String?
    ) -> Unit
) {
    var humidityText by rememberSaveable { mutableStateOf("") }
    var tempText by rememberSaveable { mutableStateOf("") }
    var phText by rememberSaveable { mutableStateOf("") }
    var nText by rememberSaveable { mutableStateOf("0") }
    var pText by rememberSaveable { mutableStateOf("0") }
    var kText by rememberSaveable { mutableStateOf("0") }
    var noteText by rememberSaveable { mutableStateOf("") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Log Soil Measurement", style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = "Zone: $plotName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = humidityText,
                        onValueChange = { humidityText = it; errorText = null },
                        label = { Text("Humidity % *") },
                        placeholder = { Text("0-100") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reading_moisture_input")
                    )
                    OutlinedTextField(
                        value = tempText,
                        onValueChange = { tempText = it; errorText = null },
                        label = { Text("Soil Temp °C *") },
                        placeholder = { Text("24.0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("reading_temp_input")
                    )
                }

                OutlinedTextField(
                    value = phText,
                    onValueChange = { phText = it; errorText = null },
                    label = { Text("Soil pH (0–14) *") },
                    placeholder = { Text("6.5") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reading_ph_input")
                )

                Text(
                    text = "NPK Nutrients (mg/kg)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = nText,
                        onValueChange = { nText = it },
                        label = { Text("N") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("reading_n_input")
                    )
                    OutlinedTextField(
                        value = pText,
                        onValueChange = { pText = it },
                        label = { Text("P") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("reading_p_input")
                    )
                    OutlinedTextField(
                        value = kText,
                        onValueChange = { kText = it },
                        label = { Text("K") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("reading_k_input")
                    )
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Field Note (optional)") },
                    placeholder = { Text("After morning drip irrigation") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reading_note_input")
                )

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val h = humidityText.toDoubleOrNull()
                    val t = tempText.toDoubleOrNull()
                    val ph = phText.toDoubleOrNull()
                    val n = nText.toDoubleOrNull() ?: 0.0
                    val p = pText.toDoubleOrNull() ?: 0.0
                    val k = kText.toDoubleOrNull() ?: 0.0

                    when {
                        h == null || h !in 0.0..100.0 -> errorText = "Humidity must be between 0 and 100%."
                        t == null || t !in -40.0..85.0 -> errorText = "Soil temperature must be between -40 and 85 °C."
                        ph == null || ph !in 0.0..14.0 -> errorText = "Soil pH must be between 0 and 14."
                        else -> onSubmit(
                            h,
                            t,
                            ph,
                            n.coerceIn(0.0, 2000.0),
                            p.coerceIn(0.0, 2000.0),
                            k.coerceIn(0.0, 2000.0),
                            noteText.trim().takeIf { it.isNotEmpty() }
                        )
                    }
                },
                modifier = Modifier.testTag("reading_submit_button")
            ) {
                Text("Save Reading")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("reading_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
