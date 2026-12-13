package vn.edu.hust.smarthome.ui.screens.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.domain.model.DerivedRoomSummary
import vn.edu.hust.smarthome.ui.components.ConnectivityBanner
import vn.edu.hust.smarthome.ui.components.DeviceSummaryCard
import vn.edu.hust.smarthome.ui.components.EmptyStateCard
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.components.HomeRoleBadge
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
    onOpenAllDevices: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val user = uiState.user

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.ui_brand_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        val syncSub = buildString {
                            user?.let { append("Xin chào, ${it.fullName}") }
                            uiState.lastSyncedLabel?.let { append(" • Đồng bộ $it") }
                        }
                        if (syncSub.isNotBlank()) {
                            Text(
                                text = syncSub,
                                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                color = scheme.onSurfaceVariant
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
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
        ) {
            // Connectivity banner when offline/timeout while showing cached devices
            if ((uiState.error is AppError.Offline || uiState.error is AppError.Timeout) &&
                uiState.devices.isNotEmpty()
            ) {
                item(key = "offline_banner") {
                    ConnectivityBanner(
                        message = uiState.error!!.userMessage,
                        onRetry = { viewModel.loadDashboardDevices(silent = false) }
                    )
                }
            }

            // Empty Home Membership State for newly registered ROLE_USER (homes = [])
            if (user != null && user.homes.isEmpty() && !user.isSystemAdmin) {
                item(key = "no_home_assigned") {
                    EmptyStateCard(
                        icon = Icons.Default.Home,
                        title = stringResource(R.string.ui_dashboard_no_home_title),
                        description = stringResource(R.string.ui_dashboard_no_home_desc),
                        supportingMetadata = "User ID: ${user.id}  •  Username: @${user.username}",
                        actionLabel = if (uiState.isRefreshingProfile) {
                            "Đang làm mới hồ sơ…"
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

            // Home Switcher + 5s Auto-Refresh Controls
            if (user != null) {
                item(key = "home_switcher_bar") {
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
                                Text(
                                    text = "Nhà hiện tại",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = scheme.onSurface
                                )
                                FilterChip(
                                    selected = uiState.autoRefreshEnabled,
                                    onClick = { viewModel.toggleAutoRefresh(!uiState.autoRefreshEnabled) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Autorenew,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text(stringResource(R.string.ui_dashboard_auto_refresh_5s)) },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                )
                            }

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
                                        label = { Text("Tất cả Nhà (Admin)") },
                                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                    )
                                }
                                user.homes.forEach { membership ->
                                    FilterChip(
                                        selected = uiState.selectedHomeId == membership.homeId,
                                        onClick = { viewModel.selectHome(membership.homeId) },
                                        label = { Text("${membership.homeName} (#${membership.homeId})") },
                                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                    )
                                }
                            }

                            val activeHome = user.homes.find { it.homeId == uiState.selectedHomeId }
                            if (activeHome != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                                ) {
                                    Text(
                                        text = "Vai trò trong nhà:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant
                                    )
                                    HomeRoleBadge(role = activeHome.homeRole)
                                }
                            }
                        }
                    }
                }
            }

            // Active Security Alarm Banner
            if (uiState.kpi.activeAlarmCount > 0) {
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
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null
                            )
                            Text(
                                text = "CẢNH BÁO AN NINH: Đang có ${uiState.kpi.activeAlarmCount} nút an ninh kích hoạt còi báo động (alarm_on = true)!",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }

            // KPI Summary Cards
            item(key = "kpi_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        KpiStatCard(
                            title = "Trực tuyến (Online)",
                            value = "${uiState.kpi.onlineCount} / ${uiState.kpi.totalDevices}",
                            icon = Icons.Default.CheckCircle,
                            accentColor = semantic.online,
                            containerColor = semantic.onlineContainer.copy(alpha = 0.55f),
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "Ngoại tuyến (Offline)",
                            value = "${uiState.kpi.offlineCount}",
                            icon = Icons.Default.CloudOff,
                            accentColor = semantic.offline,
                            containerColor = scheme.surfaceContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        KpiStatCard(
                            title = "Môi trường (Node A)",
                            value = "${uiState.kpi.environmentCount}",
                            icon = Icons.Default.Thermostat,
                            accentColor = scheme.primary,
                            containerColor = scheme.surfaceContainerLow,
                            modifier = Modifier.weight(1f)
                        )
                        KpiStatCard(
                            title = "An ninh (Node B)",
                            value = "${uiState.kpi.securityCount}",
                            icon = Icons.Default.Shield,
                            accentColor = scheme.tertiary,
                            containerColor = scheme.surfaceContainerLow,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Loading / Error / Empty / Rooms & Devices Content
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
                            title = "Chưa có thiết bị nào trong Nhà này",
                            description = "Chuyển sang tab Thiết bị để thêm thiết bị mới (nếu có quyền OWNER/ADMIN) hoặc kiểm tra bộ lọc Nhà.",
                            actionLabel = "Mở danh sách Thiết bị",
                            onAction = onOpenAllDevices
                        )
                    }
                }
                else -> {
                    if (uiState.rooms.isNotEmpty()) {
                        item(key = "derived_rooms_section") {
                            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                                Text(
                                    text = "Khu vực / Phòng (${uiState.rooms.size})",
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
                                text = "Thiết bị đang giám sát (${uiState.devices.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface
                            )
                            TextButton(
                                onClick = onOpenAllDevices,
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Text("Xem tất cả")
                            }
                        }
                    }

                    items(
                        items = uiState.devices,
                        key = { it.id }
                    ) { device ->
                        DeviceSummaryCard(
                            device = device,
                            onClick = { onOpenDeviceDetail(device.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiStatCard(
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
            modifier = Modifier.padding(SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.tabularFigures(),
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface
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
                text = "${room.onlineDevices}/${room.totalDevices} thiết bị Online",
                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                color = scheme.onSurfaceVariant
            )
        }
    }
}
