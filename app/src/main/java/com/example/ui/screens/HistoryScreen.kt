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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Esp32Device
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.data.model.TempUnit
import com.example.export.SoilReportExporter
import com.example.hardware.BleHardwareState
import com.example.hardware.BleLinkStatus
import com.example.localization.LocalAppStrings
import com.example.ui.components.SoilSenseTopBar
import com.example.ui.components.SoilTrendChart
import com.example.ui.components.TrendMetric
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

private enum class HistoryRange(val label: String, val days: Long?) {
    DAYS_7("7D", 7L),
    DAYS_30("30D", 30L),
    DAYS_90("90D", 90L),
    ALL("All", null)
}

@Composable
fun HistoryScreen(
    plots: List<SoilPlot>,
    devices: List<Esp32Device>,
    readings: List<SensorReading>,
    selectedPlotId: String?,
    bleState: BleHardwareState,
    tempUnit: TempUnit,
    farmName: String = "",
    onSelectPlot: (String?) -> Unit,
    onOpenPlots: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenLogReading: () -> Unit,
    onDeleteReading: (String) -> Unit,
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedRange by rememberSaveable { mutableStateOf(HistoryRange.ALL) }
    val activePlot = plots.firstOrNull { it.id == selectedPlotId } ?: plots.firstOrNull()
    val filteredReadings = remember(readings, activePlot, selectedRange) {
        val byPlot = if (activePlot == null) readings else readings.filter { it.plotId == activePlot.id }
        val days = selectedRange.days ?: return@remember byPlot
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(days)
        byPlot.filter { (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoff }
    }
    var selectedMetric by rememberSaveable { mutableStateOf(TrendMetric.MOISTURE) }

    val esp32Connected = bleState.status == BleLinkStatus.CONNECTED
    val strings = LocalAppStrings.current

    Column(modifier = Modifier.fillMaxSize()) {
        SoilSenseTopBar(
            title = strings.soilHistoryTitle,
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
                // Plot selector & quick actions
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (plots.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(plots, key = { it.id }) { plot ->
                                    FilterChip(
                                        selected = activePlot?.id == plot.id,
                                        onClick = { onSelectPlot(plot.id) },
                                        label = { Text(plot.name) },
                                        modifier = Modifier.testTag("history_plot_chip_${plot.id}")
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (activePlot != null) {
                                Button(
                                    onClick = onOpenLogReading,
                                    shape = MaterialTheme.shapes.medium,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("history_log_reading_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.logReading)
                                }
                            }
                            FilledTonalButton(
                                onClick = onOpenPlots,
                                shape = MaterialTheme.shapes.medium,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("history_manage_plots_button")
                            ) {
                                Icon(Icons.Rounded.Eco, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.managePlots(plots.size))
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(HistoryRange.entries) { range ->
                                FilterChip(
                                    selected = selectedRange == range,
                                    onClick = { selectedRange = range },
                                    label = { Text(range.label) }
                                )
                            }
                        }
                    }
                }

                if (filteredReadings.isEmpty()) {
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
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text(
                                    text = if (activePlot == null) strings.emptyPlotsTitle else strings.noHistoryTitle,
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = if (activePlot == null) strings.emptyPlotsBody else strings.noHistoryBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    // Trend Chart Card (Humidity / Temp / pH / NPK)
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("history_trend_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = strings.sensorTrends,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(TrendMetric.entries) { metric ->
                                        val metricLabel = when (metric) {
                                            TrendMetric.MOISTURE -> strings.metricHumidity
                                            TrendMetric.TEMP -> strings.metricTemp
                                            TrendMetric.PH -> strings.metricPh
                                            TrendMetric.NPK -> strings.metricNpk
                                        }
                                        FilterChip(
                                            selected = selectedMetric == metric,
                                            onClick = { selectedMetric = metric },
                                            label = { Text(metricLabel) },
                                            modifier = Modifier.testTag("history_metric_${metric.name.lowercase()}")
                                        )
                                    }
                                }
                                SoilTrendChart(
                                    readings = filteredReadings,
                                    metric = selectedMetric
                                )
                            }
                        }
                    }

                    // Weekly Summary Card matching prototype
                    item {
                        val avgPh = filteredReadings.map { it.ph }.average()
                        val avgHumidity = filteredReadings.map { it.moisturePercent }.average()
                        val avgTemp = filteredReadings.map { it.temperatureC }.average()

                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("history_summary_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = strings.summaryTitle(filteredReadings.size),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SummaryMetricTile(
                                        label = strings.averagePh,
                                        value = String.format(Locale.US, "%.1f", avgPh),
                                        modifier = Modifier.weight(1f)
                                    )
                                    SummaryMetricTile(
                                        label = strings.avgHumidity,
                                        value = "${avgHumidity.toInt()}%",
                                        modifier = Modifier.weight(1f)
                                    )
                                    SummaryMetricTile(
                                        label = strings.avgTemp,
                                        value = tempUnit.format(avgTemp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    // Export CSV & Share PDF Soil Health Card
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    SoilReportExporter.exportCsv(context, activePlot, filteredReadings)
                                        .onSuccess { uri ->
                                            SoilReportExporter.shareFile(context, uri, "text/csv", strings.exportCsvLabel)
                                        }
                                        .onFailure { onShowMessage(it.localizedMessage ?: "CSV export failed.") }
                                },
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Icon(Icons.Rounded.TableView, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.exportCsvLabel)
                            }
                            if (activePlot != null) {
                                OutlinedButton(
                                    onClick = {
                                        SoilReportExporter.exportSoilHealthPdf(
                                            context = context,
                                            farmName = farmName,
                                            plot = activePlot,
                                            readings = filteredReadings,
                                            tempUnit = tempUnit,
                                            strings = strings
                                        ).onSuccess { uri ->
                                            SoilReportExporter.shareFile(context, uri, "application/pdf", strings.exportPdfLabel)
                                        }.onFailure {
                                            onShowMessage(it.localizedMessage ?: "PDF export failed.")
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(46.dp)
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.exportPdfLabel)
                                }
                            }
                        }
                    }

                    // Individual Readings List
                    item {
                        Text(
                            text = strings.recentReadings,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    items(filteredReadings, key = { it.id }) { reading ->
                        HistoryReadingRow(
                            reading = reading,
                            tempUnit = tempUnit,
                            onDelete = { onDeleteReading(reading.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryMetricTile(
    label: String,
    value: String,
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
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun HistoryReadingRow(
    reading: SensorReading,
    tempUnit: TempUnit,
    onDelete: () -> Unit
) {
    val dateLabel = reading.createdAt?.toDate()?.let {
        SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(it)
    } ?: "Syncing..."

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(dateLabel, style = MaterialTheme.typography.labelMedium)
                    Text(
                        text = reading.resolvedSource().label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("history_delete_reading_${reading.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete reading",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "pH ${String.format(Locale.US, "%.1f", reading.ph)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Text(
                    text = "Humidity ${String.format(Locale.US, "%.1f", reading.moisturePercent)}%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Text(
                    text = tempUnit.format(reading.temperatureC),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }

            if (reading.nitrogenPpm > 0 || reading.phosphorusPpm > 0 || reading.potassiumPpm > 0) {
                Text(
                    text = "NPK: N ${reading.nitrogenPpm.toInt()} • P ${reading.phosphorusPpm.toInt()} • K ${reading.potassiumPpm.toInt()} mg/kg",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!reading.note.isNullOrBlank()) {
                Text(
                    text = reading.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
