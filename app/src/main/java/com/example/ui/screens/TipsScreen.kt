package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiAgronomyResponse
import com.example.data.model.AgronomyAdvisor
import com.example.data.model.AgronomyInsight
import com.example.data.model.Esp32Device
import com.example.data.model.InsightSeverity
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.hardware.BleHardwareState
import com.example.hardware.BleLinkStatus
import com.example.localization.AppLanguage
import com.example.localization.LocalAppLanguage
import com.example.localization.LocalAppStrings
import com.example.ui.components.SoilSenseTopBar
import com.example.ui.theme.LocalSoilTelemetryColors

@Composable
fun TipsScreen(
    plots: List<SoilPlot>,
    devices: List<Esp32Device>,
    readings: List<SensorReading>,
    selectedPlotId: String?,
    bleState: BleHardwareState,
    aiDosage: AiAgronomyResponse? = null,
    isAiBusy: Boolean = false,
    onSelectPlot: (String?) -> Unit,
    onOpenDevices: () -> Unit,
    onOpenLogReading: () -> Unit,
    onOpenCropScan: () -> Unit = {},
    onGenerateAiDosage: (SoilPlot, SensorReading, List<SensorReading>, AppLanguage) -> Unit = { _, _, _, _ -> }
) {
    val telemetry = LocalSoilTelemetryColors.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val activePlot = plots.firstOrNull { it.id == selectedPlotId } ?: plots.firstOrNull()
    val latestReading = remember(readings, activePlot) {
        if (activePlot == null) null else readings.firstOrNull { it.plotId == activePlot.id }
    }

    val esp32Connected = bleState.status == BleLinkStatus.CONNECTED

    Column(modifier = Modifier.fillMaxSize()) {
        SoilSenseTopBar(
            title = strings.smartRecommendationsTitle,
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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (plots.size > 1) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(plots, key = { it.id }) { plot ->
                                FilterChip(
                                    selected = activePlot?.id == plot.id,
                                    onClick = { onSelectPlot(plot.id) },
                                    label = { Text(plot.name) },
                                    modifier = Modifier.testTag("tips_plot_chip_${plot.id}")
                                )
                            }
                        }
                    }
                }

                if (activePlot == null || latestReading == null) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lightbulb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = strings.tipsEmptyTitle,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = strings.tipsEmptyBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (activePlot != null) {
                                        Button(
                                            onClick = onOpenLogReading,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("tips_log_reading_button")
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
                                            .testTag("tips_connect_esp32_button")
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
                    val health = AgronomyAdvisor.overallHealth(activePlot, latestReading, strings)
                    val insights = AgronomyAdvisor.evaluate(activePlot, latestReading, strings)
                    val accentColor = when (health.severity) {
                        InsightSeverity.OPTIMAL -> telemetry.optimal
                        InsightSeverity.WARNING -> telemetry.warning
                        InsightSeverity.CRITICAL -> telemetry.critical
                    }

                    // Prototype bordered overall condition card
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(2.dp, accentColor),
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tips_overall_condition_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${strings.soilConditionPrefix}: ${health.grade}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor
                                )
                                Text(
                                    text = "${activePlot.name} (${activePlot.cropType}) — ${health.summary}.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    items(insights) { insight ->
                        TipInsightCard(insight = insight)
                    }

                    // AI Soil Doctor & Leaf Photo Diagnosis Card
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = strings.aiSoilDoctorTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            val plotReadings = readings.filter { it.plotId == activePlot.id }
                                            onGenerateAiDosage(activePlot, latestReading, plotReadings, language)
                                        },
                                        enabled = !isAiBusy,
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        if (isAiBusy) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.askAiButton)
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = onOpenCropScan,
                                        modifier = Modifier.weight(1f).height(48.dp)
                                    ) {
                                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.scanLeafButton)
                                    }
                                }

                                aiDosage?.let { ai ->
                                    Text(
                                        text = "${ai.sourceLabel}: ${ai.summary}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (ai.dosagePlan.isNotBlank()) {
                                        Text(
                                            text = ai.dosagePlan,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    if (ai.irrigationAdvice.isNotBlank()) {
                                        Text(
                                            text = ai.irrigationAdvice,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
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
private fun TipInsightCard(insight: AgronomyInsight) {
    val telemetry = LocalSoilTelemetryColors.current
    val (accent, icon) = when (insight.severity) {
        InsightSeverity.OPTIMAL -> telemetry.optimal to Icons.Rounded.CheckCircle
        InsightSeverity.WARNING -> telemetry.warning to Icons.Rounded.WarningAmber
        InsightSeverity.CRITICAL -> telemetry.critical to Icons.Rounded.ErrorOutline
    }
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = insight.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = insight.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
