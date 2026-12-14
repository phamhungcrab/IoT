package vn.edu.hust.smarthome.ui.screens.devicedetail

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Thermostat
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.EnvironmentTelemetry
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

    LaunchedEffect(uiState.isDeleted) {
        if (uiState.isDeleted) {
            onNavigateBack()
        }
    }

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
                            text = uiState.device?.name ?: "Chi tiết thiết bị",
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
                    FilterChip(
                        selected = uiState.autoPollEnabled,
                        onClick = { viewModel.toggleAutoPoll(!uiState.autoPollEnabled) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Autorenew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Tự động") },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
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

                    // Natural Consumer Offline Banner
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

                    // Main Telemetry & Chart Cards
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

                    // Management Action Buttons (shown ONLY when user has edit/delete permission)
                    if (uiState.canEditOrPatch || uiState.canDelete) {
                        item(key = "device_actions_card") {
                            DeviceManagementActionsCard(
                                canEditOrPatch = uiState.canEditOrPatch,
                                canDelete = uiState.canDelete,
                                onEditClick = viewModel::openEditDialog,
                                onMoveRoomClick = viewModel::openPatchRoomDialog,
                                onDeleteClick = viewModel::openDeleteDialog
                            )
                        }
                    }

                    // Neat Bottom Detail Info & Collapsible Technical Specs Card
                    item(key = "device_info_card") {
                        DeviceDetailInfoCard(device = device)
                    }
                }
            }
        }
    }

    if (uiState.editDialog.isOpen) {
        EditDeviceDialog(
            form = uiState.editDialog,
            onUpdate = viewModel::updateEditForm,
            onDismiss = viewModel::closeEditDialog,
            onSubmit = viewModel::submitEditDevice
        )
    }

    if (uiState.patchRoomDialog.isOpen) {
        MoveDeviceRoomDialog(
            dialog = uiState.patchRoomDialog,
            currentRoomLabel = uiState.device?.roomName?.takeIf { it.isNotBlank() }
                ?: "Chưa xếp phòng",
            onUpdateRoomText = viewModel::updatePatchRoomText,
            onToggleUnassigned = viewModel::togglePatchRoomUnassigned,
            onSave = viewModel::submitRoomChange,
            onDismiss = viewModel::closePatchRoomDialog
        )
    }

    if (uiState.deleteDialog.isOpen) {
        DeleteDeviceConfirmDialog(
            deviceName = uiState.device?.name ?: uiState.deviceId,
            dialogState = uiState.deleteDialog,
            onConfirm = viewModel::confirmDeleteDevice,
            onDismiss = viewModel::closeDeleteDialog
        )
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
                    text = "Môi trường trong phòng",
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

            Text(
                text = "Trạng thái hoạt động",
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant
            )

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
                text = "An ninh & Cửa ra vào",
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
                title = "Trạng thái mô hình cửa",
                value = telemetry?.servoAngle?.let { "Góc mở $it°" } ?: "--",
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
private fun DeviceManagementActionsCard(
    canEditOrPatch: Boolean,
    canDelete: Boolean,
    onEditClick: () -> Unit,
    onMoveRoomClick: () -> Unit,
    onDeleteClick: () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
        ) {
            Text(
                text = "Quản lý thiết bị",
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurface
            )

            if (canEditOrPatch) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    FilledTonalButton(
                        onClick = onEditClick,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Chỉnh sửa")
                    }
                    OutlinedButton(
                        onClick = onMoveRoomClick,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Chuyển phòng")
                    }
                }
            }

            if (canDelete) {
                TextButton(
                    onClick = onDeleteClick,
                    colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Xóa thiết bị")
                }
            }
        }
    }
}

@Composable
private fun DeviceDetailInfoCard(device: SmartDevice) {
    val scheme = MaterialTheme.colorScheme
    var showTechSpecs by rememberSaveable { mutableStateOf(false) }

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

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

            // Collapsible Technical Specs (collapsed by default)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 40.dp)
                    .clickable { showTechSpecs = !showTechSpecs }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Thông số kỹ thuật",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant
                )
                Icon(
                    imageVector = if (showTechSpecs) {
                        Icons.Default.ExpandLess
                    } else {
                        Icons.Default.ExpandMore
                    },
                    contentDescription = if (showTechSpecs) "Thu gọn" else "Mở rộng",
                    tint = scheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = showTechSpecs) {
                Column(
                    modifier = Modifier.padding(top = SpacingTokens.xxs),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    KeyValueRow("Mã ngôi nhà", "#${device.homeId}")
                    device.roomId?.let { KeyValueRow("Mã phòng", "#$it") }
                    KeyValueRow("Tên liên kết", device.tbDeviceName)
                    KeyValueRow("Mã liên kết", device.tbDeviceId)
                    device.attributes.firmwareVersion?.let {
                        KeyValueRow("Phiên bản phần mềm", it)
                    }
                }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditDeviceDialog(
    form: EditDeviceDialogState,
    onUpdate: ((EditDeviceDialogState) -> EditDeviceDialogState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!form.isSubmitting) onDismiss() },
        title = { Text("Chỉnh sửa thiết bị") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                if (form.generalError != null) {
                    ErrorStateCard(error = form.generalError, canRetry = false)
                }

                OutlinedTextField(
                    value = form.name,
                    onValueChange = { v ->
                        onUpdate { it.copy(name = v, fieldErrors = it.fieldErrors - "name") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Tên thiết bị") },
                    isError = form.fieldErrors.containsKey("name"),
                    supportingText = form.fieldErrors["name"]?.let { m -> { Text(m) } }
                )

                Text(
                    text = "Loại thiết bị",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    FilterChip(
                        selected = form.deviceType == DeviceType.ENVIRONMENT,
                        onClick = { onUpdate { it.copy(deviceType = DeviceType.ENVIRONMENT) } },
                        label = { Text("Cảm biến môi trường") },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                    FilterChip(
                        selected = form.deviceType == DeviceType.SECURITY,
                        onClick = { onUpdate { it.copy(deviceType = DeviceType.SECURITY) } },
                        label = { Text("Thiết bị an ninh") },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                }

                OutlinedTextField(
                    value = form.roomIdText,
                    onValueChange = { v ->
                        onUpdate { it.copy(roomIdText = v, fieldErrors = it.fieldErrors - "room_id") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Mã phòng (tùy chọn)") },
                    isError = form.fieldErrors.containsKey("room_id"),
                    supportingText = form.fieldErrors["room_id"]?.let { m -> { Text(m) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )

                OutlinedTextField(
                    value = form.tbDeviceId,
                    onValueChange = { v ->
                        onUpdate {
                            it.copy(tbDeviceId = v, fieldErrors = it.fieldErrors - "tb_device_id")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Mã liên kết thiết bị") },
                    isError = form.fieldErrors.containsKey("tb_device_id"),
                    supportingText = form.fieldErrors["tb_device_id"]?.let { m -> { Text(m) } }
                )

                OutlinedTextField(
                    value = form.tbDeviceName,
                    onValueChange = { v ->
                        onUpdate {
                            it.copy(tbDeviceName = v, fieldErrors = it.fieldErrors - "tb_device_name")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Tên liên kết") },
                    isError = form.fieldErrors.containsKey("tb_device_name"),
                    supportingText = form.fieldErrors["tb_device_name"]?.let { m -> { Text(m) } }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
                enabled = !form.isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (form.isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(stringResource(R.string.ui_action_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !form.isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                Text(stringResource(R.string.ui_action_cancel))
            }
        }
    )
}

@Composable
private fun MoveDeviceRoomDialog(
    dialog: PatchRoomDialogState,
    currentRoomLabel: String,
    onUpdateRoomText: (String) -> Unit,
    onToggleUnassigned: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!dialog.isSubmitting) onDismiss() },
        title = { Text("Chuyển phòng") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)) {
                Text(
                    text = "Phòng hiện tại: $currentRoomLabel",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (dialog.generalError != null) {
                    ErrorStateCard(error = dialog.generalError, canRetry = false)
                }

                OutlinedTextField(
                    value = dialog.roomIdText,
                    onValueChange = onUpdateRoomText,
                    enabled = !dialog.unassignedChecked && !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Mã phòng mới") },
                    isError = dialog.fieldError != null,
                    supportingText = dialog.fieldError?.let { m -> { Text(m) } },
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

@Composable
private fun DeleteDeviceConfirmDialog(
    deviceName: String,
    dialogState: DeleteConfirmDialogState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (!dialogState.isDeleting) onDismiss() },
        title = { Text("Xóa thiết bị?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)) {
                Text(
                    text = "Bạn có chắc chắn muốn xóa thiết bị \"$deviceName\" khỏi ngôi nhà? Thao tác này không thể hoàn tác.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (dialogState.error != null) {
                    ErrorStateCard(error = dialogState.error, canRetry = false)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !dialogState.isDeleting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.error,
                    contentColor = scheme.onError
                ),
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (dialogState.isDeleting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = scheme.onError
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(stringResource(R.string.ui_action_delete))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !dialogState.isDeleting,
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
