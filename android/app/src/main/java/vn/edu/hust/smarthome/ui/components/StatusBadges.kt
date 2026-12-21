package vn.edu.hust.smarthome.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.JoinRequestStatus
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
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
            label = "Trực tuyến • Chậm",
            icon = Icons.Default.Warning,
            containerColor = semantic.warningContainer,
            contentColor = semantic.onWarningContainer,
            modifier = modifier,
            accessibilityText = "Trạng thái: Trực tuyến, dữ liệu cập nhật chậm"
        )
        status == ConnectionStatus.ONLINE -> SemanticPillBadge(
            label = "Trực tuyến",
            icon = Icons.Default.CheckCircle,
            containerColor = semantic.onlineContainer,
            contentColor = semantic.onOnlineContainer,
            modifier = modifier,
            accessibilityText = "Trạng thái: Trực tuyến"
        )
        status == ConnectionStatus.OFFLINE -> SemanticPillBadge(
            label = "Ngoại tuyến",
            icon = Icons.Default.CloudOff,
            containerColor = semantic.offlineContainer,
            contentColor = semantic.onOfflineContainer,
            modifier = modifier,
            accessibilityText = "Trạng thái: Ngoại tuyến"
        )
        else -> SemanticPillBadge(
            label = "Đang kiểm tra",
            icon = Icons.Default.HelpOutline,
            containerColor = semantic.offlineContainer,
            contentColor = semantic.onOfflineContainer,
            modifier = modifier,
            accessibilityText = "Trạng thái: Đang kiểm tra"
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
            label = "Ổn định",
            icon = Icons.Default.CheckCircle,
            containerColor = semantic.onlineContainer,
            contentColor = semantic.onOnlineContainer,
            modifier = modifier
        )
        SensorHealth.DEGRADED -> SemanticPillBadge(
            label = "Tín hiệu yếu",
            icon = Icons.Default.Warning,
            containerColor = semantic.warningContainer,
            contentColor = semantic.onWarningContainer,
            modifier = modifier
        )
        SensorHealth.FAULT -> SemanticPillBadge(
            label = "Cần kiểm tra",
            icon = Icons.Default.ErrorOutline,
            containerColor = semantic.alertContainer,
            contentColor = semantic.onAlertContainer,
            modifier = modifier
        )
        SensorHealth.UNKNOWN -> {
            // Unobtrusive: hide technical unknown sensor badge when device has not reported health
        }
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
            label = "Môi trường",
            icon = Icons.Default.Thermostat,
            containerColor = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
            modifier = modifier
        )
        DeviceType.SECURITY -> SemanticPillBadge(
            label = "An ninh",
            icon = Icons.Default.Shield,
            containerColor = scheme.tertiaryContainer,
            contentColor = scheme.onTertiaryContainer,
            modifier = modifier
        )
        DeviceType.OTHER -> SemanticPillBadge(
            label = "Thiết bị khác",
            icon = Icons.Default.DevicesOther,
            containerColor = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer,
            modifier = modifier
        )
        DeviceType.UNKNOWN -> SemanticPillBadge(
            label = "Thiết bị thông minh",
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
    if (role == SystemRole.ROLE_ADMIN) {
        SemanticPillBadge(
            label = "Chủ nhà",
            icon = Icons.Default.Home,
            containerColor = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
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
    if (role.isHomeAdmin) {
        SemanticPillBadge(
            label = "Chủ nhà",
            icon = Icons.Default.Home,
            containerColor = scheme.primaryContainer,
            contentColor = scheme.onPrimaryContainer,
            modifier = modifier
        )
    } else {
        SemanticPillBadge(
            label = "Thành viên",
            icon = Icons.Default.Person,
            containerColor = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer,
            modifier = modifier
        )
    }
}

@Composable
fun JoinRequestStatusBadge(
    status: JoinRequestStatus,
    modifier: Modifier = Modifier
) {
    val semantic = SmartHomeThemeTokens.semanticColors
    val scheme = MaterialTheme.colorScheme
    when (status) {
        JoinRequestStatus.PENDING -> SemanticPillBadge(
            label = "Đang chờ duyệt",
            icon = Icons.Default.HourglassTop,
            containerColor = semantic.warningContainer,
            contentColor = semantic.onWarningContainer,
            modifier = modifier
        )
        JoinRequestStatus.APPROVED -> SemanticPillBadge(
            label = "Đã chấp nhận",
            icon = Icons.Default.CheckCircle,
            containerColor = semantic.onlineContainer,
            contentColor = semantic.onOnlineContainer,
            modifier = modifier
        )
        JoinRequestStatus.REJECTED -> SemanticPillBadge(
            label = "Đã từ chối",
            icon = Icons.Default.ErrorOutline,
            containerColor = semantic.alertContainer,
            contentColor = semantic.onAlertContainer,
            modifier = modifier
        )
        JoinRequestStatus.CANCELLED -> SemanticPillBadge(
            label = "Đã hủy",
            icon = Icons.Default.Cancel,
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurfaceVariant,
            modifier = modifier
        )
        JoinRequestStatus.UNKNOWN -> SemanticPillBadge(
            label = "Không xác định",
            icon = Icons.Default.HelpOutline,
            containerColor = scheme.surfaceContainerHigh,
            contentColor = scheme.onSurfaceVariant,
            modifier = modifier
        )
    }
}
