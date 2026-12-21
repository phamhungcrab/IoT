package vn.edu.hust.smarthome.ui.screens.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import vn.edu.hust.smarthome.domain.model.JoinRequestStatus
import vn.edu.hust.smarthome.ui.components.ConnectivityBanner
import vn.edu.hust.smarthome.ui.components.DeviceSummaryCard
import vn.edu.hust.smarthome.ui.components.EmptyStateCard
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.components.JoinRequestStatusBadge
import vn.edu.hust.smarthome.ui.components.LiveSecurityAlertRow
import vn.edu.hust.smarthome.ui.components.RealtimeStatusBadge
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
    onOpenJoinHome: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val snackbarHostState = remember { SnackbarHostState() }
    val user = uiState.user
    val lifecycleOwner = LocalLifecycleOwner.current
    var roomsSectionExpanded by rememberSaveable(uiState.selectedHomeId) { mutableStateOf(true) }
    var showAllRooms by rememberSaveable(uiState.selectedHomeId) { mutableStateOf(false) }
    var devicesSectionExpanded by rememberSaveable(uiState.selectedHomeId) { mutableStateOf(true) }
    var showAllDevices by rememberSaveable(uiState.selectedHomeId) { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onScreenResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            try {
                snackbarHostState.showSnackbar(msg)
            } finally {
                viewModel.consumeSnackbar(msg)
            }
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
                        enabled = !uiState.isRefreshingProfile,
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
        val isPullRefreshing = uiState.isRefreshingProfile ||
            (uiState.isLoading && uiState.devices.isNotEmpty())
        PullToRefreshBox(
            isRefreshing = isPullRefreshing,
            onRefresh = viewModel::refreshProfileAndDevices,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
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
                    Card(
                        shape = CornerTokens.Card,
                        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
                        border = BorderStroke(1.dp, scheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(SpacingTokens.lg),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Home,
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = stringResource(R.string.ui_dashboard_no_home_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = scheme.onSurface
                                )
                            }
                            Text(
                                text = "Tài khoản @${user.username} chưa tham gia nhà nào. Hãy nhập mã mời từ Chủ nhà để gửi yêu cầu tham gia.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant
                            )

                            if (uiState.pendingMyJoinRequests.isNotEmpty()) {
                                val pendingNames = uiState.pendingMyJoinRequests
                                    .joinToString(", ") { it.homeName }
                                Surface(
                                    shape = CornerTokens.Input,
                                    color = semantic.warningContainer,
                                    contentColor = semantic.onWarningContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(SpacingTokens.sm),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        JoinRequestStatusBadge(status = JoinRequestStatus.PENDING)
                                        Text(
                                            text = "Đang chờ Chủ nhà duyệt yêu cầu tham gia: $pendingNames",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = onOpenJoinHome,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GroupAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                Text("Tham gia nhà bằng mã mời")
                            }

                            OutlinedButton(
                                onClick = viewModel::refreshProfileAndDevices,
                                enabled = !uiState.isRefreshingProfile,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                Text(
                                    if (uiState.isRefreshingProfile) {
                                        "Đang tải lại…"
                                    } else {
                                        stringResource(R.string.ui_dashboard_refresh_profile)
                                    }
                                )
                            }
                        }
                    }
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

            // Home Header Card (Active Home + strictly 2-role badge: Chủ nhà vs Thành viên)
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
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs),
                                    modifier = Modifier.weight(1f)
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
                                    RealtimeStatusBadge(
                                        state = uiState.wsConnectionState,
                                        autoRefreshEnabled = uiState.autoRefreshEnabled
                                    )
                                }

                                FilterChip(
                                    selected = uiState.autoRefreshEnabled,
                                    onClick = {
                                        viewModel.toggleAutoRefresh(!uiState.autoRefreshEnabled)
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (uiState.autoRefreshEnabled) {
                                                Icons.Default.Autorenew
                                            } else {
                                                Icons.Default.Pause
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            if (uiState.autoRefreshEnabled) {
                                                "Đồng bộ: Bật"
                                            } else {
                                                "Đồng bộ: Tắt"
                                            }
                                        )
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                )
                            }

                            val homesList = uiState.availableHomes.distinctBy { it.homeId }
                            if (homesList.size > 1 || (user.isSystemAdmin && homesList.isNotEmpty())) {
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
                                            label = { Text("Tất cả nhà") },
                                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                        )
                                    }
                                    homesList.forEach { membership ->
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

            // Active Security Alarm Banner (from authentic server telemetry)
            if (uiState.summary.activeAlarmCount > 0) {
                item(key = "active_alarm_banner") {
                    val alarmingDevices = uiState.devices.filter { it.securityTelemetry?.alarmOn == true }
                    Surface(
                        onClick = {
                            val single = alarmingDevices.singleOrNull()
                            if (single != null) {
                                onOpenDeviceDetail(single.id)
                            } else {
                                onOpenAllDevices()
                            }
                        },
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
                                text = "Cảnh báo an ninh: Đang có báo động tại ${uiState.summary.activeAlarmCount} thiết bị",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }

            // Live Security Alerts Stream (session-scoped)
            if (uiState.liveAlerts.isNotEmpty()) {
                item(key = "live_ws_alerts_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Cảnh báo trực tiếp (${uiState.liveAlerts.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface
                        )
                        TextButton(
                            onClick = viewModel::clearAllAlerts,
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Text("Xóa tất cả")
                        }
                    }
                }
                items(
                    items = uiState.liveAlerts.distinctBy { it.localId },
                    key = { "ws_alert_${it.localId}" }
                ) { alert ->
                    LiveSecurityAlertRow(
                        alert = alert,
                        onDismiss = { viewModel.dismissAlert(alert.localId) },
                        onClick = alert.deviceId?.let { devId -> { onOpenDeviceDetail(devId) } }
                    )
                }
            }

            // Tổng quan trạng thái hệ thống (4 thẻ thống kê thực từ máy chủ)
            item(key = "live_metrics_summary") {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    Text(
                        text = "Trạng thái hệ thống",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        LiveStatCard(
                            title = "Trực tuyến",
                            value = "${uiState.summary.onlineCount} / ${uiState.summary.totalDevices}",
                            icon = Icons.Default.CheckCircle,
                            accentColor = semantic.online,
                            containerColor = semantic.onlineContainer.copy(alpha = 0.55f),
                            modifier = Modifier.weight(1f)
                        )
                        LiveStatCard(
                            title = "Ngoại tuyến",
                            value = "${uiState.summary.offlineCount}",
                            icon = Icons.Default.CloudOff,
                            accentColor = semantic.offline,
                            containerColor = scheme.surfaceContainerLow,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        LiveStatCard(
                            title = "Môi trường",
                            value = "${uiState.summary.environmentCount}",
                            icon = Icons.Default.Thermostat,
                            accentColor = semantic.chartTemp,
                            containerColor = scheme.surfaceContainerLow,
                            modifier = Modifier.weight(1f)
                        )
                        LiveStatCard(
                            title = "An ninh",
                            value = "${uiState.summary.securityCount}",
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
                }
            }

            if (uiState.rooms.isNotEmpty()) {
                item(key = "derived_rooms_section") {
                    CollapsibleRoomsListCard(
                        rooms = uiState.rooms,
                        isExpanded = roomsSectionExpanded,
                        showAll = showAllRooms,
                        onToggleExpanded = { roomsSectionExpanded = !roomsSectionExpanded },
                        onToggleShowAll = { showAllRooms = !showAllRooms },
                        onRoomClick = { room ->
                            if (room.roomId != null) {
                                onOpenDevicesForRoom(room.roomId)
                            } else {
                                onOpenAllDevices()
                            }
                        }
                    )
                }
            }

            // Loading / Error / Empty / Device Status Cards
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
                            description = "Các thiết bị trong nhà sẽ hiển thị tại đây ngay khi được thêm và kết nối.",
                            actionLabel = "Tải lại",
                            onAction = { viewModel.loadDashboardDevices(silent = false) }
                        )
                    }
                }
                else -> {
                    val uniqueDevices = uiState.devices.distinctBy { it.id }
                    item(key = "devices_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { devicesSectionExpanded = !devicesSectionExpanded }
                                    .defaultMinSize(minHeight = SpacingTokens.TouchMin),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                            ) {
                                Text(
                                    text = "Thiết bị trong nhà (${uniqueDevices.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = if (devicesSectionExpanded) {
                                        Icons.Default.ExpandLess
                                    } else {
                                        Icons.Default.ExpandMore
                                    },
                                    contentDescription = if (devicesSectionExpanded) {
                                        "Thu gọn danh sách thiết bị"
                                    } else {
                                        "Mở rộng danh sách thiết bị"
                                    },
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            TextButton(
                                onClick = onOpenAllDevices,
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Text("Xem tất cả")
                            }
                        }
                    }

                    if (devicesSectionExpanded) {
                        val visibleDevices = if (showAllDevices || uniqueDevices.size <= DASHBOARD_MAX_PREVIEW_DEVICES) {
                            uniqueDevices
                        } else {
                            uniqueDevices.take(DASHBOARD_MAX_PREVIEW_DEVICES)
                        }
                        items(
                            items = visibleDevices,
                            key = { "dash_device_${it.id}" }
                        ) { device ->
                            DeviceSummaryCard(
                                device = device,
                                onClick = { onOpenDeviceDetail(device.id) }
                            )
                        }
                        if (uniqueDevices.size > DASHBOARD_MAX_PREVIEW_DEVICES) {
                            val hiddenCount = uniqueDevices.size - DASHBOARD_MAX_PREVIEW_DEVICES
                            item(key = "dash_devices_toggle_more") {
                                OutlinedButton(
                                    onClick = { showAllDevices = !showAllDevices },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                ) {
                                    Icon(
                                        imageVector = if (showAllDevices) {
                                            Icons.Default.ExpandLess
                                        } else {
                                            Icons.Default.ExpandMore
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        if (showAllDevices) {
                                            "Thu gọn"
                                        } else {
                                            "Xem thêm ($hiddenCount thiết bị)"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

private const val DASHBOARD_MAX_PREVIEW_ROOMS = 4
private const val DASHBOARD_MAX_PREVIEW_DEVICES = 5

@Composable
private fun CollapsibleRoomsListCard(
    rooms: List<DerivedRoomSummary>,
    isExpanded: Boolean,
    showAll: Boolean,
    onToggleExpanded: () -> Unit,
    onToggleShowAll: () -> Unit,
    onRoomClick: (DerivedRoomSummary) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val orderedRooms = remember(rooms) {
        rooms.sortedWith(
            compareByDescending<DerivedRoomSummary> { it.totalDevices > 0 }
                .thenBy { it.roomId == null }
                .thenBy { it.displayName.lowercase() }
        )
    }
    val visibleRooms = if (showAll || orderedRooms.size <= DASHBOARD_MAX_PREVIEW_ROOMS) {
        orderedRooms
    } else {
        orderedRooms.take(DASHBOARD_MAX_PREVIEW_ROOMS)
    }

    Card(
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpanded)
                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    Icon(
                        imageVector = Icons.Default.MeetingRoom,
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Phòng trong nhà (${orderedRooms.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isExpanded) "Thu gọn" else "Mở rộng",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.primary
                    )
                    Icon(
                        imageVector = if (isExpanded) {
                            Icons.Default.ExpandLess
                        } else {
                            Icons.Default.ExpandMore
                        },
                        contentDescription = null,
                        tint = scheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                    visibleRooms.forEachIndexed { index, room ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRoomClick(room) }
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                            ) {
                                Text(
                                    text = "Phòng:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant
                                )
                                Text(
                                    text = room.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(SpacingTokens.xs))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${room.onlineDevices}/${room.totalDevices} trực tuyến",
                                    style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                    color = if (room.onlineDevices > 0) {
                                        semantic.online
                                    } else {
                                        scheme.onSurfaceVariant
                                    }
                                )
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = scheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (index < visibleRooms.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = SpacingTokens.md),
                                color = scheme.outlineVariant.copy(alpha = 0.45f)
                            )
                        }
                    }

                    if (orderedRooms.size > DASHBOARD_MAX_PREVIEW_ROOMS) {
                        val hiddenCount = orderedRooms.size - DASHBOARD_MAX_PREVIEW_ROOMS
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                        TextButton(
                            onClick = onToggleShowAll,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Icon(
                                imageVector = if (showAll) {
                                    Icons.Default.ExpandLess
                                } else {
                                    Icons.Default.ExpandMore
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                if (showAll) {
                                    "Thu gọn danh sách"
                                } else {
                                    "Xem thêm ($hiddenCount phòng)"
                                }
                            )
                        }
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
