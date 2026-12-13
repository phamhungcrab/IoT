package vn.edu.hust.smarthome.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.SensorHealth
import vn.edu.hust.smarthome.domain.model.SystemRole
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens

@Composable
fun SemanticPillBadge(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    accessibilityText: String = label
) {
    Surface(
        modifier = modifier.semantics { contentDescription = accessibilityText },
        shape = CornerTokens.Badge,
        color = containerColor,
        contentColor = contentColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = SpacingTokens.xs, vertical = SpacingTokens.xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
fun ConnectionStatusBadge(
    status: ConnectionStatus,
    isStale: Boolean = false,
    modifier: Modifier = Modifier
) {
    val semantic = SmartHomeThemeTokens.semanticColors
    when {
        status == ConnectionStatus.ONLINE && isStale -> SemanticPillBadge(
            label = "Online • Dữ liệu cũ",
            icon = Icons.Default.Warning,
            containerColor = semantic.warningContainer,
            contentColor = semantic.onWarningContainer,
            modifier = modifier,
            accessibilityText = "Trạng thái kết nối: Online nhưng telemetry đã cũ"
        )
        status == ConnectionStatus.ONLINE -> SemanticPillBadge(
            label = "Online",
            icon = Icons.Default.CheckCircle,
            containerColor = semantic.onlineContainer,
            contentColor = semantic.onOnlineContainer,
            modifier = modifier,
            accessibilityText = "Trạng thái kết nối: Online"
        )
        status == ConnectionStatus.OFFLINE -> SemanticPillBadge(
            label = "Offline",
            icon = Icons.Default.CloudOff,
            containerColor = semantic.offlineContainer,
            contentColor = semantic.onOfflineContainer,
            modifier = modifier,
            accessibilityText = "Trạng thái kết nối: Offline"
        )
        else -> SemanticPillBadge(
            label = "Chưa rõ",
            icon = Icons.Default.HelpOutline,
            containerColor = semantic.offlineContainer,
            contentColor = semantic.onOfflineContainer,
            modifier = modifier,
            accessibilityText = "Trạng thái kết nối: Chưa xác định"
        )
    }
}

@Composable
fun SensorHealthBadge(
    health: SensorHealth,
    modifier: Modifier = Modifier
) {
    val semantic = SmartHomeThemeTokens.semanticColors
    when (health) {
        SensorHealth.OK -> SemanticPillBadge(
            label = "Cảm biến: OK",
            icon = Icons.Default.CheckCircle,
            containerColor = semantic.onlineContainer,
            contentColor = semantic.onOnlineContainer,
            modifier = modifier
        )
        SensorHealth.DEGRADED -> SemanticPillBadge(
            label = "Cảm biến: Suy giảm",
            icon = Icons.Default.Warning,
            containerColor = semantic.warningContainer,
            contentColor = semantic.onWarningContainer,
            modifier = modifier
        )
        SensorHealth.FAULT -> SemanticPillBadge(
            label = "Cảm biến: Lỗi (FAULT)",
            icon = Icons.Default.ErrorOutline,
            containerColor = semantic.alertContainer,
            contentColor = semantic.onAlertContainer,
            modifier = modifier
        )
        SensorHealth.UNKNOWN -> SemanticPillBadge(
            label = "Cảm biến: Chưa báo cáo",
            icon = Icons.Default.HelpOutline,
            containerColor = semantic.offlineContainer,
            contentColor = semantic.onOfflineContainer,
            modifier = modifier
        )
    }
}

@Composable
fun DeviceTypeBadge(
    deviceType: DeviceType,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    when (deviceType) {
        DeviceType.ENVIRONMENT -> SemanticPillBadge(
            label = "Môi trường (Node A)",
            icon = Icons.Default.Thermostat,
            containerColor = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
            modifier = modifier
        )
        DeviceType.SECURITY -> SemanticPillBadge(
            label = "An ninh (Node B)",
            icon = Icons.Default.Shield,
            containerColor = scheme.tertiaryContainer,
            contentColor = scheme.onTertiaryContainer,
            modifier = modifier
        )
        DeviceType.UNKNOWN -> SemanticPillBadge(
            label = "Thiết bị IoT",
            icon = Icons.Default.Sensors,
            containerColor = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer,
            modifier = modifier
        )
    }
}

@Composable
fun SystemRoleBadge(
    role: SystemRole,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    when (role) {
        SystemRole.ROLE_ADMIN -> SemanticPillBadge(
            label = "ROLE_ADMIN",
            icon = Icons.Default.AdminPanelSettings,
            containerColor = scheme.tertiaryContainer,
            contentColor = scheme.onTertiaryContainer,
            modifier = modifier
        )
        SystemRole.ROLE_USER -> SemanticPillBadge(
            label = "ROLE_USER",
            icon = Icons.Default.Person,
            containerColor = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer,
            modifier = modifier
        )
        SystemRole.UNKNOWN -> SemanticPillBadge(
            label = "UNKNOWN_ROLE",
            icon = Icons.Default.HelpOutline,
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurfaceVariant,
            modifier = modifier
        )
    }
}

@Composable
fun HomeRoleBadge(
    role: HomeRole,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    when (role) {
        HomeRole.OWNER -> SemanticPillBadge(
            label = "OWNER (Toàn quyền)",
            icon = Icons.Default.AdminPanelSettings,
            containerColor = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
            modifier = modifier
        )
        HomeRole.ADMIN -> SemanticPillBadge(
            label = "ADMIN (Quản lý TB)",
            icon = Icons.Default.Shield,
            containerColor = scheme.tertiaryContainer,
            contentColor = scheme.onTertiaryContainer,
            modifier = modifier
        )
        HomeRole.MEMBER -> SemanticPillBadge(
            label = "MEMBER (Chỉ xem)",
            icon = Icons.Default.Person,
            containerColor = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer,
            modifier = modifier
        )
        HomeRole.UNKNOWN -> SemanticPillBadge(
            label = "UNKNOWN",
            icon = Icons.Default.HelpOutline,
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurfaceVariant,
            modifier = modifier
        )
    }
}

@Composable
fun HonestyNoticeCard(
    badgeTitle: String,
    description: String,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(
            containerColor = scheme.surfaceContainerLow,
            contentColor = scheme.onSurfaceVariant
        ),
        border = BorderStroke(1.dp, scheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(SpacingTokens.md),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(SpacingTokens.sm))
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)) {
                Text(
                    text = badgeTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
}
