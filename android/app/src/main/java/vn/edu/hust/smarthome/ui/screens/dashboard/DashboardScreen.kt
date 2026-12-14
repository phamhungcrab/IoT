package vn.edu.hust.smarthome.ui.screens.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.domain.model.DerivedRoomSummary
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.ui.components.ConnectivityBanner
import vn.edu.hust.smarthome.ui.components.DeviceSummaryCard
import vn.edu.hust.smarthome.ui.components.EmptyStateCard
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.components.SemanticPillBadge
import vn.edu.hust.smarthome.ui.components.SkeletonCardList
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onOpenDeviceDetail: (String) -> Unit,
    onOpenDevicesForRoom: (Long?) -> Unit,
    onOpenAllDevices: () -> Unit,
    onOpenRealtimeStream: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val snackbarHostState = remember { SnackbarHostState() }
    val user = uiState.user

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = uiState.activeHomeName,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val syncSub = buildString {
                            user?.let { append("Xin chào, ${it.fullName}") }
                            uiState.lastSyncedLabel?.let { append(" • $it") }
                        }
                        if (syncSub.isNotBlank()) {
                            Text(
                                text = syncSub,
                                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::refreshProfileAndDevices,
                        modifier = Modifier.defaultMinSize(
                            minWidth = SpacingTokens.TouchMin,
                            minHeight = SpacingTokens.TouchMin
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = stringResource(R.string.ui_dashboard_refresh_now)
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
        ) {
            if ((uiState.error is AppError.Offline || uiState.error is AppError.Timeout) &&
                uiState.devices.isNotEmpty()
            ) {
                item(key = "offline_banner") {
                    ConnectivityBanner(
                        message = "Kết nối mạng không ổn định. Đang hiển thị số liệu gần nhất.",
                        onRetry = { viewModel.loadDashboardDevices(silent = false) }
                    )
                }
            }

            // Welcome Empty Home State for unassigned new accounts
            if (user != null && user.homes.isEmpty() && !user.isSystemAdmin) {
                item(key = "no_home_assigned") {
                    EmptyStateCard(
                        icon = Icons.Default.Home,
                        title = stringResource(R.string.ui_dashboard_no_home_title),
                        description = "Tài khoản @${user.username} chưa được thêm vào ngôi nhà nào. Hãy nhờ Chủ nhà thêm bạn vào nhà để bắt đầu sử dụng.",
                        supportingMetadata = "Mã tài khoản: #${user.id}",
                        actionLabel = if (uiState.isRefreshingProfile) {
                            "Đang tải lại…"
                        } else {
                            stringResource(R.string.ui_dashboard_refresh_profile)
                        },
                        onAction = viewModel::refreshProfileAndDevices
                    )
                }
                if (uiState.error != null) {
                    item(key = "no_home_error") {
                        ErrorStateCard(
                            error = uiState.error!!,
                            canRetry = uiState.canRetry,
                            onRetry = viewModel::refreshProfileAndDevices
                        )
                    }
                }
                return@LazyColumn
            }

            // Home Header Card (Active Home + strictly 2-role badge: Chủ nhà vs Thành viên + Live link)
            if (user != null) {
                item(key = "home_role_bar") {
                    Card(
                        shape = CornerTokens.Card,
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, scheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(SpacingTokens.md),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                                ) {
                                    SemanticPillBadge(
                                        label = if (uiState.isHomeownerRole) "Chủ nhà" else "Thành viên",
                                        icon = if (uiState.isHomeownerRole) {
                                            Icons.Default.Home
                                        } else {
                                            Icons.Default.Person
                                        },
                                        containerColor = if (uiState.isHomeownerRole) {
                                            scheme.primaryContainer
                                        } else {
                                            scheme.secondaryContainer
                                        },
                                        contentColor = if (uiState.isHomeownerRole) {
                                            scheme.onPrimaryContainer
                                        } else {
                                            scheme.onSecondaryContainer
                                        }
                                    )
                                    if (uiState.demoSimulationEnabled) {
                                        Surface(
                                            onClick = onOpenRealtimeStream,
                                            shape = CornerTokens.Badge,
                                            color = semantic.onlineContainer,
                                            contentColor = semantic.onOnlineContainer
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(
                                                    horizontal = SpacingTokens.xs,
                                                    vertical = SpacingTokens.xxs
                                                ),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(semantic.online)
                                                )
                                                Text(
                                                    text = "Trực tiếp",
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                        }
                                    }
                                }

                                FilterChip(
                                    selected = uiState.autoRefreshEnabled,
                                    onClick = {
                                        viewModel.toggleAutoRefresh(!uiState.autoRefreshEnabled)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Autorenew,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(stringResource(R.string.ui_dashboard_auto_refresh)) },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                )
                            }

                            if (user.homes.size > 1 || (user.isSystemAdmin && user.homes.isNotEmpty())) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                                ) {
                                    if (user.isSystemAdmin) {
                                        FilterChip(
                                            selected = uiState.selectedHomeId == null,
                                            onClick = { viewModel.selectHome(null) },
                                            label = { Text("Tất cả ngôi nhà") },
                                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                        )
                                    }
                                    user.homes.forEach { membership ->
                                        FilterChip(
                                            selected = uiState.selectedHomeId == membership.homeId,
                                            onClick = { viewModel.selectHome(membership.homeId) },
                                            label = { Text(membership.homeName) },
                                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Active Security Alarm Banner + Instant Silence Button for Chủ nhà
            if (uiState.summary.activeAlarmCount > 0) {
                item(key = "active_alarm_banner") {
                    Surface(
                        shape = CornerTokens.Card,
                        color = semantic.alertContainer,
                        contentColor = semantic.onAlertContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(SpacingTokens.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null
                                )
                                Text(
                                    text = "Cảnh báo an ninh: Phát hiện báo động tại ${uiState.summary.activeAlarmCount} thiết bị!",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            if (uiState.isHomeownerRole) {
                                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                Button(
                                    onClick = viewModel::silenceAllAlarms,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = scheme.error,
                                        contentColor = scheme.onError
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
            }

            // Bảng chế độ nhanh của Chủ nhà (Quick Scenes for Homeowner)
            if (uiState.isHomeownerRole && uiState.devices.isNotEmpty()) {
                item(key = "homeowner_quick_scenes") {
                    HomeownerQuickScenesCard(
                        devices = uiState.devices,
                        automation = uiState.automationState,
                        hasActiveAlarm = uiState.summary.activeAlarmCount > 0,
                        onSelectSecurityMode = viewModel::applyHomeSecurityScene,
                        onSilenceAlarm = viewModel::silenceAllAlarms,
                        onSelectEnvironmentMode = viewModel::applyHomeEnvironmentScene
                    )
                }
            }

            // Trạng thái & Số liệu trực tiếp (Live Summary Cards)
            item(key = "live_metrics_summary") {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Trạng thái & Số liệu trực tiếp",
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onOpenRealtimeStream,
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ShowChart,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Xem biểu đồ")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        LiveStatCard(
                            title = "Đang hoạt động",
                            value = "${uiState.summary.onlineCount} / ${uiState.summary.totalDevices}",
                            icon = Icons.Default.CheckCircle,
                            accentColor = semantic.online,
                            containerColor = semantic.onlineContainer.copy(alpha = 0.55f),
                            modifier = Modifier.weight(1f)
                        )
                        LiveStatCard(
                            title = "An ninh cửa",
                            value = uiState.summary.doorSecurityDisplay,
                            icon = Icons.Default.Shield,
                            accentColor = if (uiState.summary.activeAlarmCount > 0) {
                                semantic.alert
                            } else {
                                scheme.tertiary
                            },
                            containerColor = if (uiState.summary.activeAlarmCount > 0) {
                                semantic.alertContainer
                            } else {
                                scheme.surfaceContainerLow
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        LiveStatCard(
                            title = "Nhiệt độ",
                            value = uiState.summary.roomTempDisplay,
                            icon = Icons.Default.Thermostat,
                            accentColor = semantic.chartTemp,
                            containerColor = scheme.surfaceContainerLow,
                            modifier = Modifier.weight(1f)
                        )
                        LiveStatCard(
                            title = "Độ ẩm",
                            value = uiState.summary.humidityDisplay,
                            icon = Icons.Default.WaterDrop,
                            accentColor = semantic.chartHumidity,
                            containerColor = scheme.surfaceContainerLow,
                            modifier = Modifier.weight(1f)
                        )
                        LiveStatCard(
                            title = "Ánh sáng",
                            value = uiState.summary.lightDisplay,
                            icon = Icons.Default.LightMode,
                            accentColor = semantic.chartLight,
                            containerColor = scheme.surfaceContainerLow,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Loading / Error / Empty / Rooms & Quick Device Controls
            when {
                uiState.isLoading && uiState.devices.isEmpty() -> {
                    item(key = "loading_skeleton") {
                        SkeletonCardList(count = 3)
                    }
                }
                uiState.error != null && uiState.devices.isEmpty() -> {
                    item(key = "error_card") {
                        ErrorStateCard(
                            error = uiState.error!!,
                            canRetry = uiState.canRetry,
                            onRetry = { viewModel.loadDashboardDevices(silent = false) }
                        )
                    }
                }
                uiState.devices.isEmpty() -> {
                    item(key = "empty_devices") {
                        EmptyStateCard(
                            icon = Icons.Default.Sensors,
                            title = "Chưa có thiết bị nào trong nhà",
                            description = "Các thiết bị thông minh của ngôi nhà sẽ hiển thị tại đây ngay khi được kết nối.",
                            actionLabel = "Tải lại",
                            onAction = { viewModel.loadDashboardDevices(silent = false) }
                        )
                    }
                }
                else -> {
                    if (uiState.rooms.isNotEmpty()) {
                        item(key = "derived_rooms_section") {
                            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                                Text(
                                    text = "Phòng trong nhà (${uiState.rooms.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.onSurface
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                                ) {
                                    uiState.rooms.forEach { room ->
                                        QuickRoomCard(
                                            room = room,
                                            onClick = {
                                                if (room.roomId != null) {
                                                    onOpenDevicesForRoom(room.roomId)
                                                } else {
                                                    onOpenAllDevices()
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "devices_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (uiState.isHomeownerRole) {
                                    "Điều khiển nhanh theo thiết bị"
                                } else {
                                    "Trạng thái các thiết bị"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface
                            )
                            TextButton(
                                onClick = onOpenAllDevices,
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Text("Tất cả (${uiState.devices.size})")
                            }
                        }
                    }

                    items(
                        items = uiState.devices,
                        key = { it.id }
                    ) { device ->
                        val canCtrl = user?.canControlDevice(device.homeId) == true
                        DeviceSummaryCard(
                            device = device,
                            onClick = { onOpenDeviceDetail(device.id) },
                            canControl = canCtrl,
                            onQuickCommand = { cmd ->
                                viewModel.executeDeviceCommand(device, cmd)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeownerQuickScenesCard(
    devices: List< vn.edu.hust.smarthome.domain.model.SmartDevice>,
    automation: vn.edu.hust.smarthome.domain.model.HomeAutomationDraft,
    hasActiveAlarm: Boolean,
    onSelectSecurityMode: (String) -> Unit,
    onSilenceAlarm: () -> Unit,
    onSelectEnvironmentMode: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val hasSecurityDevices = devices.any { it.deviceType == DeviceType.SECURITY }
    val hasEnvironmentDevices = devices.any { it.deviceType == DeviceType.ENVIRONMENT }

    val currentSecMode = devices
        .firstOrNull { it.deviceType == DeviceType.SECURITY }
        ?.securityTelemetry?.securityMode
        ?: automation.securityMode
    val isAway = currentSecMode.equals("AWAY", ignoreCase = true)

    val currentEnvMode = devices
        .firstOrNull { it.deviceType == DeviceType.ENVIRONMENT }
        ?.environmentTelemetry?.mode
        ?: automation.envMode
    val isAuto = !currentEnvMode.equals("MANUAL", ignoreCase = true)

    Card(
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = scheme.primary
                )
                Text(
                    text = "Bảng chế độ nhanh của Chủ nhà",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
            }

            if (hasSecurityDevices) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Chế độ bảo vệ ngôi nhà",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                    ) {
                        FilterChip(
                            selected = !isAway,
                            onClick = { onSelectSecurityMode("HOME") },
                            label = { Text("Ở nhà") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = isAway,
                            onClick = { onSelectSecurityMode("AWAY") },
                            label = { Text("Vắng nhà") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        if (hasActiveAlarm) {
                            FilterChip(
                                selected = true,
                                onClick = onSilenceAlarm,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.NotificationsOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text("Tắt còi ngay") },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            )
                        }
                    }
                }
            }

            if (hasSecurityDevices && hasEnvironmentDevices) {
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            }

            if (hasEnvironmentDevices) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Vận hành đèn & quạt môi trường",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                    ) {
                        FilterChip(
                            selected = isAuto,
                            onClick = { onSelectEnvironmentMode("AUTO") },
                            label = { Text("Tự động theo cảm biến") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = !isAuto,
                            onClick = { onSelectEnvironmentMode("MANUAL") },
                            label = { Text("Điều khiển thủ công") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier,
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = SpacingTokens.sm, vertical = SpacingTokens.sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.tabularFigures(),
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickRoomCard(
    room: DerivedRoomSummary,
    onClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        onClick = onClick,
        modifier = Modifier.defaultMinSize(minWidth = 152.dp, minHeight = SpacingTokens.TouchMin),
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, scheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(SpacingTokens.sm),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MeetingRoom,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = room.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface
                )
            }
            Text(
                text = "${room.onlineDevices}/${room.totalDevices} đang hoạt động",
                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                color = scheme.onSurfaceVariant
            )
        }
    }
}
