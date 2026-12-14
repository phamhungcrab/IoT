package vn.edu.hust.smarthome.ui.screens.realtime

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.domain.model.DeviceControlCommand
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.RealtimeEventCategory
import vn.edu.hust.smarthome.domain.model.RealtimeFeedEvent
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.ui.components.ConnectionStatusBadge
import vn.edu.hust.smarthome.ui.components.EmptyStateCard
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.components.SkeletonCardList
import vn.edu.hust.smarthome.ui.components.TelemetrySessionChart
import vn.edu.hust.smarthome.ui.components.formatOperationMode
import vn.edu.hust.smarthome.ui.components.formatSecurityMode
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RealtimeScreen(
    viewModel: RealtimeViewModel,
    onOpenDeviceDetail: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val samples by viewModel.selectedSamples.collectAsStateWithLifecycle()
    val feedEvents by viewModel.feedEvents.collectAsStateWithLifecycle()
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

    val pulseTransition = rememberInfiniteTransition(label = "live_dot_pulse")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live_dot_alpha"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Dữ liệu trực tiếp",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .alpha(if (uiState.demoSimulationEnabled) dotAlpha else 0.7f)
                                    .clip(CircleShape)
                                    .background(
                                        if (uiState.demoSimulationEnabled) {
                                            semantic.online
                                        } else {
                                            semantic.offline
                                        }
                                    )
                            )
                            Text(
                                text = buildString {
                                    append(stringResource(R.string.ui_realtime_live_status))
                                    uiState.lastTickLabel?.let { append(" • $it") }
                                },
                                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.loadDevices(silent = false) },
                        modifier = Modifier.defaultMinSize(
                            minWidth = SpacingTokens.TouchMin,
                            minHeight = SpacingTokens.TouchMin
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Làm mới dữ liệu"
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
            // Honest Consumer Demo Simulation Switch Card
            item(key = "demo_simulation_switch") {
                Card(
                    shape = CornerTokens.Card,
                    colors = CardDefaults.cardColors(
                        containerColor = if (uiState.demoSimulationEnabled) {
                            scheme.primaryContainer.copy(alpha = 0.35f)
                        } else {
                            scheme.surfaceContainerLow
                        }
                    ),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (uiState.demoSimulationEnabled) {
                            scheme.primary
                        } else {
                            scheme.outlineVariant
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.ui_demo_mode_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.ui_demo_mode_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(SpacingTokens.sm))
                        Switch(
                            checked = uiState.demoSimulationEnabled,
                            onCheckedChange = viewModel::setDemoSimulation
                        )
                    }
                }
            }

            if (user != null && user.homes.isEmpty() && !user.isSystemAdmin) {
                item(key = "empty_home_realtime") {
                    EmptyStateCard(
                        icon = Icons.Default.Home,
                        title = stringResource(R.string.ui_dashboard_no_home_title),
                        description = "Tài khoản @${user.username} chưa được thêm vào ngôi nhà nào. Hãy nhờ Chủ nhà thêm bạn vào nhà để xem dữ liệu trực tiếp.",
                        supportingMetadata = "Mã tài khoản: #${user.id}"
                    )
                }
                return@LazyColumn
            }

            when {
                uiState.isLoading && uiState.devices.isEmpty() -> {
                    item(key = "realtime_loading") {
                        SkeletonCardList(count = 2)
                    }
                }
                uiState.error != null && uiState.devices.isEmpty() -> {
                    item(key = "realtime_error") {
                        ErrorStateCard(
                            error = uiState.error!!,
                            canRetry = uiState.canRetry,
                            onRetry = { viewModel.loadDevices(silent = false) }
                        )
                    }
                }
                uiState.devices.isEmpty() -> {
                    item(key = "realtime_empty_devices") {
                        EmptyStateCard(
                            icon = Icons.Default.Sensors,
                            title = "Chưa có thiết bị nào đang kết nối",
                            description = "Dữ liệu trực tiếp sẽ hiển thị ngay khi ngôi nhà có thiết bị thông minh.",
                            actionLabel = "Tải lại",
                            onAction = { viewModel.loadDevices(silent = false) }
                        )
                    }
                }
                else -> {
                    val selectedDevice = uiState.selectedDevice!!

                    // Device Selector Chips
                    item(key = "device_selector_chips") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                        ) {
                            uiState.devices.forEach { dev ->
                                val roomPart = dev.roomName?.takeIf { it.isNotBlank() }
                                val typePart = when (dev.deviceType) {
                                    DeviceType.ENVIRONMENT -> "Môi trường"
                                    DeviceType.SECURITY -> "An ninh"
                                    DeviceType.UNKNOWN -> dev.name
                                }
                                val chipLabel = if (roomPart != null) {
                                    "$roomPart • $typePart"
                                } else {
                                    dev.name
                                }
                                FilterChip(
                                    selected = selectedDevice.id == dev.id,
                                    onClick = { viewModel.selectDevice(dev.id) },
                                    label = { Text(chipLabel) },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                )
                            }
                        }
                    }

                    // Selected Device Live Metrics & Quick Controls Card
                    item(key = "selected_device_live_card") {
                        RealtimeSelectedDeviceCard(
                            device = selectedDevice,
                            canControl = uiState.canControlSelected,
                            onCommand = viewModel::executeCommand,
                            onOpenDetail = { onOpenDeviceDetail(selectedDevice.id) }
                        )
                    }

                    // Realtime Canvas Chart (shown for Environment or whenever numeric samples exist)
                    if (selectedDevice.deviceType == DeviceType.ENVIRONMENT ||
                        samples.any {
                            it.temperatureC != null || it.humidityPct != null || it.lightValue != null
                        }
                    ) {
                        item(key = "realtime_canvas_chart") {
                            val lightUnit = when {
                                selectedDevice.environmentTelemetry?.lightLux != null -> "lux"
                                selectedDevice.environmentTelemetry?.lightRaw != null -> "mức sáng"
                                else -> "lux"
                            }
                            TelemetrySessionChart(
                                samples = samples,
                                lightUnitHint = lightUnit
                            )
                        }
                    }

                    // Instant Activity Feed Header
                    item(key = "activity_feed_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = scheme.primary
                            )
                            Text(
                                text = "Nhật ký hoạt động tức thời",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface
                            )
                        }
                    }

                    if (feedEvents.isEmpty()) {
                        item(key = "activity_feed_empty") {
                            Card(
                                shape = CornerTokens.Card,
                                colors = CardDefaults.cardColors(
                                    containerColor = scheme.surfaceContainerLow
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Chưa có hoạt động mới trong phiên hiện tại. Hãy bật Mô phỏng trình diễn hoặc điều khiển thiết bị để xem luồng sự kiện trực tiếp.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.padding(SpacingTokens.md)
                                )
                            }
                        }
                    } else {
                        items(
                            items = feedEvents.take(20),
                            key = { it.id }
                        ) { event ->
                            RealtimeEventRowCard(event = event)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RealtimeSelectedDeviceCard(
    device: SmartDevice,
    canControl: Boolean,
    onCommand: (DeviceControlCommand) -> Unit,
    onOpenDetail: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val roomLabel = device.roomName?.takeIf { it.isNotBlank() } ?: "Chưa xếp phòng"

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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = roomLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                ConnectionStatusBadge(
                    status = device.connectionStatus,
                    isStale = device.isTelemetryStale
                )
            }

            when (device.deviceType) {
                DeviceType.ENVIRONMENT -> {
                    val env = device.environmentTelemetry
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        BigRealtimeMetricTile(
                            icon = Icons.Default.Thermostat,
                            label = "Nhiệt độ",
                            value = env?.temperatureC?.let {
                                String.format(Locale.US, "%.1f°C", it)
                            } ?: "--",
                            accent = semantic.chartTemp,
                            modifier = Modifier.weight(1f)
                        )
                        BigRealtimeMetricTile(
                            icon = Icons.Default.WaterDrop,
                            label = "Độ ẩm",
                            value = env?.humidityPct?.let {
                                String.format(Locale.US, "%.0f%%", it)
                            } ?: "--",
                            accent = semantic.chartHumidity,
                            modifier = Modifier.weight(1f)
                        )
                        val lightVal = when {
                            env?.lightLux != null -> String.format(Locale.US, "%.0f lux", env.lightLux)
                            env?.lightRaw != null -> "${env.lightRaw}"
                            else -> "--"
                        }
                        BigRealtimeMetricTile(
                            icon = Icons.Default.LightMode,
                            label = "Ánh sáng",
                            value = lightVal,
                            accent = semantic.chartLight,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val lampOn = env?.lampOn == true
                    val fanOn = env?.fanOn == true
                    val isAuto = env?.mode?.equals("AUTO", ignoreCase = true) != false

                    if (canControl) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                        ) {
                            FilterChip(
                                selected = lampOn,
                                onClick = { onCommand(DeviceControlCommand.SetLamp(!lampOn)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Lightbulb,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (lampOn) "Đèn: Đang bật" else "Đèn: Đang tắt") },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            )
                            FilterChip(
                                selected = fanOn,
                                onClick = { onCommand(DeviceControlCommand.SetFan(!fanOn)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Air,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (fanOn) "Quạt: Đang bật" else "Quạt: Đang tắt") },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            )
                            FilterChip(
                                selected = isAuto,
                                onClick = {
                                    onCommand(
                                        DeviceControlCommand.SetEnvironmentMode(
                                            if (isAuto) "MANUAL" else "AUTO"
                                        )
                                    )
                                },
                                label = { Text("Chế độ: ${if (isAuto) "Tự động" else "Thủ công"}") },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            )
                        }
                    } else {
                        Text(
                            text = "Đèn: ${if (lampOn) "Đang bật" else "Đang tắt"} • Quạt: ${if (fanOn) "Đang bật" else "Đang tắt"} • Chế độ: ${formatOperationMode(env?.mode)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
                DeviceType.SECURITY -> {
                    val sec = device.securityTelemetry
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        BigRealtimeMetricTile(
                            icon = Icons.Default.Shield,
                            label = "Chế độ bảo vệ",
                            value = formatSecurityMode(sec?.securityMode),
                            accent = scheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        BigRealtimeMetricTile(
                            icon = Icons.Default.MeetingRoom,
                            label = "Góc mở cửa",
                            value = sec?.servoAngle?.let { a ->
                                if (a <= 5) "Đóng (0°)" else "Mở $a°"
                            } ?: "--",
                            accent = scheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        BigRealtimeMetricTile(
                            icon = Icons.Default.Sensors,
                            label = "Chuyển động",
                            value = when (sec?.motionDetected) {
                                true -> "Có chuyển động"
                                false -> "Bình thường"
                                null -> "--"
                            },
                            accent = scheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        BigRealtimeMetricTile(
                            icon = Icons.Default.NotificationsActive,
                            label = "Còi báo động",
                            value = when (sec?.alarmOn) {
                                true -> "Đang báo động"
                                false -> "Tắt"
                                null -> "--"
                            },
                            accent = if (sec?.alarmOn == true) semantic.alert else semantic.online,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    val isAway = sec?.securityMode?.equals("AWAY", ignoreCase = true) == true
                    val doorOpen = (sec?.servoAngle ?: 0) > 5
                    val alarmOn = sec?.alarmOn == true

                    if (canControl) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                        ) {
                            FilterChip(
                                selected = isAway,
                                onClick = {
                                    onCommand(
                                        DeviceControlCommand.SetSecurityMode(if (isAway) "HOME" else "AWAY")
                                    )
                                },
                                label = { Text(if (isAway) "Chế độ: Vắng nhà" else "Chế độ: Ở nhà") },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            )
                            FilterChip(
                                selected = doorOpen,
                                onClick = {
                                    onCommand(DeviceControlCommand.SetDoorAngle(if (doorOpen) 0 else 90))
                                },
                                label = { Text(if (doorOpen) "Đóng cửa (0°)" else "Mở cửa (90°)") },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            )
                            FilterChip(
                                selected = alarmOn,
                                onClick = { onCommand(DeviceControlCommand.SetAlarm(!alarmOn)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (alarmOn) {
                                            Icons.Default.NotificationsOff
                                        } else {
                                            Icons.Default.NotificationsActive
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(if (alarmOn) "Tắt còi" else "Thử còi") },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            )
                        }
                    }
                }
                DeviceType.UNKNOWN -> {
                    Text(
                        text = "Thiết bị đang kết nối trực tiếp.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onOpenDetail,
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Mở bảng điều khiển chi tiết")
                }
            }
        }
    }
}

@Composable
private fun BigRealtimeMetricTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = CornerTokens.Input,
        color = scheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(SpacingTokens.sm),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.tabularFigures(),
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RealtimeEventRowCard(event: RealtimeFeedEvent) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors

    val (icon, tint) = when (event.category) {
        RealtimeEventCategory.CONTROL -> Icons.Default.Tune to scheme.primary
        RealtimeEventCategory.SECURITY -> Icons.Default.Shield to semantic.warning
        RealtimeEventCategory.TELEMETRY -> Icons.Default.Sensors to semantic.online
    }

    val timeLabel = remember(event.timestampEpochMs) {
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(event.timestampEpochMs))
    }
    val locationTitle = buildString {
        if (!event.roomName.isNullOrBlank()) {
            append(event.roomName)
            append(" • ")
        }
        append(event.deviceName)
    }

    Card(
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.65f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = event.message,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface
                )
                Text(
                    text = locationTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            Text(
                text = timeLabel,
                style = MaterialTheme.typography.labelMedium.tabularFigures(),
                color = scheme.onSurfaceVariant
            )
        }
    }
}
