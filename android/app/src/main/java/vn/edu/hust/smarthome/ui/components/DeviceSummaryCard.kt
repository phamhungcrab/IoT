package vn.edu.hust.smarthome.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.EnvironmentTelemetry
import vn.edu.hust.smarthome.domain.model.SecurityTelemetry
import vn.edu.hust.smarthome.domain.model.SensorHealth
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@Composable
fun DeviceSummaryCard(
    device: SmartDevice,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val hasActiveAlarm = device.securityTelemetry?.alarmOn == true
    val roomTitle = device.roomName?.takeIf { it.isNotBlank() } ?: "Chưa xếp phòng"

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
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                ConnectionStatusBadge(
                    status = device.connectionStatus,
                    isStale = device.isTelemetryStale
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
            ) {
                DeviceMetadataRow(
                    label = "Vai trò",
                    value = formatDeviceRoleLabel(device.deviceType)
                )
                DeviceMetadataRow(
                    label = "Phòng",
                    value = roomTitle
                )
                val sensorHealth = device.environmentTelemetry?.sensorHealth
                if (sensorHealth != null && sensorHealth != SensorHealth.UNKNOWN) {
                    val (healthLabel, healthColor) = when (sensorHealth) {
                        SensorHealth.OK -> "Ổn định" to semantic.online
                        SensorHealth.DEGRADED -> "Tín hiệu yếu" to semantic.warning
                        SensorHealth.FAULT -> "Cần kiểm tra" to semantic.alert
                        SensorHealth.UNKNOWN -> "" to scheme.onSurface
                    }
                    DeviceMetadataRow(
                        label = "Cảm biến",
                        value = healthLabel,
                        valueColor = healthColor
                    )
                }
            }

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

            when (device.deviceType) {
                DeviceType.ENVIRONMENT -> EnvironmentQuickMetrics(
                    telemetry = device.environmentTelemetry
                )
                DeviceType.SECURITY -> SecurityQuickMetrics(
                    telemetry = device.securityTelemetry
                )
                DeviceType.OTHER, DeviceType.UNKNOWN -> GenericQuickMetrics(device)
            }

            val lastSeenLabel = device.lastTelemetryTs ?: device.lastSeenAt
            if (!lastSeenLabel.isNullOrBlank()) {
                Text(
                    text = "Cập nhật: ${formatDateTimeFriendly(lastSeenLabel)}",
                    style = MaterialTheme.typography.labelSmall.tabularFigures(),
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatDeviceRoleLabel(deviceType: DeviceType): String = when (deviceType) {
    DeviceType.ENVIRONMENT -> "Môi trường"
    DeviceType.SECURITY -> "An ninh"
    DeviceType.OTHER -> "Khác"
    DeviceType.UNKNOWN -> "Thiết bị thông minh"
}

@Composable
private fun DeviceMetadataRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(SpacingTokens.sm))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun EnvironmentQuickMetrics(
    telemetry: EnvironmentTelemetry?
) {
    val hasAnySensor = telemetry != null && (
        telemetry.temperatureC != null ||
            telemetry.humidityPct != null ||
            telemetry.lightLux != null ||
            telemetry.lightRaw != null
        )

    if (!hasAnySensor) {
        Text(
            text = "Chưa có dữ liệu cảm biến",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else if (telemetry != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
        ) {
            MiniMetricTile(
                icon = Icons.Default.Thermostat,
                label = "Nhiệt độ",
                value = telemetry.temperatureC?.let {
                    String.format(Locale.US, "%.1f°C", it)
                } ?: "--",
                isAlert = false,
                modifier = Modifier.weight(1f)
            )
            MiniMetricTile(
                icon = Icons.Default.WaterDrop,
                label = "Độ ẩm",
                value = telemetry.humidityPct?.let {
                    String.format(Locale.US, "%.0f%%", it)
                } ?: "--",
                isAlert = false,
                modifier = Modifier.weight(1f)
            )
            val lightStr = when {
                telemetry.lightLux != null -> formatLightLux(telemetry.lightLux)
                telemetry.lightRaw != null -> "Mức ${telemetry.lightRaw}"
                else -> "--"
            }
            MiniMetricTile(
                icon = Icons.Default.LightMode,
                label = "Ánh sáng",
                value = lightStr,
                isAlert = false,
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (telemetry != null &&
        (telemetry.lampOn != null || telemetry.fanOn != null || !telemetry.mode.isNullOrBlank())
    ) {
        val parts = buildList {
            telemetry.lampOn?.let { add("Đèn: ${if (it) "Bật" else "Tắt"}") }
            telemetry.fanOn?.let { add("Quạt: ${if (it) "Bật" else "Tắt"}") }
            if (!telemetry.mode.isNullOrBlank()) {
                add("Chế độ: ${formatOperationMode(telemetry.mode)}")
            }
        }
        if (parts.isNotEmpty()) {
            Text(
                text = parts.joinToString(" • "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SecurityQuickMetrics(
    telemetry: SecurityTelemetry?
) {
    val scheme = MaterialTheme.colorScheme
    val hasAnySecurityData = telemetry != null && (
        !telemetry.securityMode.isNullOrBlank() ||
            telemetry.alarmOn != null ||
            telemetry.motionDetected != null ||
            telemetry.servoAngle != null
        )

    if (!hasAnySecurityData) {
        Text(
            text = "Chưa có dữ liệu cảm biến",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
    } else if (telemetry != null) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
        ) {
            MiniMetricTile(
                icon = Icons.Default.Shield,
                label = "Bảo vệ",
                value = formatSecurityMode(telemetry.securityMode),
                isAlert = false,
                modifier = Modifier.weight(1f)
            )
            MiniMetricTile(
                icon = Icons.Default.NotificationsActive,
                label = "Báo động",
                value = when (telemetry.alarmOn) {
                    true -> "Kích hoạt"
                    false -> "Tắt"
                    null -> "--"
                },
                isAlert = telemetry.alarmOn == true,
                modifier = Modifier.weight(1f)
            )
            MiniMetricTile(
                icon = Icons.Default.Sensors,
                label = "Cửa",
                value = telemetry.servoAngle?.let { angle ->
                    if (angle <= 5) "Đang đóng" else "Mở $angle°"
                } ?: "--",
                isAlert = false,
                modifier = Modifier.weight(1f)
            )
        }

        if (telemetry.motionDetected != null) {
            val motionText = if (telemetry.motionDetected) {
                "Phát hiện có chuyển động"
            } else {
                "Không có chuyển động"
            }
            Text(
                text = motionText,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GenericQuickMetrics(device: SmartDevice) {
    if (device.rawTelemetry.isEmpty()) {
        Text(
            text = "Chưa có dữ liệu từ thiết bị",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Text(
            text = "Đã cập nhật dữ liệu hoạt động",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MiniMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    isAlert: Boolean,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val containerColor = if (isAlert) semantic.alertContainer else scheme.surfaceContainerLow
    val valueColor = if (isAlert) semantic.onAlertContainer else scheme.onSurface
    val iconTint = if (isAlert) semantic.onAlertContainer else scheme.primary
    val labelColor = if (isAlert) semantic.onAlertContainer.copy(alpha = 0.85f) else scheme.onSurfaceVariant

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
                    tint = iconTint
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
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
