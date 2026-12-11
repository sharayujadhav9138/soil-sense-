package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CropPresets
import com.example.data.model.Esp32Device
import com.example.data.model.FarmActivityLog
import com.example.data.model.FarmActivityType
import com.example.data.model.SensorReading
import com.example.data.model.SoilPlot
import com.example.data.model.SoilType
import com.example.data.model.TempUnit
import com.example.hardware.BleHardwareState
import com.example.hardware.BleLinkStatus
import com.example.localization.LocalAppLanguage
import com.example.localization.LocalAppStrings
import com.example.ui.components.SoilSenseTopBar
import com.example.ui.components.SoilTrendChart
import com.example.ui.components.TrendMetric
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSoilTelemetryColors
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun PlotsScreen(
    plots: List<SoilPlot>,
    devices: List<Esp32Device>,
    readings: List<SensorReading>,
    tempUnit: TempUnit,
    onCreatePlot: (
        name: String,
        cropType: String,
        soilType: SoilType,
        areaSqm: Double,
        moistureMin: Double,
        moistureMax: Double,
        phMin: Double,
        phMax: Double,
        notes: String?
    ) -> Unit,
    onUpdatePlot: (
        plotId: String,
        name: String,
        cropType: String,
        soilType: SoilType,
        areaSqm: Double,
        moistureMin: Double,
        moistureMax: Double,
        phMin: Double,
        phMax: Double,
        linkedDeviceId: String?,
        notes: String?
    ) -> Unit,
    onDeletePlot: (String) -> Unit,
    onLogManualReading: (
        plotId: String,
        moisture: Double,
        tempC: Double,
        ph: Double,
        n: Double,
        p: Double,
        k: Double,
        note: String?
    ) -> Unit,
    onDeleteReading: (String) -> Unit,
    bleState: BleHardwareState = BleHardwareState(),
    activities: List<FarmActivityLog> = emptyList(),
    onAddActivity: (plotId: String, type: FarmActivityType, title: String, qty: String, durationMin: Int, costInr: Double, notes: String?) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteActivity: (String) -> Unit = {},
    onOpenDevices: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    var detailPlotId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingPlot by remember { mutableStateOf<SoilPlot?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val detailPlot = plots.firstOrNull { it.id == detailPlotId }
    if (detailPlot != null) {
        PlotDetailScreen(
            plot = detailPlot,
            readings = readings.filter { it.plotId == detailPlot.id },
            activities = activities.filter { it.plotId == detailPlot.id },
            assignedDevice = devices.firstOrNull { it.assignedPlotId == detailPlot.id || it.id == detailPlot.linkedDeviceId },
            tempUnit = tempUnit,
            onBack = { detailPlotId = null },
            onEdit = { editingPlot = detailPlot },
            onDelete = {
                detailPlotId = null
                onDeletePlot(detailPlot.id)
            },
            onLogManualReading = { m, t, ph, n, p, k, note ->
                onLogManualReading(detailPlot.id, m, t, ph, n, p, k, note)
            },
            onDeleteReading = onDeleteReading,
            onAddActivity = { type, title, qty, durationMin, costInr, notes ->
                onAddActivity(detailPlot.id, type, title, qty, durationMin, costInr, notes)
            },
            onDeleteActivity = onDeleteActivity
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            SoilSenseTopBar(
                title = strings.fieldPlots,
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
                        .widthIn(max = 760.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Field Plots & Zones",
                            style = MaterialTheme.typography.headlineMedium
                        )
                        Text(
                            text = "Configure moisture and pH bands for every bed, greenhouse, or field section.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (plots.isEmpty()) {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Eco,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(42.dp)
                                )
                                Text("No field plots yet", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = "Tap the + button to register your first plot and start recording ESP32 or manual telemetry.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(plots, key = { it.id }) { plot ->
                        val latest = readings.firstOrNull { it.plotId == plot.id }
                        val linkedDevice = devices.firstOrNull {
                            it.assignedPlotId == plot.id || it.id == plot.linkedDeviceId
                        }
                        PlotListCard(
                            plot = plot,
                            latestReading = latest,
                            linkedDeviceName = linkedDevice?.name,
                            tempUnit = tempUnit,
                            onClick = { detailPlotId = plot.id }
                        )
                    }
                }
            }

            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("plots_create_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add soil plot")
            }
            }
        }
    }

    if (showCreateDialog) {
        PlotEditorDialog(
            existing = null,
            onDismiss = { showCreateDialog = false },
            onSave = { name, crop, soil, area, mMin, mMax, phMin, phMax, notes ->
                showCreateDialog = false
                onCreatePlot(name, crop, soil, area, mMin, mMax, phMin, phMax, notes)
            }
        )
    }

    editingPlot?.let { target ->
        PlotEditorDialog(
            existing = target,
            onDismiss = { editingPlot = null },
            onSave = { name, crop, soil, area, mMin, mMax, phMin, phMax, notes ->
                editingPlot = null
                onUpdatePlot(
                    target.id, name, crop, soil, area, mMin, mMax, phMin, phMax,
                    target.linkedDeviceId, notes
                )
            }
        )
    }
}

@Composable
private fun PlotListCard(
    plot: SoilPlot,
    latestReading: SensorReading?,
    linkedDeviceName: String?,
    tempUnit: TempUnit,
    onClick: () -> Unit
) {
    val telemetry = LocalSoilTelemetryColors.current
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("plot_card_${plot.id}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plot.name,
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${plot.cropType} • ${plot.resolvedSoilType().label} • ${plot.areaSqm.toInt()} m²",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (linkedDeviceName != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = linkedDeviceName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            if (latestReading != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PlotMetricPill(
                        label = "Humidity",
                        value = "${String.format(Locale.US, "%.1f", latestReading.moisturePercent)}%",
                        accent = telemetry.moisture,
                        modifier = Modifier.weight(1f)
                    )
                    PlotMetricPill(
                        label = "Soil pH",
                        value = String.format(Locale.US, "%.1f", latestReading.ph),
                        accent = telemetry.optimal,
                        modifier = Modifier.weight(1f)
                    )
                    PlotMetricPill(
                        label = "Temp",
                        value = tempUnit.format(latestReading.temperatureC),
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Text(
                    text = "Target: ${plot.moistureMin.toInt()}–${plot.moistureMax.toInt()}% moisture • pH ${String.format(Locale.US, "%.1f", plot.phMin)}–${String.format(Locale.US, "%.1f", plot.phMax)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlotMetricPill(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = accent
            )
        }
    }
}

@Composable
private fun PlotDetailScreen(
    plot: SoilPlot,
    readings: List<SensorReading>,
    activities: List<FarmActivityLog>,
    assignedDevice: Esp32Device?,
    tempUnit: TempUnit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onLogManualReading: (Double, Double, Double, Double, Double, Double, String?) -> Unit,
    onDeleteReading: (String) -> Unit,
    onAddActivity: (FarmActivityType, String, String, Int, Double, String?) -> Unit,
    onDeleteActivity: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val strings = LocalAppStrings.current
    var selectedMetric by rememberSaveable { mutableStateOf(TrendMetric.MOISTURE) }
    var showLogDialog by remember { mutableStateOf(false) }
    var showActivityDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("plot_detail_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to plots")
                        }
                        Column {
                            Text(plot.name, style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "${plot.cropType} • ${plot.resolvedSoilType().label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.testTag("plot_detail_edit_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit plot")
                        }
                        IconButton(
                            onClick = { confirmDelete = true },
                            modifier = Modifier.testTag("plot_detail_delete_button")
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete plot",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Thresholds & Hardware",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Moisture target: ${plot.moistureMin.toInt()}–${plot.moistureMax.toInt()}%  |  pH target: ${String.format(Locale.US, "%.1f", plot.phMin)}–${String.format(Locale.US, "%.1f", plot.phMax)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Assigned ESP32: ${assignedDevice?.name ?: "None assigned yet"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (!plot.notes.isNullOrBlank()) {
                            Text(
                                text = plot.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (readings.isNotEmpty()) {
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
                            Text("Historical Telemetry", style = MaterialTheme.typography.titleMedium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(TrendMetric.entries) { metric ->
                                    FilterChip(
                                        selected = selectedMetric == metric,
                                        onClick = { selectedMetric = metric },
                                        label = { Text(metric.label) },
                                        modifier = Modifier.testTag("trend_metric_${metric.name.lowercase()}")
                                    )
                                }
                            }
                            SoilTrendChart(readings = readings, metric = selectedMetric)
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Reading History (${readings.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Button(
                        onClick = { showLogDialog = true },
                        modifier = Modifier.testTag("plot_detail_log_reading_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Log Reading")
                    }
                }
            }

            if (readings.isEmpty()) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.WaterDrop,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("No readings recorded for this zone", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Pair an ESP32 node or tap Log Reading to save your first measurement.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(readings, key = { it.id }) { reading ->
                    ReadingHistoryCard(
                        reading = reading,
                        tempUnit = tempUnit,
                        onDelete = { onDeleteReading(reading.id) }
                    )
                }
            }

            // Irrigation & Fertilizer Logbook + Cost Tracker
            item {
                val totalSpend = activities.sumOf { it.costInr }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(strings.farmLogbookTitle, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Cycle Spend: ₹${String.format(Locale.US, "%.0f", totalSpend)} • ${activities.size} entries",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(onClick = { showActivityDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.addActivityButton)
                    }
                }
            }

            if (activities.isNotEmpty()) {
                items(activities, key = { it.id }) { log ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${log.resolvedType().label}: ${log.title}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = buildString {
                                        if (log.quantityLabel.isNotBlank()) append("${log.quantityLabel} • ")
                                        if (log.durationMinutes > 0) append("${log.durationMinutes} min • ")
                                        append("₹${String.format(Locale.US, "%.0f", log.costInr)}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                log.notes?.let {
                                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = { onDeleteActivity(log.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete activity")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showActivityDialog) {
        LogActivityDialog(
            onDismiss = { showActivityDialog = false },
            onSubmit = { type, title, qty, dur, cost, notes ->
                showActivityDialog = false
                onAddActivity(type, title, qty, dur, cost, notes)
            }
        )
    }

    if (showLogDialog) {
        LogReadingDialog(
            plotName = plot.name,
            onDismiss = { showLogDialog = false },
            onSubmit = { m, t, ph, n, p, k, note ->
                showLogDialog = false
                onLogManualReading(m, t, ph, n, p, k, note)
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete \"${plot.name}\"?") },
            text = { Text("This removes the plot configuration from your cloud account.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("plot_confirm_delete_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ReadingHistoryCard(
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
                    modifier = Modifier.testTag("reading_delete_${reading.id}")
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
                    text = "Hum ${String.format(Locale.US, "%.1f", reading.moisturePercent)}%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "pH ${String.format(Locale.US, "%.1f", reading.ph)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = tempUnit.format(reading.temperatureC),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (reading.nitrogenPpm > 0 || reading.phosphorusPpm > 0 || reading.potassiumPpm > 0) {
                Text(
                    text = "N ${reading.nitrogenPpm.toInt()} • P ${reading.phosphorusPpm.toInt()} • K ${reading.potassiumPpm.toInt()} mg/kg",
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlotEditorDialog(
    existing: SoilPlot?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        cropType: String,
        soilType: SoilType,
        areaSqm: Double,
        moistureMin: Double,
        moistureMax: Double,
        phMin: Double,
        phMax: Double,
        notes: String?
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var cropType by rememberSaveable { mutableStateOf(existing?.cropType ?: "") }
    var soilType by rememberSaveable { mutableStateOf(existing?.resolvedSoilType() ?: SoilType.LOAM) }
    var areaText by rememberSaveable { mutableStateOf((existing?.areaSqm ?: 25.0).toInt().toString()) }
    var moistureMinText by rememberSaveable { mutableStateOf((existing?.moistureMin ?: 35.0).toInt().toString()) }
    var moistureMaxText by rememberSaveable { mutableStateOf((existing?.moistureMax ?: 65.0).toInt().toString()) }
    var phMinText by rememberSaveable { mutableStateOf(String.format(Locale.US, "%.1f", existing?.phMin ?: 6.0)) }
    var phMaxText by rememberSaveable { mutableStateOf(String.format(Locale.US, "%.1f", existing?.phMax ?: 7.2)) }
    var notes by rememberSaveable { mutableStateOf(existing?.notes ?: "") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Soil Plot" else "Edit Soil Plot") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("Plot / Zone Name *") },
                    placeholder = { Text("e.g., Greenhouse Bed 2") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("plot_name_input")
                )
                OutlinedTextField(
                    value = cropType,
                    onValueChange = { cropType = it; errorText = null },
                    label = { Text("Crop / Plant *") },
                    placeholder = { Text("e.g., Strawberries") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("plot_crop_input")
                )
                Text(strings.cropPresetLabel, style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CropPresets.all, key = { it.id }) { preset ->
                        val label = preset.displayName(language)
                        FilterChip(
                            selected = cropType.equals(label, ignoreCase = true) ||
                                cropType.equals(preset.englishName, ignoreCase = true),
                            onClick = {
                                cropType = label
                                soilType = preset.recommendedSoil
                                moistureMinText = preset.moistureMin.toInt().toString()
                                moistureMaxText = preset.moistureMax.toInt().toString()
                                phMinText = String.format(Locale.US, "%.1f", preset.phMin)
                                phMaxText = String.format(Locale.US, "%.1f", preset.phMax)
                            },
                            label = { Text(label) }
                        )
                    }
                }
                Text("Soil Classification", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SoilType.entries.forEach { soil ->
                        FilterChip(
                            selected = soilType == soil,
                            onClick = { soilType = soil },
                            label = { Text(soil.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = areaText,
                    onValueChange = { areaText = it },
                    label = { Text("Area (m²)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = moistureMinText,
                        onValueChange = { moistureMinText = it },
                        label = { Text("Min Moist %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = moistureMaxText,
                        onValueChange = { moistureMaxText = it },
                        label = { Text("Max Moist %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = phMinText,
                        onValueChange = { phMinText = it },
                        label = { Text("Min pH") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = phMaxText,
                        onValueChange = { phMaxText = it },
                        label = { Text("Max pH") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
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
                    val cleanName = name.trim()
                    val cleanCrop = cropType.trim()
                    val area = areaText.toDoubleOrNull() ?: 25.0
                    val mMin = moistureMinText.toDoubleOrNull() ?: 35.0
                    val mMax = moistureMaxText.toDoubleOrNull() ?: 65.0
                    val pMin = phMinText.toDoubleOrNull() ?: 6.0
                    val pMax = phMaxText.toDoubleOrNull() ?: 7.2
                    when {
                        cleanName.isEmpty() -> errorText = "Enter a plot name."
                        cleanCrop.isEmpty() -> errorText = "Enter a crop or plant type."
                        mMin > mMax -> errorText = "Min moisture cannot exceed max moisture."
                        pMin > pMax -> errorText = "Min pH cannot exceed max pH."
                        else -> onSave(
                            cleanName,
                            cleanCrop,
                            soilType,
                            area.coerceIn(0.0, 10_000_000.0),
                            mMin.coerceIn(0.0, 100.0),
                            mMax.coerceIn(0.0, 100.0),
                            pMin.coerceIn(0.0, 14.0),
                            pMax.coerceIn(0.0, 14.0),
                            notes.trim().takeIf { it.isNotEmpty() }
                        )
                    }
                },
                modifier = Modifier.testTag("plot_save_button")
            ) {
                Text(if (existing == null) "Create Plot" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogActivityDialog(
    onDismiss: () -> Unit,
    onSubmit: (FarmActivityType, String, String, Int, Double, String?) -> Unit
) {
    var type by rememberSaveable { mutableStateOf(FarmActivityType.FERTILIZER) }
    var title by rememberSaveable { mutableStateOf("") }
    var quantity by rememberSaveable { mutableStateOf("") }
    var durationText by rememberSaveable { mutableStateOf("0") }
    var costText by rememberSaveable { mutableStateOf("0") }
    var notes by rememberSaveable { mutableStateOf("") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Farm Activity") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FarmActivityType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorText = null },
                    label = { Text("Activity / Input Name *") },
                    placeholder = { Text("e.g., Drip Irrigation or DAP 18-46-0") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = quantity,
                    onValueChange = { quantity = it },
                    label = { Text("Quantity (optional)") },
                    placeholder = { Text("e.g., 5 kg or 200 L") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { durationText = it },
                        label = { Text("Duration (min)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = costText,
                        onValueChange = { costText = it },
                        label = { Text("Cost (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(errorText!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isBlank()) {
                        errorText = "Enter an activity or input name."
                    } else {
                        onSubmit(
                            type,
                            title.trim(),
                            quantity.trim(),
                            durationText.toIntOrNull() ?: 0,
                            costText.toDoubleOrNull() ?: 0.0,
                            notes.trim().takeIf { it.isNotEmpty() }
                        )
                    }
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
