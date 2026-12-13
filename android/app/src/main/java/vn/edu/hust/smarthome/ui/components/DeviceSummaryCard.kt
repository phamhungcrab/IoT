package vn.edu.hust.smarthome.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.EnvironmentTelemetry
import vn.edu.hust.smarthome.domain.model.SecurityTelemetry
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceSummaryCard(
    device: SmartDevice,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val hasActiveAlarm = device.securityTelemetry?.alarmOn == true

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SpacingTokens.TouchMin),
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(
            containerColor = if (hasActiveAlarm) {
                semantic.alertContainer.copy(alpha = 0.45f)
            } else {
                scheme.surfaceContainerLowest
            }
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (hasActiveAlarm) semantic.alert else scheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "ID: ${device.id} • TB: ${device.tbDeviceName}",
                        style = MaterialTheme.typography.bodySmall.tabularFigures(),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                ConnectionStatusBadge(
                    status = device.connectionStatus,
                    isStale = device.isTelemetryStale
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
            ) {
                DeviceTypeBadge(deviceType = device.deviceType)
                SemanticPillBadge(
                    label = device.roomName?.takeIf { it.isNotBlank() } ?: "Chưa gán phòng",
                    icon = Icons.Default.MeetingRoom,
                    containerColor = scheme.surfaceContainerHigh,
                    contentColor = scheme.onSurfaceVariant
                )
                device.environmentTelemetry?.let { env ->
                    SensorHealthBadge(health = env.sensorHealth)
                }
            }

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

            when (device.deviceType) {
                DeviceType.ENVIRONMENT -> EnvironmentQuickMetrics(device.environmentTelemetry)
                DeviceType.SECURITY -> SecurityQuickMetrics(device.securityTelemetry)
                DeviceType.UNKNOWN -> GenericQuickMetrics(device)
            }

            val lastSeenLabel = device.lastTelemetryTs ?: device.lastSeenAt
            if (!lastSeenLabel.isNullOrBlank()) {
                Text(
                    text = "Cập nhật gần nhất: $lastSeenLabel",
                    style = MaterialTheme.typography.labelSmall.tabularFigures(),
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EnvironmentQuickMetrics(telemetry: EnvironmentTelemetry?) {
    if (telemetry == null) {
        Text(
            text = "Chưa nhận bản tin telemetry môi trường từ thiết bị.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
    ) {
        MiniMetricTile(
            icon = Icons.Default.Thermostat,
            label = "Nhiệt độ",
            value = telemetry.temperatureC?.let {
                String.format(Locale.US, "%.1f °C", it)
            } ?: "N/A (Lỗi CB)",
            isFault = telemetry.temperatureC == null,
            modifier = Modifier.weight(1f)
        )
        MiniMetricTile(
            icon = Icons.Default.WaterDrop,
            label = "Độ ẩm",
            value = telemetry.humidityPct?.let {
                String.format(Locale.US, "%.1f %%", it)
            } ?: "N/A (Lỗi CB)",
            isFault = telemetry.humidityPct == null,
            modifier = Modifier.weight(1f)
        )
        val lightStr = when {
            telemetry.lightLux != null -> String.format(Locale.US, "%.0f lux", telemetry.lightLux)
            telemetry.lightRaw != null -> "ADC ${telemetry.lightRaw}"
            else -> "N/A (Lỗi CB)"
        }
        MiniMetricTile(
            icon = Icons.Default.LightMode,
            label = "Ánh sáng",
            value = lightStr,
            isFault = telemetry.lightLux == null && telemetry.lightRaw == null,
            modifier = Modifier.weight(1f)
        )
    }
    val lampLabel = when (telemetry.lampOn) {
        true -> "Đèn: BẬT"
        false -> "Đèn: TẮT"
        null -> "Đèn: --"
    }
    val fanLabel = when (telemetry.fanOn) {
        true -> "Quạt 12V: BẬT"
        false -> "Quạt 12V: TẮT"
        null -> "Quạt 12V: --"
    }
    val modeLabel = telemetry.mode?.let { "Chế độ: $it" } ?: "Chế độ: --"
    Text(
        text = "$lampLabel • $fanLabel • $modeLabel (Chỉ đọc)",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SecurityQuickMetrics(telemetry: SecurityTelemetry?) {
    if (telemetry == null) {
        Text(
            text = "Chưa nhận bản tin telemetry an ninh từ thiết bị.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
    ) {
        MiniMetricTile(
            icon = Icons.Default.Shield,
            label = "Chế độ",
            value = telemetry.securityMode ?: "N/A",
            isFault = false,
            modifier = Modifier.weight(1f)
        )
        MiniMetricTile(
            icon = Icons.Default.NotificationsActive,
            label = "Còi báo động",
            value = when (telemetry.alarmOn) {
                true -> "ĐANG BÁO ĐỘNG"
                false -> "Bình thường"
                null -> "N/A"
            },
            isFault = telemetry.alarmOn == true,
            modifier = Modifier.weight(1f)
        )
        MiniMetricTile(
            icon = Icons.Default.Sensors,
            label = "Mô hình cửa SG90",
            value = telemetry.servoAngle?.let { "$it°" } ?: "N/A",
            isFault = false,
            modifier = Modifier.weight(1f)
        )
    }
    val motionText = when (telemetry.motionDetected) {
        true -> "PIR: Phát hiện chuyển động"
        false -> "PIR: Không có chuyển động"
        null -> "PIR: --"
    }
    val eventText = telemetry.eventType?.let { "Sự kiện: $it" } ?: "Sự kiện: --"
    Text(
        text = "$motionText • $eventText",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun GenericQuickMetrics(device: SmartDevice) {
    if (device.rawTelemetry.isEmpty()) {
        Text(
            text = "Chưa có dữ liệu telemetry.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        val summary = device.rawTelemetry.entries.take(3).joinToString(" • ") { "${it.key}: ${it.value}" }
        Text(
            text = summary,
            style = MaterialTheme.typography.bodySmall.tabularFigures(),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MiniMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    isFault: Boolean,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val containerColor = if (isFault) semantic.warningContainer.copy(alpha = 0.65f) else scheme.surfaceContainerLow
    val valueColor = if (isFault) semantic.onWarningContainer else scheme.onSurface

    Surface(
        modifier = modifier,
        shape = CornerTokens.Input,
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = SpacingTokens.xs, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                    tint = scheme.primary
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.tabularFigures(),
                fontWeight = FontWeight.SemiBold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
