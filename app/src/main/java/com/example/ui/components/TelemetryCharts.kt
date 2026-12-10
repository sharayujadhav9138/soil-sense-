package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SensorReading
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalSoilTelemetryColors
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun MoistureRadialGauge(
    moisturePercent: Double,
    minTarget: Double,
    maxTarget: Double,
    modifier: Modifier = Modifier
) {
    val telemetry = LocalSoilTelemetryColors.current
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val clamped = moisturePercent.coerceIn(0.0, 100.0).toFloat()
    val animatedPercent by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "moisture_gauge"
    )

    val statusColor = when {
        moisturePercent < minTarget - 10.0 -> telemetry.critical
        moisturePercent < minTarget || moisturePercent > maxTarget -> telemetry.warning
        else -> telemetry.optimal
    }
    val statusLabel = when {
        moisturePercent < minTarget - 10.0 -> "Dry — Irrigate"
        moisturePercent < minTarget -> "Low Moisture"
        moisturePercent > maxTarget -> "Saturated"
        else -> "Optimal Band"
    }

    Box(
        modifier = modifier.size(164.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 14.dp.toPx()
            val inset = strokePx / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            val startAngle = 140f
            val totalSweep = 260f

            // Background arc
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Optimal target range overlay (subtle)
            val targetStart = startAngle + (minTarget.toFloat().coerceIn(0f, 100f) / 100f) * totalSweep
            val targetSweep = ((maxTarget - minTarget).toFloat().coerceIn(0f, 100f) / 100f) * totalSweep
            drawArc(
                color = telemetry.optimal.copy(alpha = 0.24f),
                startAngle = targetStart,
                sweepAngle = targetSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx + 4.dp.toPx(), cap = StrokeCap.Butt)
            )

            // Active reading sweep
            val activeSweep = (animatedPercent / 100f) * totalSweep
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(telemetry.moisture, statusColor, statusColor)
                ),
                startAngle = startAngle,
                sweepAngle = activeSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = String.format(Locale.US, "%.1f%%", moisturePercent),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "HUMIDITY",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                color = statusColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
fun PhSpectrumBar(
    phValue: Double,
    minTarget: Double,
    maxTarget: Double,
    modifier: Modifier = Modifier
) {
    val telemetry = LocalSoilTelemetryColors.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val inkColor = MaterialTheme.colorScheme.onSurface
    val normalizedPh = (phValue.coerceIn(0.0, 14.0) / 14.0).toFloat()
    val targetStartFrac = (minTarget.coerceIn(0.0, 14.0) / 14.0).toFloat()
    val targetEndFrac = (maxTarget.coerceIn(0.0, 14.0) / 14.0).toFloat()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Soil pH",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = String.format(Locale.US, "%.2f pH", phValue),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
        ) {
            val barHeight = 10.dp.toPx()
            val barTop = (size.height - barHeight) / 2f
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        telemetry.phAcidic,
                        telemetry.warning,
                        telemetry.phNeutral,
                        telemetry.moisture,
                        telemetry.phAlkaline
                    )
                ),
                topLeft = Offset(0f, barTop),
                size = Size(size.width, barHeight),
                cornerRadius = CornerRadius(barHeight / 2f, barHeight / 2f)
            )

            // Optimal bracket lines
            val startX = targetStartFrac * size.width
            val endX = targetEndFrac * size.width
            drawRoundRect(
                color = surfaceColor.copy(alpha = 0.7f),
                topLeft = Offset(startX, barTop - 3.dp.toPx()),
                size = Size((endX - startX).coerceAtLeast(4f), barHeight + 6.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Current pH marker
            val markerX = (normalizedPh * size.width).coerceIn(8.dp.toPx(), size.width - 8.dp.toPx())
            drawCircle(
                color = surfaceColor,
                radius = 9.dp.toPx(),
                center = Offset(markerX, size.height / 2f)
            )
            drawCircle(
                color = inkColor,
                radius = 5.5.dp.toPx(),
                center = Offset(markerX, size.height / 2f)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("0 Acidic", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "Target ${String.format(Locale.US, "%.1f", minTarget)}–${String.format(Locale.US, "%.1f", maxTarget)}",
                style = MaterialTheme.typography.labelSmall,
                color = telemetry.optimal
            )
            Text("14 Alkaline", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun NpkBarGroup(
    nitrogenPpm: Double,
    phosphorusPpm: Double,
    potassiumPpm: Double,
    modifier: Modifier = Modifier
) {
    val telemetry = LocalSoilTelemetryColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        NutrientBarRow("Nitrogen (N)", nitrogenPpm, 200.0, telemetry.nitrogen)
        NutrientBarRow("Phosphorus (P)", phosphorusPpm, 150.0, telemetry.phosphorus)
        NutrientBarRow("Potassium (K)", potassiumPpm, 300.0, telemetry.potassium)
    }
}

@Composable
private fun NutrientBarRow(
    label: String,
    valuePpm: Double,
    referenceMax: Double,
    barColor: Color
) {
    val progress = (valuePpm / referenceMax).toFloat().coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${valuePpm.toInt()} mg/kg",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceAtLeast(if (valuePpm > 0) 0.04f else 0f))
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor)
            )
        }
    }
}

enum class TrendMetric(val label: String, val unit: String) {
    MOISTURE("Humidity", "%"),
    TEMP("Temp", "°C"),
    PH("pH", "pH"),
    NPK("NPK", "mg/kg")
}

@Composable
fun SoilTrendChart(
    readings: List<SensorReading>,
    metric: TrendMetric,
    modifier: Modifier = Modifier
) {
    val telemetry = LocalSoilTelemetryColors.current
    val lineColor = when (metric) {
        TrendMetric.MOISTURE -> telemetry.moisture
        TrendMetric.TEMP -> MaterialTheme.colorScheme.secondary
        TrendMetric.PH -> telemetry.optimal
        TrendMetric.NPK -> telemetry.nitrogen
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val dotFill = MaterialTheme.colorScheme.surface

    val chronological = readings.take(20).reversed()
    if (chronological.isEmpty()) return

    val values = chronological.map { r ->
        when (metric) {
            TrendMetric.MOISTURE -> r.moisturePercent
            TrendMetric.TEMP -> r.temperatureC
            TrendMetric.PH -> r.ph
            TrendMetric.NPK -> r.nitrogenPpm + r.phosphorusPpm + r.potassiumPpm
        }
    }
    val minVal = (values.minOrNull() ?: 0.0)
    val maxVal = (values.maxOrNull() ?: 100.0)
    val span = (maxVal - minVal).takeIf { it > 0.01 } ?: 10.0
    val padMin = (minVal - span * 0.15).coerceAtLeast(if (metric == TrendMetric.TEMP) -40.0 else 0.0)
    val padMax = maxVal + span * 0.15
    val totalSpan = (padMax - padMin).coerceAtLeast(1.0)

    val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
    val firstDate = chronological.firstOrNull()?.createdAt?.toDate()?.let { fmt.format(it) } ?: "Start"
    val lastDate = chronological.lastOrNull()?.createdAt?.toDate()?.let { fmt.format(it) } ?: "Latest"

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "High ${String.format(Locale.US, "%.1f", maxVal)} ${metric.unit}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Low ${String.format(Locale.US, "%.1f", minVal)} ${metric.unit}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            val hPad = 10.dp.toPx()
            val vPad = 12.dp.toPx()
            val usableW = (size.width - hPad * 2).coerceAtLeast(1f)
            val usableH = (size.height - vPad * 2).coerceAtLeast(1f)

            // Horizontal reference lines
            for (i in 0..3) {
                val y = vPad + (usableH * i / 3f)
                drawLine(
                    color = gridColor.copy(alpha = 0.65f),
                    start = Offset(hPad, y),
                    end = Offset(size.width - hPad, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val points = values.mapIndexed { idx, value ->
                val x = if (values.size == 1) {
                    size.width / 2f
                } else {
                    hPad + (idx.toFloat() / (values.size - 1)) * usableW
                }
                val normY = ((value - padMin) / totalSpan).toFloat().coerceIn(0f, 1f)
                val y = vPad + usableH * (1f - normY)
                Offset(x, y)
            }

            if (points.size >= 2) {
                val linePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 1 until points.size) {
                        val prev = points[i - 1]
                        val curr = points[i]
                        val midX = (prev.x + curr.x) / 2f
                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                    }
                }
                val fillPath = Path().apply {
                    addPath(linePath)
                    lineTo(points.last().x, size.height - vPad)
                    lineTo(points.first().x, size.height - vPad)
                    close()
                }
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.0f)),
                        startY = vPad,
                        endY = size.height - vPad
                    )
                )
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            points.forEach { pt ->
                drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = pt)
                drawCircle(color = dotFill, radius = 2.dp.toPx(), center = pt)
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(firstDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${values.size} reading(s)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(lastDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
