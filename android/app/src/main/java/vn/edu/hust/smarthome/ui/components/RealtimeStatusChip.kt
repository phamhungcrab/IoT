package vn.edu.hust.smarthome.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import vn.edu.hust.smarthome.domain.model.AlertSeverityLevel
import vn.edu.hust.smarthome.domain.model.LiveSecurityAlertEvent
import vn.edu.hust.smarthome.domain.model.RealtimeConnectionState
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@Composable
fun RealtimeStatusBadge(
    state: RealtimeConnectionState,
    autoRefreshEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors

    val (label, accessibility, icon, container, content) = when {
        !autoRefreshEnabled -> Quint(
            "Đã tạm dừng",
            "Tự động cập nhật đang tạm dừng",
            Icons.Default.CloudQueue,
            scheme.surfaceContainerHigh,
            scheme.onSurfaceVariant
        )
        state == RealtimeConnectionState.CONNECTED -> Quint(
            "Đồng bộ trực tiếp",
            "Kết nối thời gian thực đang hoạt động",
            Icons.Default.Bolt,
            semantic.onlineContainer,
            semantic.onOnlineContainer
        )
        state == RealtimeConnectionState.CONNECTING -> Quint(
            "Đang kết nối…",
            "Đang thiết lập kết nối thời gian thực",
            Icons.Default.Sync,
            scheme.primaryContainer,
            scheme.onPrimaryContainer
        )
        state == RealtimeConnectionState.RECONNECTING -> Quint(
            "Đang kết nối lại…",
            "Đang kết nối lại với máy chủ",
            Icons.Default.Sync,
            semantic.warningContainer,
            semantic.onWarningContainer
        )
        state == RealtimeConnectionState.ERROR -> Quint(
            "Cập nhật định kỳ",
            "Đang cập nhật định kỳ do kết nối thời gian thực bị gián đoạn",
            Icons.Default.CloudQueue,
            semantic.warningContainer,
            semantic.onWarningContainer
        )
        else -> Quint(
            "Chờ kết nối",
            "Đang chờ thiết lập kết nối thời gian thực",
            Icons.Default.CloudQueue,
            scheme.surfaceContainerHigh,
            scheme.onSurfaceVariant
        )
    }

    SemanticPillBadge(
        label = label,
        icon = icon,
        containerColor = container,
        contentColor = content,
        modifier = modifier,
        accessibilityText = accessibility
    )
}

@Composable
fun LiveSecurityAlertRow(
    alert: LiveSecurityAlertEvent,
    onDismiss: () -> Unit,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val semantic = SmartHomeThemeTokens.semanticColors

    val isCritical = alert.severity == AlertSeverityLevel.CRITICAL || alert.severity == AlertSeverityLevel.HIGH
    val containerColor = if (isCritical) semantic.alertContainer else semantic.warningContainer
    val contentColor = if (isCritical) semantic.onAlertContainer else semantic.onWarningContainer
    val accentBorder = if (isCritical) semantic.alert else semantic.warning

    val severityLabel = when (alert.severity) {
        AlertSeverityLevel.CRITICAL -> "Khẩn cấp"
        AlertSeverityLevel.HIGH -> "Cảnh báo cao"
        AlertSeverityLevel.MEDIUM -> "Cảnh báo"
        AlertSeverityLevel.LOW -> "Lưu ý"
        AlertSeverityLevel.INFO -> "Thông tin"
        AlertSeverityLevel.UNKNOWN -> "Cảnh báo"
    }

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = SpacingTokens.sm, top = SpacingTokens.xs, bottom = SpacingTokens.xs, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
        ) {
            Icon(
                imageVector = if (isCritical) Icons.Default.NotificationsActive else Icons.Default.Warning,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = severityLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                    alert.createdAt?.let { ts ->
                        Text(
                            text = formatDateTimeFriendly(ts),
                            style = MaterialTheme.typography.labelSmall.tabularFigures(),
                            color = contentColor.copy(alpha = 0.85f)
                        )
                    }
                }
                Text(
                    text = alert.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(
                    minWidth = SpacingTokens.TouchMin,
                    minHeight = SpacingTokens.TouchMin
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Ẩn cảnh báo",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = CornerTokens.Input,
            color = containerColor,
            contentColor = contentColor,
            border = BorderStroke(1.dp, accentBorder.copy(alpha = 0.5f)),
            modifier = modifier.fillMaxWidth(),
            content = rowContent
        )
    } else {
        Surface(
            shape = CornerTokens.Input,
            color = containerColor,
            contentColor = contentColor,
            border = BorderStroke(1.dp, accentBorder.copy(alpha = 0.5f)),
            modifier = modifier.fillMaxWidth(),
            content = rowContent
        )
    }
}

private data class Quint<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)
