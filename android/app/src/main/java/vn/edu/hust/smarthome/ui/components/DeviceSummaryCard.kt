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
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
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
import vn.edu.hust.smarthome.domain.model.DeviceControlCommand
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
    modifier: Modifier = Modifier,
    canControl: Boolean = false,
    onQuickCommand: ((DeviceControlCommand) -> Unit)? = null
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
                        text = roomTitle,
                        style = MaterialTheme.typography.bodySmall,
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
                    label = roomTitle,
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
                DeviceType.ENVIRONMENT -> EnvironmentQuickMetricsAndControls(
                    telemetry = device.environmentTelemetry,
                    canControl = canControl && onQuickCommand != null,
                    onQuickCommand = onQuickCommand
                )
                DeviceType.SECURITY -> SecurityQuickMetricsAndControls(
                    telemetry = device.securityTelemetry,
                    canControl = canControl && onQuickCommand != null,
                    onQuickCommand = onQuickCommand
                )
                DeviceType.UNKNOWN -> GenericQuickMetrics(device)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnvironmentQuickMetricsAndControls(
    telemetry: EnvironmentTelemetry?,
    canControl: Boolean,
    onQuickCommand: ((DeviceControlCommand) -> Unit)?
) {
    val hasAnySensor = telemetry != null && (
        telemetry.temperatureC != null ||
            telemetry.humidityPct != null ||
            telemetry.lightLux != null ||
            telemetry.lightRaw != null
        )

    if (!hasAnySensor) {
        Text(
            text = "Chưa có số liệu cảm biến",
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
                telemetry.lightLux != null -> String.format(Locale.US, "%.0f lux", telemetry.lightLux)
                telemetry.lightRaw != null -> "${telemetry.lightRaw} mức sáng"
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

    val lampOn = telemetry?.lampOn == true
    val fanOn = telemetry?.fanOn == true
    val isAuto = telemetry?.mode?.equals("AUTO", ignoreCase = true) != false

    if (canControl && onQuickCommand != null) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
        ) {
            FilterChip(
                selected = lampOn,
                onClick = { onQuickCommand(DeviceControlCommand.SetLamp(!lampOn)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Lightbulb,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(if (lampOn) "Đèn: Bật" else "Đèn: Tắt") },
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            )
            FilterChip(
                selected = fanOn,
                onClick = { onQuickCommand(DeviceControlCommand.SetFan(!fanOn)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Air,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(if (fanOn) "Quạt: Bật" else "Quạt: Tắt") },
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            )
            FilterChip(
                selected = isAuto,
                onClick = {
                    onQuickCommand(
                        DeviceControlCommand.SetEnvironmentMode(if (isAuto) "MANUAL" else "AUTO")
                    )
                },
                label = { Text(if (isAuto) "Tự động" else "Thủ công") },
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            )
        }
    } else if (telemetry != null &&
        (telemetry.lampOn != null || telemetry.fanOn != null || !telemetry.mode.isNullOrBlank())
    ) {
        val parts = buildList {
            telemetry.lampOn?.let { add("Đèn: ${if (it) "Đang bật" else "Đang tắt"}") }
            telemetry.fanOn?.let { add("Quạt: ${if (it) "Đang bật" else "Đang tắt"}") }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SecurityQuickMetricsAndControls(
    telemetry: SecurityTelemetry?,
    canControl: Boolean,
    onQuickCommand: ((DeviceControlCommand) -> Unit)?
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
            text = "Chưa có số liệu cảm biến",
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
                label = "Chế độ",
                value = formatSecurityMode(telemetry.securityMode),
                isAlert = false,
                modifier = Modifier.weight(1f)
            )
            MiniMetricTile(
                icon = Icons.Default.NotificationsActive,
                label = "Báo động",
                value = when (telemetry.alarmOn) {
                    true -> "Đang báo động"
                    false -> "Tắt"
                    null -> "--"
                },
                isAlert = telemetry.alarmOn == true,
                modifier = Modifier.weight(1f)
            )
            MiniMetricTile(
                icon = Icons.Default.Sensors,
                label = "Cửa ra vào",
                value = telemetry.servoAngle?.let { angle ->
                    if (angle <= 5) "Đang đóng" else "Mở $angle°"
                } ?: "--",
                isAlert = false,
                modifier = Modifier.weight(1f)
            )
        }

        if (telemetry.motionDetected != null) {
            val motionText = if (telemetry.motionDetected) {
                "Chuyển động: Có chuyển động"
            } else {
                "Chuyển động: Bình thường"
            }
            Text(
                text = motionText,
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant
            )
        }
    }

    val isAway = telemetry?.securityMode?.equals("AWAY", ignoreCase = true) == true
    val doorOpen = (telemetry?.servoAngle ?: 0) > 5
    val alarmActive = telemetry?.alarmOn == true

    if (canControl && onQuickCommand != null) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
        ) {
            FilterChip(
                selected = isAway,
                onClick = {
                    onQuickCommand(
                        DeviceControlCommand.SetSecurityMode(if (isAway) "HOME" else "AWAY")
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(if (isAway) "Chế độ: Vắng nhà" else "Chế độ: Ở nhà") },
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            )
            FilterChip(
                selected = doorOpen,
                onClick = {
                    onQuickCommand(DeviceControlCommand.SetDoorAngle(if (doorOpen) 0 else 90))
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.MeetingRoom,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(if (doorOpen) "Đóng cửa" else "Mở cửa") },
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            )
            if (alarmActive) {
                FilledTonalButton(
                    onClick = { onQuickCommand(DeviceControlCommand.SetAlarm(false)) },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsOff,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Tắt còi")
                }
            }
        }
    }
}

@Composable
private fun GenericQuickMetrics(device: SmartDevice) {
    if (device.rawTelemetry.isEmpty()) {
        Text(
            text = "Chưa có số liệu cảm biến",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Text(
            text = "Đã nhận số liệu hoạt động mới",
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
