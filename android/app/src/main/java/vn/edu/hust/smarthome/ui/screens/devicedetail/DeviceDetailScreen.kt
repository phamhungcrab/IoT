package vn.edu.hust.smarthome.ui.screens.devicedetail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlin.math.roundToInt
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DeviceControlCommand
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.EnvironmentTelemetry
import vn.edu.hust.smarthome.domain.model.HomeAutomationDraft
import vn.edu.hust.smarthome.domain.model.SecurityTelemetry
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.ui.components.ConnectionStatusBadge
import vn.edu.hust.smarthome.ui.components.DeviceTypeBadge
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.components.SemanticPillBadge
import vn.edu.hust.smarthome.ui.components.SensorHealthBadge
import vn.edu.hust.smarthome.ui.components.SkeletonCardList
import vn.edu.hust.smarthome.ui.components.TelemetrySessionChart
import vn.edu.hust.smarthome.ui.components.formatDateOnly
import vn.edu.hust.smarthome.ui.components.formatDateTimeFriendly
import vn.edu.hust.smarthome.ui.components.formatOperationMode
import vn.edu.hust.smarthome.ui.components.formatSecurityEvent
import vn.edu.hust.smarthome.ui.components.formatSecurityMode
import vn.edu.hust.smarthome.ui.components.formatTriggerSource
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeviceDetailScreen(
    viewModel: DeviceDetailViewModel,
    onNavigateBack: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val sessionSamples by viewModel.sessionSamples.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val snackbarHostState = remember { SnackbarHostState() }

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
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.defaultMinSize(
                            minWidth = SpacingTokens.TouchMin,
                            minHeight = SpacingTokens.TouchMin
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = uiState.device?.name ?: "Chi tiết & Điều khiển",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val roomSubtitle = uiState.device?.roomName?.takeIf { it.isNotBlank() }
                            ?: "Chưa xếp phòng"
                        Text(
                            text = roomSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.refreshDeviceDetail(silent = false) },
                        modifier = Modifier.defaultMinSize(
                            minWidth = SpacingTokens.TouchMin,
                            minHeight = SpacingTokens.TouchMin
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Tải lại thông tin thiết bị"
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
            when {
                uiState.isLoading && uiState.device == null -> {
                    item(key = "detail_loading") {
                        SkeletonCardList(count = 3)
                    }
                }
                uiState.error != null && uiState.device == null -> {
                    item(key = "detail_error") {
                        ErrorStateCard(
                            error = uiState.error!!,
                            canRetry = uiState.canRetry,
                            onRetry = { viewModel.refreshDeviceDetail(silent = false) }
                        )
                    }
                }
                uiState.device != null -> {
                    val device = uiState.device!!

                    if (uiState.error != null) {
                        item(key = "refresh_error") {
                            ErrorStateCard(
                                error = uiState.error!!,
                                canRetry = uiState.canRetry,
                                onRetry = { viewModel.refreshDeviceDetail(silent = false) }
                            )
                        }
                    }

                    // Demo Simulation Pill / Toggle Bar
                    item(key = "demo_simulation_pill") {
                        Surface(
                            shape = CornerTokens.Card,
                            color = if (uiState.demoSimulationEnabled) {
                                scheme.primaryContainer.copy(alpha = 0.4f)
                            } else {
                                scheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (uiState.demoSimulationEnabled) {
                                    scheme.primary
                                } else {
                                    scheme.outlineVariant
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        horizontal = SpacingTokens.md,
                                        vertical = SpacingTokens.xs
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (uiState.demoSimulationEnabled) {
                                        stringResource(R.string.ui_demo_detail_pill)
                                    } else {
                                        "Bật chế độ trình diễn trực tiếp"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                Switch(
                                    checked = uiState.demoSimulationEnabled,
                                    onCheckedChange = viewModel::setDemoSimulation
                                )
                            }
                        }
                    }

                    // Top Status Pills Row
                    item(key = "status_pills") {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                        ) {
                            ConnectionStatusBadge(
                                status = device.connectionStatus,
                                isStale = device.isTelemetryStale
                            )
                            DeviceTypeBadge(deviceType = device.deviceType)
                            SemanticPillBadge(
                                label = device.roomName?.takeIf { it.isNotBlank() } ?: "Chưa xếp phòng",
                                icon = Icons.Default.MeetingRoom,
                                containerColor = scheme.surfaceContainerHigh,
                                contentColor = scheme.onSurfaceVariant
                            )
                        }
                    }

                    // Natural Consumer Offline Banner (only when not online)
                    if (device.connectionStatus == ConnectionStatus.OFFLINE) {
                        item(key = "offline_banner") {
                            Surface(
                                shape = CornerTokens.Card,
                                color = semantic.offlineContainer,
                                contentColor = semantic.onOfflineContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(SpacingTokens.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.ui_device_offline_banner),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    // Bảng điều khiển Chủ nhà (or Thành viên read-only notice)
                    item(key = "homeowner_control_console") {
                        HomeownerDeviceControlCard(
                            device = device,
                            canControl = uiState.canControl,
                            automationState = uiState.automationState,
                            onCommand = viewModel::executeControlCommand
                        )
                    }

                    // Live Telemetry & Chart Cards
                    when (device.deviceType) {
                        DeviceType.ENVIRONMENT -> {
                            item(key = "environment_room_card") {
                                RoomEnvironmentCard(
                                    telemetry = device.environmentTelemetry
                                )
                            }
                            item(key = "environment_canvas_chart") {
                                val lightUnit = when {
                                    device.environmentTelemetry?.lightLux != null -> "lux"
                                    device.environmentTelemetry?.lightRaw != null -> "mức sáng"
                                    device.attributes.lightSensor?.contains("LDR", ignoreCase = true) == true -> "mức sáng"
                                    else -> "lux"
                                }
                                TelemetrySessionChart(
                                    samples = sessionSamples,
                                    lightUnitHint = lightUnit
                                )
                            }
                        }
                        DeviceType.SECURITY -> {
                            item(key = "security_entrance_card") {
                                SecurityEntranceCard(
                                    telemetry = device.securityTelemetry
                                )
                            }
                            if (sessionSamples.any {
                                    it.temperatureC != null || it.humidityPct != null || it.lightValue != null
                                }
                            ) {
                                item(key = "generic_canvas_chart") {
                                    TelemetrySessionChart(samples = sessionSamples)
                                }
                            }
                        }
                        DeviceType.UNKNOWN -> {
                            if (sessionSamples.isNotEmpty()) {
                                item(key = "unknown_canvas_chart") {
                                    TelemetrySessionChart(samples = sessionSamples)
                                }
                            }
                        }
                    }

                    // Simple Consumer Rename & Room Move Card (Chủ nhà only, zero ThingsBoard fields)
                    if (uiState.canControl) {
                        item(key = "device_rename_move_card") {
                            Card(
                                shape = CornerTokens.Card,
                                colors = CardDefaults.cardColors(
                                    containerColor = scheme.surfaceContainerLowest
                                ),
                                border = BorderStroke(1.dp, scheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(SpacingTokens.md),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                                ) {
                                    Text(
                                        text = "Sắp xếp thiết bị",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = scheme.onSurface
                                    )
                                    FilledTonalButton(
                                        onClick = viewModel::openRenameAndMoveDialog,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                        Text("Đổi tên & Chuyển phòng")
                                    }
                                }
                            }
                        }
                    }

                    // Neat Bottom Detail Info Card
                    item(key = "device_info_card") {
                        DeviceDetailInfoCard(device = device)
                    }
                }
            }
        }
    }

    if (uiState.renameMoveDialog.isOpen) {
        RenameAndMoveDeviceDialog(
            dialog = uiState.renameMoveDialog,
            currentRoomLabel = uiState.device?.roomName?.takeIf { it.isNotBlank() }
                ?: "Chưa xếp phòng",
            onUpdateName = viewModel::updateRenameText,
            onUpdateRoomText = viewModel::updateRoomText,
            onToggleUnassigned = viewModel::toggleUnassignedRoom,
            onSave = viewModel::submitRenameAndMove,
            onDismiss = viewModel::closeRenameAndMoveDialog
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeownerDeviceControlCard(
    device: SmartDevice,
    canControl: Boolean,
    automationState: HomeAutomationDraft,
    onCommand: (DeviceControlCommand) -> Unit
) {
    val scheme = MaterialTheme.colorScheme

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
                    imageVector = if (canControl) Icons.Default.Tune else Icons.Default.Lock,
                    contentDescription = null,
                    tint = scheme.primary
                )
                Text(
                    text = "Bảng điều khiển Chủ nhà",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
            }

            if (!canControl) {
                Surface(
                    shape = CornerTokens.Input,
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.ui_member_readonly_notice),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(SpacingTokens.sm)
                    )
                }
                return@Column
            }

            when (device.deviceType) {
                DeviceType.ENVIRONMENT -> {
                    val env = device.environmentTelemetry
                    val isAuto = env?.mode?.equals("AUTO", ignoreCase = true) != false
                    val lampOn = env?.lampOn == true
                    val fanOn = env?.fanOn == true

                    var tempHighDraft by rememberSaveable(automationState.tempHighC) {
                        mutableFloatStateOf(automationState.tempHighC.toFloat().coerceIn(28f, 35f))
                    }
                    var lightLowDraft by rememberSaveable(automationState.lightLowLux) {
                        mutableFloatStateOf(automationState.lightLowLux.toFloat().coerceIn(50f, 300f))
                    }

                    Text(
                        text = "Chế độ vận hành",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        FilterChip(
                            selected = isAuto,
                            onClick = {
                                onCommand(DeviceControlCommand.SetEnvironmentMode("AUTO"))
                            },
                            label = { Text("Tự động") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = !isAuto,
                            onClick = {
                                onCommand(DeviceControlCommand.SetEnvironmentMode("MANUAL"))
                            },
                            label = { Text("Thủ công") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                    }

                    TactileSwitchControlRow(
                        icon = Icons.Default.Lightbulb,
                        title = "Đèn chiếu sáng",
                        subtitle = if (lampOn) "Đang bật" else "Đang tắt",
                        checked = lampOn,
                        onCheckedChange = { enabled ->
                            onCommand(DeviceControlCommand.SetLamp(enabled))
                        }
                    )

                    TactileSwitchControlRow(
                        icon = Icons.Default.Air,
                        title = "Quạt thông gió",
                        subtitle = if (fanOn) "Đang bật" else "Đang tắt",
                        checked = fanOn,
                        onCheckedChange = { enabled ->
                            onCommand(DeviceControlCommand.SetFan(enabled))
                        }
                    )

                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

                    Text(
                        text = "Ngưỡng tự động",
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Bật quạt khi nhiệt độ > ${tempHighDraft.roundToInt()}°C",
                            style = MaterialTheme.typography.bodyMedium.tabularFigures(),
                            color = scheme.onSurface
                        )
                        Slider(
                            value = tempHighDraft,
                            onValueChange = { tempHighDraft = it },
                            valueRange = 28f..35f,
                            steps = 6
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Bật đèn khi ánh sáng < ${lightLowDraft.roundToInt()} lux",
                            style = MaterialTheme.typography.bodyMedium.tabularFigures(),
                            color = scheme.onSurface
                        )
                        Slider(
                            value = lightLowDraft,
                            onValueChange = { lightLowDraft = it },
                            valueRange = 50f..300f,
                            steps = 9
                        )
                    }

                    FilledTonalButton(
                        onClick = {
                            onCommand(
                                DeviceControlCommand.SetEnvironmentThresholds(
                                    tempHighC = tempHighDraft.roundToInt().toDouble(),
                                    lightLowLux = lightLowDraft.roundToInt().toDouble()
                                )
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Text("Áp dụng ngưỡng")
                    }
                }

                DeviceType.SECURITY -> {
                    val sec = device.securityTelemetry
                    val isAway = sec?.securityMode?.equals("AWAY", ignoreCase = true) == true
                    val currentAngle = (sec?.servoAngle ?: 0).coerceIn(0, 180)
                    val alarmOn = sec?.alarmOn == true

                    var doorAngleDraft by remember(currentAngle) {
                        mutableFloatStateOf(currentAngle.toFloat())
                    }

                    Text(
                        text = "Chế độ bảo vệ",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        FilterChip(
                            selected = !isAway,
                            onClick = {
                                onCommand(DeviceControlCommand.SetSecurityMode("HOME"))
                            },
                            label = { Text("Ở nhà") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = isAway,
                            onClick = {
                                onCommand(DeviceControlCommand.SetSecurityMode("AWAY"))
                            },
                            label = { Text("Vắng nhà") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                    }

                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

                    Text(
                        text = "Điều khiển cửa ra vào",
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                    ) {
                        FilterChip(
                            selected = currentAngle <= 5,
                            onClick = {
                                doorAngleDraft = 0f
                                onCommand(DeviceControlCommand.SetDoorAngle(0))
                            },
                            label = { Text("Đóng cửa 0°") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = currentAngle in 40..50,
                            onClick = {
                                doorAngleDraft = 45f
                                onCommand(DeviceControlCommand.SetDoorAngle(45))
                            },
                            label = { Text("Mở hé 45°") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = currentAngle in 85..95,
                            onClick = {
                                doorAngleDraft = 90f
                                onCommand(DeviceControlCommand.SetDoorAngle(90))
                            },
                            label = { Text("Mở rộng 90°") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Góc mở tùy chỉnh: ${doorAngleDraft.roundToInt()}°",
                            style = MaterialTheme.typography.bodyMedium.tabularFigures(),
                            color = scheme.onSurface
                        )
                        Slider(
                            value = doorAngleDraft,
                            onValueChange = { doorAngleDraft = it },
                            onValueChangeFinished = {
                                onCommand(
                                    DeviceControlCommand.SetDoorAngle(doorAngleDraft.roundToInt())
                                )
                            },
                            valueRange = 0f..180f
                        )
                    }

                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

                    Text(
                        text = "Còi cảnh báo",
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        Button(
                            onClick = { onCommand(DeviceControlCommand.SetAlarm(false)) },
                            enabled = alarmOn,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = scheme.error,
                                contentColor = scheme.onError
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tắt còi")
                        }
                        OutlinedButton(
                            onClick = { onCommand(DeviceControlCommand.SetAlarm(!alarmOn)) },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (alarmOn) "Đang thử còi" else "Kiểm tra còi")
                        }
                    }
                }

                DeviceType.UNKNOWN -> {
                    Text(
                        text = "Thiết bị chưa khai báo nhóm điều khiển.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TactileSwitchControlRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CornerTokens.Input,
        color = if (checked) {
            scheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            scheme.surfaceContainerLow
        },
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) scheme.primary else scheme.onSurfaceVariant
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoomEnvironmentCard(telemetry: EnvironmentTelemetry?) {
    val scheme = MaterialTheme.colorScheme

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
                Text(
                    text = "Số liệu môi trường trực tiếp",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (telemetry != null) {
                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                    SensorHealthBadge(health = telemetry.sensorHealth)
                }
            }

            DetailMetricRow(
                icon = Icons.Default.Thermostat,
                title = "Nhiệt độ",
                value = telemetry?.temperatureC?.let {
                    String.format(Locale.US, "%.1f °C", it)
                } ?: "--",
                subtitle = if (telemetry?.temperatureC == null) "Chưa có dữ liệu" else null
            )

            DetailMetricRow(
                icon = Icons.Default.WaterDrop,
                title = "Độ ẩm",
                value = telemetry?.humidityPct?.let {
                    String.format(Locale.US, "%.1f %%", it)
                } ?: "--",
                subtitle = if (telemetry?.humidityPct == null) "Chưa có dữ liệu" else null
            )

            val lightVal = when {
                telemetry?.lightLux != null -> String.format(Locale.US, "%.0f lux", telemetry.lightLux)
                telemetry?.lightRaw != null -> "${telemetry.lightRaw} mức sáng"
                else -> "--"
            }
            val lightMissing = telemetry?.lightLux == null && telemetry?.lightRaw == null
            DetailMetricRow(
                icon = Icons.Default.LightMode,
                title = "Ánh sáng",
                value = lightVal,
                subtitle = if (lightMissing) "Chưa có dữ liệu" else null
            )

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                StatusInfoTile(
                    label = "Đèn chiếu sáng",
                    stateText = when (telemetry?.lampOn) {
                        true -> "Đang bật"
                        false -> "Đang tắt"
                        null -> "--"
                    }
                )
                StatusInfoTile(
                    label = "Quạt thông gió",
                    stateText = when (telemetry?.fanOn) {
                        true -> "Đang bật"
                        false -> "Đang tắt"
                        null -> "--"
                    }
                )
                StatusInfoTile(
                    label = "Chế độ hoạt động",
                    stateText = formatOperationMode(telemetry?.mode)
                )
            }
        }
    }
}

@Composable
private fun SecurityEntranceCard(telemetry: SecurityTelemetry?) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val isAlarmActive = telemetry?.alarmOn == true

    Card(
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(
            width = 1.dp,
            color = if (isAlarmActive) semantic.alert else scheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
        ) {
            Text(
                text = "Trạng thái an ninh & cửa ra vào",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface
            )

            DetailMetricRow(
                icon = Icons.Default.Shield,
                title = "Chế độ bảo vệ",
                value = formatSecurityMode(telemetry?.securityMode),
                subtitle = if (telemetry?.securityMode.isNullOrBlank()) "Chưa có dữ liệu" else null
            )

            DetailMetricRow(
                icon = Icons.Default.Sensors,
                title = "Phát hiện chuyển động",
                value = when (telemetry?.motionDetected) {
                    true -> "Có chuyển động"
                    false -> "Bình thường"
                    null -> "--"
                },
                subtitle = if (telemetry?.motionDetected == null) "Chưa có dữ liệu" else null,
                isAlert = telemetry?.motionDetected == true &&
                    telemetry.securityMode?.equals("AWAY", ignoreCase = true) == true
            )

            DetailMetricRow(
                icon = Icons.Default.NotificationsActive,
                title = "Còi báo động",
                value = when (telemetry?.alarmOn) {
                    true -> "Đang báo động"
                    false -> "Tắt"
                    null -> "--"
                },
                subtitle = if (telemetry?.alarmOn == null) "Chưa có dữ liệu" else null,
                isAlert = isAlarmActive
            )

            DetailMetricRow(
                icon = Icons.Default.MeetingRoom,
                title = "Trạng thái cửa",
                value = telemetry?.servoAngle?.let { angle ->
                    if (angle <= 5) "Đang đóng (0°)" else "Góc mở $angle°"
                } ?: "--",
                subtitle = if (telemetry?.servoAngle == null) "Chưa có dữ liệu" else null
            )

            if (!telemetry?.eventType.isNullOrBlank() || !telemetry?.triggerSource.isNullOrBlank()) {
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                if (!telemetry?.eventType.isNullOrBlank()) {
                    KeyValueRow("Hoạt động gần nhất", formatSecurityEvent(telemetry?.eventType))
                }
                if (!telemetry?.triggerSource.isNullOrBlank()) {
                    KeyValueRow("Nguồn kích hoạt", formatTriggerSource(telemetry?.triggerSource))
                }
            }
        }
    }
}

@Composable
private fun DetailMetricRow(
    icon: ImageVector,
    title: String,
    value: String,
    subtitle: String? = null,
    isAlert: Boolean = false
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val container = if (isAlert) semantic.alertContainer else scheme.surfaceContainerLow
    val valueColor = if (isAlert) {
        semantic.onAlertContainer
    } else if (value == "--") {
        scheme.onSurfaceVariant
    } else {
        scheme.onSurface
    }

    Surface(
        shape = CornerTokens.Input,
        color = container,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SpacingTokens.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(SpacingTokens.xs))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.tabularFigures(),
                fontWeight = FontWeight.Bold,
                color = valueColor
            )
        }
    }
}

@Composable
private fun StatusInfoTile(
    label: String,
    stateText: String
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CornerTokens.Input,
        color = scheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier.padding(horizontal = SpacingTokens.sm, vertical = SpacingTokens.xs)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant
            )
            Text(
                text = stateText,
                style = MaterialTheme.typography.labelLarge.tabularFigures(),
                color = if (stateText == "--") scheme.onSurfaceVariant else scheme.onSurface
            )
        }
    }
}

@Composable
private fun DeviceDetailInfoCard(device: SmartDevice) {
    val scheme = MaterialTheme.colorScheme
    val uptimeMs = device.environmentTelemetry?.uptimeMs ?: device.securityTelemetry?.uptimeMs
    val lastUpdated = device.lastTelemetryTs ?: device.lastSeenAt

    Card(
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Thông tin chi tiết",
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface
                )
            }

            KeyValueRow(
                "Phòng",
                device.roomName?.takeIf { it.isNotBlank() } ?: "Chưa xếp phòng"
            )
            KeyValueRow("Mã thiết bị", device.id)
            KeyValueRow("Cập nhật gần nhất", formatDateTimeFriendly(lastUpdated))
            uptimeMs?.let { ms ->
                KeyValueRow("Thời gian hoạt động", formatUptime(ms))
            }
            if (!device.createdAt.isNullOrBlank()) {
                KeyValueRow("Ngày thêm thiết bị", formatDateOnly(device.createdAt))
            }
        }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(SpacingTokens.sm))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.tabularFigures(),
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun RenameAndMoveDeviceDialog(
    dialog: RenameAndMoveDialogState,
    currentRoomLabel: String,
    onUpdateName: (String) -> Unit,
    onUpdateRoomText: (String) -> Unit,
    onToggleUnassigned: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!dialog.isSubmitting) onDismiss() },
        title = { Text("Đổi tên & Chuyển phòng") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)) {
                if (dialog.generalError != null) {
                    ErrorStateCard(error = dialog.generalError, canRetry = false)
                }

                OutlinedTextField(
                    value = dialog.nameText,
                    onValueChange = onUpdateName,
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Tên thiết bị") },
                    isError = dialog.nameError != null,
                    supportingText = dialog.nameError?.let { m -> { Text(m) } }
                )

                Text(
                    text = "Phòng hiện tại: $currentRoomLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = dialog.roomIdText,
                    onValueChange = onUpdateRoomText,
                    enabled = !dialog.unassignedChecked && !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Mã phòng") },
                    isError = dialog.roomError != null,
                    supportingText = dialog.roomError?.let { m -> { Text(m) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        .clickable(enabled = !dialog.isSubmitting) {
                            onToggleUnassigned(!dialog.unassignedChecked)
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = dialog.unassignedChecked,
                        onCheckedChange = { onToggleUnassigned(it) },
                        enabled = !dialog.isSubmitting
                    )
                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                    Text(
                        text = "Chưa xếp vào phòng nào",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSave,
                enabled = !dialog.isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (dialog.isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(stringResource(R.string.ui_action_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !dialog.isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                Text(stringResource(R.string.ui_action_cancel))
            }
        }
    )
}

private fun formatUptime(uptimeMs: Long): String {
    val totalSec = (uptimeMs / 1000L).coerceAtLeast(0L)
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    return if (hours > 0) "${hours} giờ ${mins} phút" else "${mins} phút"
}
