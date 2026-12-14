package vn.edu.hust.smarthome.ui.screens.devicedetail

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Memory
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
import androidx.compose.runtime.remember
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
import vn.edu.hust.smarthome.ui.components.HonestyNoticeCard
import vn.edu.hust.smarthome.ui.components.SemanticPillBadge
import vn.edu.hust.smarthome.ui.components.SensorHealthBadge
import vn.edu.hust.smarthome.ui.components.SkeletonCardList
import vn.edu.hust.smarthome.ui.components.TelemetrySessionChart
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
                        Text(
                            text = "ID: ${uiState.deviceId}",
                            style = MaterialTheme.typography.bodySmall.tabularFigures(),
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
                        label = { Text("5s") },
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
                            contentDescription = "Làm mới thiết bị"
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

                    // Header Overview Card
                    item(key = "device_header_card") {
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
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                            ) {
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
                                        label = device.roomName?.takeIf { it.isNotBlank() }
                                            ?: (device.roomId?.let { "Phòng #$it" } ?: "Chưa gán phòng"),
                                        icon = Icons.Default.MeetingRoom,
                                        containerColor = scheme.surfaceContainerHigh,
                                        contentColor = scheme.onSurfaceVariant
                                    )
                                }

                                KeyValueRow("Home ID", "#${device.homeId}")
                                KeyValueRow("Room ID", device.roomId?.let { "#$it" } ?: "Chưa gán (null)")
                                KeyValueRow("ThingsBoard Name", device.tbDeviceName)
                                KeyValueRow("ThingsBoard UUID", device.tbDeviceId)
                                device.lastTelemetryTs?.let { KeyValueRow("Telemetry gần nhất", it) }
                                device.lastSeenAt?.let { KeyValueRow("Last Seen", it) }
                            }
                        }
                    }

                    // Offline Local Edge Rules Note
                    if (device.connectionStatus == ConnectionStatus.OFFLINE) {
                        item(key = "offline_edge_note") {
                            Surface(
                                shape = CornerTokens.Card,
                                color = semantic.offlineContainer,
                                contentColor = semantic.onOfflineContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(SpacingTokens.md),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CloudOff,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.ui_device_offline_edge_note),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }

                    // Domain Telemetry Section: Node A (ENVIRONMENT) vs Node B (SECURITY)
                    when (device.deviceType) {
                        DeviceType.ENVIRONMENT -> {
                            item(key = "node_a_telemetry") {
                                NodeAEnvironmentCard(
                                    telemetry = device.environmentTelemetry
                                )
                            }
                            item(key = "node_a_canvas_chart") {
                                val lightUnit = when {
                                    device.environmentTelemetry?.lightLux != null -> "lux"
                                    device.environmentTelemetry?.lightRaw != null -> "ADC"
                                    device.attributes.lightSensor?.contains("LDR", ignoreCase = true) == true -> "ADC"
                                    else -> "lux"
                                }
                                TelemetrySessionChart(
                                    samples = sessionSamples,
                                    lightUnitHint = lightUnit
                                )
                            }
                        }
                        DeviceType.SECURITY -> {
                            item(key = "node_b_telemetry") {
                                NodeBSecurityCard(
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

                    // Honest API v1 Read-Only Actuation & History Notice
                    item(key = "honest_actuation_notice") {
                        HonestyNoticeCard(
                            badgeTitle = stringResource(R.string.ui_honesty_actuation_v1_badge),
                            description = stringResource(R.string.ui_honesty_actuation_v1_desc)
                        )
                    }

                    // Firmware Client Attributes & Raw Telemetry Card
                    item(key = "firmware_attributes_card") {
                        FirmwareAttributesCard(device = device)
                    }

                    // RBAC Management Card (PUT / PATCH / DELETE)
                    item(key = "rbac_management_card") {
                        RbacDeviceActionsCard(
                            canEditOrPatch = uiState.canEditOrPatch,
                            canDelete = uiState.canDelete,
                            onEditClick = viewModel::openEditDialog,
                            onPatchRoomClick = viewModel::openPatchRoomDialog,
                            onDeleteClick = viewModel::openDeleteDialog
                        )
                    }
                }
            }
        }
    }

    if (uiState.editDialog.isOpen) {
        EditDeviceMetadataDialog(
            form = uiState.editDialog,
            onUpdate = viewModel::updateEditForm,
            onDismiss = viewModel::closeEditDialog,
            onSubmit = viewModel::submitEditDevice
        )
    }

    if (uiState.patchRoomDialog.isOpen) {
        PatchDeviceRoomDialog(
            dialog = uiState.patchRoomDialog,
            currentRoomLabel = uiState.device?.roomName
                ?: uiState.device?.roomId?.let { "Phòng #$it" }
                ?: "Chưa gán phòng",
            onUpdateRoomText = viewModel::updatePatchRoomText,
            onReassign = viewModel::submitReassignRoom,
            onClearRoom = viewModel::submitClearRoom,
            onDismiss = viewModel::closePatchRoomDialog
        )
    }

    if (uiState.deleteDialog.isOpen) {
        DeleteDeviceConfirmDialog(
            deviceName = uiState.device?.name ?: uiState.deviceId,
            deviceId = uiState.deviceId,
            dialogState = uiState.deleteDialog,
            onConfirm = viewModel::confirmDeleteDevice,
            onDismiss = viewModel::closeDeleteDialog
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NodeAEnvironmentCard(telemetry: EnvironmentTelemetry?) {
    val scheme = MaterialTheme.colorScheme
    val faultNaText = stringResource(R.string.ui_sensor_fault_na)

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
                    text = "Cảm biến & Trạng thái Môi trường (Node A)",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (telemetry != null) {
                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                    SensorHealthBadge(health = telemetry.sensorHealth)
                }
            }

            if (telemetry == null) {
                Text(
                    text = "Thiết bị chưa gửi bản tin latest_telemetry lên máy chủ.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            } else {
                DetailSensorMetricRow(
                    icon = Icons.Default.Thermostat,
                    title = "Nhiệt độ (temperature_c)",
                    value = telemetry.temperatureC?.let {
                        String.format(Locale.US, "%.1f °C", it)
                    } ?: faultNaText,
                    isFault = telemetry.temperatureC == null
                )
                DetailSensorMetricRow(
                    icon = Icons.Default.WaterDrop,
                    title = "Độ ẩm tương đối (humidity_pct)",
                    value = telemetry.humidityPct?.let {
                        String.format(Locale.US, "%.1f %%RH", it)
                    } ?: faultNaText,
                    isFault = telemetry.humidityPct == null
                )
                val (lightTitle, lightVal, lightFault) = when {
                    telemetry.lightLux != null -> Triple(
                        "Cường độ sáng BH1750 (light_lux)",
                        String.format(Locale.US, "%.1f lux", telemetry.lightLux),
                        false
                    )
                    telemetry.lightRaw != null -> Triple(
                        "Cảm biến sáng LDR mô phỏng (light_raw 0..4095)",
                        "ADC ${telemetry.lightRaw}",
                        false
                    )
                    else -> Triple(
                        "Cảm biến ánh sáng (light_lux / light_raw)",
                        faultNaText,
                        true
                    )
                }
                DetailSensorMetricRow(
                    icon = Icons.Default.LightMode,
                    title = lightTitle,
                    value = lightVal,
                    isFault = lightFault
                )

                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

                Text(
                    text = "Trạng thái chấp hành tại nút (Chỉ đọc — Read-Only Status)",
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    ReadOnlyActuatorChip(
                        label = "Chế độ vận hành (mode)",
                        stateText = telemetry.mode ?: "Chưa báo cáo"
                    )
                    ReadOnlyActuatorChip(
                        label = "Đèn chiếu sáng (lamp_on)",
                        stateText = when (telemetry.lampOn) {
                            true -> "ĐANG BẬT"
                            false -> "ĐANG TẮT"
                            null -> "N/A"
                        }
                    )
                    ReadOnlyActuatorChip(
                        label = "Quạt 12V D4184 (fan_on)",
                        stateText = when (telemetry.fanOn) {
                            true -> "ĐANG BẬT"
                            false -> "ĐANG TẮT"
                            null -> "N/A"
                        }
                    )
                }

                telemetry.uptimeMs?.let { ms ->
                    KeyValueRow("Thời gian chạy (uptime)", formatUptime(ms))
                }
            }
        }
    }
}

@Composable
private fun NodeBSecurityCard(telemetry: SecurityTelemetry?) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors

    Card(
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(
            width = 1.dp,
            color = if (telemetry?.alarmOn == true) semantic.alert else scheme.outlineVariant
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
        ) {
            Text(
                text = "Giám sát An ninh & Lối vào (Node B)",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface
            )

            if (telemetry == null) {
                Text(
                    text = "Thiết bị chưa gửi bản tin latest_telemetry an ninh lên máy chủ.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            } else {
                DetailSensorMetricRow(
                    icon = Icons.Default.Shield,
                    title = "Chế độ an ninh (security_mode)",
                    value = telemetry.securityMode ?: "N/A",
                    isFault = false
                )
                DetailSensorMetricRow(
                    icon = Icons.Default.NotificationsActive,
                    title = "Còi báo động (alarm_on)",
                    value = when (telemetry.alarmOn) {
                        true -> "ĐANG BÁO ĐỘNG (ALARM ACTIVE)"
                        false -> "An toàn (Tắt)"
                        null -> "N/A"
                    },
                    isFault = telemetry.alarmOn == true
                )
                DetailSensorMetricRow(
                    icon = Icons.Default.Sensors,
                    title = "Cảm biến chuyển động PIR (motion_detected)",
                    value = when (telemetry.motionDetected) {
                        true -> "Phát hiện chuyển động"
                        false -> "Không có chuyển động"
                        null -> "N/A"
                    },
                    isFault = telemetry.motionDetected == true && telemetry.securityMode == "AWAY"
                )
                DetailSensorMetricRow(
                    icon = Icons.Default.MeetingRoom,
                    title = stringResource(R.string.ui_security_sg90_label),
                    value = telemetry.servoAngle?.let { "$it°" } ?: "N/A",
                    isFault = false,
                    subtitle = stringResource(R.string.ui_security_sg90_note)
                )

                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

                KeyValueRow("Sự kiện gần nhất (event_type)", telemetry.eventType ?: "--")
                KeyValueRow("Nguồn kích hoạt (trigger_source)", telemetry.triggerSource ?: "--")
                telemetry.uptimeMs?.let { ms ->
                    KeyValueRow("Thời gian chạy (uptime)", formatUptime(ms))
                }
            }
        }
    }
}

@Composable
private fun DetailSensorMetricRow(
    icon: ImageVector,
    title: String,
    value: String,
    isFault: Boolean,
    subtitle: String? = null
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val container = if (isFault) semantic.warningContainer.copy(alpha = 0.7f) else scheme.surfaceContainerLow
    val valueColor = if (isFault) semantic.onWarningContainer else scheme.onSurface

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
private fun ReadOnlyActuatorChip(
    label: String,
    stateText: String
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CornerTokens.Input,
        color = scheme.surfaceContainerHigh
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
                color = scheme.onSurface
            )
        }
    }
}

@Composable
private fun FirmwareAttributesCard(device: SmartDevice) {
    val scheme = MaterialTheme.colorScheme
    val attrs = device.attributes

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
                    imageVector = Icons.Default.Memory,
                    contentDescription = null,
                    tint = scheme.primary
                )
                Text(
                    text = "Thuộc tính Firmware & Client Attributes",
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface
                )
            }

            attrs.nodeId?.let { KeyValueRow("Node ID", it) }
            attrs.role?.let { KeyValueRow("Firmware Role", it) }
            attrs.env?.let { KeyValueRow("Môi trường phần cứng (env)", it) }
            attrs.firmwareVersion?.let { KeyValueRow("Firmware Version", it) }
            attrs.tempSensor?.let { KeyValueRow("Cảm biến nhiệt ẩm", it) }
            attrs.lightSensor?.let { KeyValueRow("Cảm biến ánh sáng", it) }
            attrs.tlsEnabled?.let { KeyValueRow("MQTT TLS 8883", if (it) "Bật (Enabled)" else "Tắt") }
            device.createdAt?.let { KeyValueRow("Ngày đăng ký", it) }
            device.updatedAt?.let { KeyValueRow("Cập nhật metadata", it) }

            if (attrs.nodeId == null && attrs.firmwareVersion == null && attrs.rawAttributes.isEmpty()) {
                Text(
                    text = "Thiết bị chưa đồng bộ client_attributes từ firmware.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RbacDeviceActionsCard(
    canEditOrPatch: Boolean,
    canDelete: Boolean,
    onEditClick: () -> Unit,
    onPatchRoomClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
        ) {
            Text(
                text = "Quản trị thiết bị (RBAC)",
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSurface
            )

            if (!canEditOrPatch && !canDelete) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Tài khoản của bạn có vai trò MEMBER (Chỉ xem) trong Nhà này nên các thao tác sửa/đổi phòng/xóa được ẩn theo phân quyền RBAC.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            } else {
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
                            Text("Sửa thông tin (PUT)")
                        }
                        OutlinedButton(
                            onClick = onPatchRoomClick,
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
                            Text("Đổi / Gỡ phòng")
                        }
                    }
                }
                if (canDelete) {
                    Button(
                        onClick = onDeleteClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.error,
                            contentColor = scheme.onError
                        ),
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
                        Text("Xóa thiết bị vĩnh viễn (DELETE)")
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
private fun EditDeviceMetadataDialog(
    form: EditDeviceDialogState,
    onUpdate: ((EditDeviceDialogState) -> EditDeviceDialogState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!form.isSubmitting) onDismiss() },
        title = { Text("Sửa thông tin thiết bị (PUT)") },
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
                    label = { Text("Tên hiển thị") },
                    isError = form.fieldErrors.containsKey("name"),
                    supportingText = form.fieldErrors["name"]?.let { m -> { Text(m) } }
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
                    label = { Text("ThingsBoard Device ID") },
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
                    label = { Text("ThingsBoard Device Name") },
                    isError = form.fieldErrors.containsKey("tb_device_name"),
                    supportingText = form.fieldErrors["tb_device_name"]?.let { m -> { Text(m) } }
                )

                OutlinedTextField(
                    value = form.roomIdText,
                    onValueChange = { v ->
                        onUpdate { it.copy(roomIdText = v, fieldErrors = it.fieldErrors - "room_id") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Room ID (tùy chọn)") },
                    isError = form.fieldErrors.containsKey("room_id"),
                    supportingText = form.fieldErrors["room_id"]?.let { m -> { Text(m) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    FilterChip(
                        selected = form.deviceType == DeviceType.ENVIRONMENT,
                        onClick = { onUpdate { it.copy(deviceType = DeviceType.ENVIRONMENT) } },
                        label = { Text("ENVIRONMENT") },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                    FilterChip(
                        selected = form.deviceType == DeviceType.SECURITY,
                        onClick = { onUpdate { it.copy(deviceType = DeviceType.SECURITY) } },
                        label = { Text("SECURITY") },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                }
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
private fun PatchDeviceRoomDialog(
    dialog: PatchRoomDialogState,
    currentRoomLabel: String,
    onUpdateRoomText: (String) -> Unit,
    onReassign: () -> Unit,
    onClearRoom: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!dialog.isSubmitting) onDismiss() },
        title = { Text("Đổi hoặc Gỡ Phòng (PATCH)") },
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
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Room ID mới") },
                    isError = dialog.fieldError != null,
                    supportingText = dialog.fieldError?.let { m -> { Text(m) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedButton(
                    onClick = onClearRoom,
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Text("Gỡ khỏi phòng (clear_room = true)")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onReassign,
                enabled = !dialog.isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (dialog.isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Chuyển phòng")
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
    deviceId: String,
    dialogState: DeleteConfirmDialogState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (!dialogState.isDeleting) onDismiss() },
        title = { Text("Xác nhận xóa thiết bị") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)) {
                Text(
                    text = "Bạn có chắc chắn muốn xóa thiết bị \"$deviceName\" (ID: $deviceId)? Thao tác này không thể hoàn tác.",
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
    val secs = totalSec % 60L
    return "${hours}h ${mins}m ${secs}s"
}
