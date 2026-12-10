package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.InsightSeverity
import com.example.data.model.MetricStatus
import com.example.localization.LocalAppStrings
import com.example.ui.theme.LocalSoilTelemetryColors

@Composable
fun SoilSenseTopBar(
    title: String,
    esp32Connected: Boolean,
    pairedDevicesCount: Int,
    onBack: (() -> Unit)? = null,
    onEsp32PillClick: (() -> Unit)? = null
) {
    val telemetry = LocalSoilTelemetryColors.current
    val strings = LocalAppStrings.current
    Surface(
        color = telemetry.topBarContainer,
        contentColor = telemetry.onTopBar,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("top_bar_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.backLabel,
                            tint = telemetry.onTopBar
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = telemetry.onTopBar
                )
            }

            val pillLabel = when {
                esp32Connected -> strings.esp32Connected
                pairedDevicesCount > 0 -> strings.esp32Ready(pairedDevicesCount)
                else -> strings.connectEsp32
            }
            val dotColor = when {
                esp32Connected -> telemetry.connectedDot
                pairedDevicesCount > 0 -> telemetry.warning
                else -> telemetry.onTopBar.copy(alpha = 0.7f)
            }

            Surface(
                color = telemetry.onTopBar.copy(alpha = 0.2f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .then(
                        if (onEsp32PillClick != null) {
                            Modifier.clickable(onClick = onEsp32PillClick)
                        } else {
                            Modifier
                        }
                    )
                    .testTag("top_bar_esp32_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = pillLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 11.sp,
                        color = telemetry.onTopBar
                    )
                }
            }
        }
    }
}

@Composable
fun StatusBadgePill(
    status: MetricStatus,
    modifier: Modifier = Modifier
) {
    val telemetry = LocalSoilTelemetryColors.current
    val bgColor = when (status.severity) {
        InsightSeverity.OPTIMAL -> telemetry.optimal
        InsightSeverity.WARNING -> telemetry.warning
        InsightSeverity.CRITICAL -> telemetry.critical
    }
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun LinearGradientScaleBar(
    value: Double,
    min: Double,
    max: Double,
    leftLabel: String,
    rightLabel: String,
    gradientColors: List<Color>,
    modifier: Modifier = Modifier
) {
    val markerColor = MaterialTheme.colorScheme.onSurface
    val fraction = ((value - min) / (max - min).coerceAtLeast(0.01)).toFloat().coerceIn(0f, 1f)

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
        ) {
            val barH = 10.dp.toPx()
            val barY = (size.height - barH) / 2f
            drawRoundRect(
                brush = Brush.horizontalGradient(gradientColors),
                topLeft = Offset(0f, barY),
                size = Size(size.width, barH),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
            val markerW = 6.dp.toPx()
            val markerX = (fraction * (size.width - markerW)).coerceIn(0f, size.width - markerW)
            drawRoundRect(
                color = markerColor,
                topLeft = Offset(markerX, 1.dp.toPx()),
                size = Size(markerW, size.height - 2.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = leftLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = rightLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
