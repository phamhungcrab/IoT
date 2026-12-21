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
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VpnKey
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
import vn.edu.hust.smarthome.domain.model.DeviceScopeAttributes
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.domain.model.EnvironmentTelemetry
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.domain.model.SecurityTelemetry
import vn.edu.hust.smarthome.domain.model.SmartDevice
import vn.edu.hust.smarthome.domain.model.TelemetryAttributeScope
import vn.edu.hust.smarthome.domain.model.TelemetrySamplePoint
import vn.edu.hust.smarthome.ui.components.ConnectionStatusBadge
import vn.edu.hust.smarthome.ui.components.DeviceTypeBadge
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.components.RealtimeStatusBadge
import vn.edu.hust.smarthome.ui.components.SduiBindingResolver
import vn.edu.hust.smarthome.ui.components.SduiDeviceControlCard
import vn.edu.hust.smarthome.ui.components.SensorHealthBadge
import vn.edu.hust.smarthome.ui.components.SkeletonCardList
import vn.edu.hust.smarthome.ui.components.TelemetryHistoryChartCard
import vn.edu.hust.smarthome.ui.components.TelemetrySessionChart
import vn.edu.hust.smarthome.ui.screens.devices.IssuedDeviceTokenDialog
import vn.edu.hust.smarthome.ui.components.formatDateOnly
import vn.edu.hust.smarthome.ui.components.formatDateTimeFriendly
import vn.edu.hust.smarthome.ui.components.formatLightLux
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
                                imageVector = if (uiState.autoPollEnabled) {
                                    Icons.Default.Autorenew
                                } else {
                                    Icons.Default.Pause
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(if (uiState.autoPollEnabled) "Tự cập nhật" else "Tạm dừng")
                        },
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

                    // Card 1 — Số liệu & Trạng thái hiện tại
                    item(key = "card_current_telemetry") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = SpacingTokens.xs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RealtimeStatusBadge(
                                state = uiState.wsConnectionState,
                                autoRefreshEnabled = uiState.autoPollEnabled
                            )
                            TextButton(
                                onClick = {
                                    viewModel.refreshDeviceDetail(silent = false)
                                    viewModel.loadTelemetryHistory()
                                    viewModel.loadDeviceAttributes()
                                },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Text("Đồng bộ tất cả")
                            }
                        }
                        CurrentTelemetryStatusCard(
                            device = device,
                            sessionSamples = sessionSamples
                        )
                    }

                    // Card 1.5 — Biểu đồ lịch sử từ API /telemetry/history
                    item(key = "card_telemetry_history") {
                        TelemetryHistoryChartCard(
                            history = uiState.telemetryHistory,
                            selectedRange = uiState.selectedHistoryRange,
                            isLoading = uiState.isLoadingHistory,
                            errorMessage = uiState.historyError,
                            onSelectRange = viewModel::selectHistoryRange,
                            onRetry = { viewModel.loadTelemetryHistory() }
                        )
                    }

                    // Card 2 — Điều khiển thiết bị: SDUI từ rpc-manifest (GET /devices/rpc/support),
                    // fallback về preview khóa khi máy chủ chưa có manifest cho firmware này.
                    item(key = "card_device_control") {
                        val support = uiState.rpcSupport
                        if (support != null) {
                            val resolver = remember(device.rawTelemetry, uiState.sduiClientAttributes, uiState.sduiSharedAttributes) {
                                SduiBindingResolver(
                                    telemetry = device.rawTelemetry,
                                    clientAttributes = uiState.sduiClientAttributes,
                                    sharedAttributes = uiState.sduiSharedAttributes
                                )
                            }
                            SduiDeviceControlCard(
                                support = support,
                                resolver = resolver,
                                isHomeAdmin = uiState.canControlSecurityAndManage,
                                isDeviceOnline = device.connectionStatus == ConnectionStatus.ONLINE,
                                pendingComponentIds = uiState.rpcPendingComponentIds,
                                onCommand = viewModel::sendSduiCommand
                            )
                        } else {
                            PendingDeviceControlCard(
                                device = device,
                                canControlEnvironment = uiState.canControlEnvironment,
                                canControlSecurity = uiState.canControlSecurityAndManage,
                                pendingReason = if (uiState.isLoadingRpc) "Đang tải cấu hình điều khiển…" else uiState.rpcUnavailableReason,
                                onRetry = if (uiState.isLoadingRpc) null else viewModel::loadRpcSupport
                            )
                        }
                    }

                    // Card 2.5 — Thuộc tính từ API /attributes
                    item(key = "card_scope_attributes") {
                        DeviceScopeAttributesCard(
                            selectedScope = uiState.selectedAttributeScope,
                            data = uiState.scopeAttributes,
                            isLoading = uiState.isLoadingAttributes,
                            errorMessage = uiState.attributesError,
                            onSelectScope = viewModel::selectAttributeScope,
                            onRetry = { viewModel.loadDeviceAttributes() }
                        )
                    }

                    // Card 3 — Quản lý & Thông tin
                    item(key = "card_management_info") {
                        ManagementAndInfoCard(
                            device = device,
                            canManageDevice = uiState.canControlSecurityAndManage,
                            onOpenRenameAndMove = viewModel::openRenameAndMoveDialog,
                            onOpenRotateToken = { viewModel.toggleRotateTokenConfirm(true) },
                            onOpenDeleteDevice = { viewModel.toggleDeleteDeviceConfirm(true) }
                        )
                    }
                }
            }
        }
    }

    if (uiState.renameMoveDialog.isOpen) {
        RenameAndMoveDeviceDialog(
            dialog = uiState.renameMoveDialog,
            availableRooms = uiState.availableRooms,
            onUpdateName = viewModel::updateRenameText,
            onSelectRoom = viewModel::selectRenameMoveRoom,
            onSave = viewModel::submitRenameAndMove,
            onDismiss = viewModel::closeRenameAndMoveDialog
        )
    }

    if (uiState.showRotateTokenConfirm) {
        AlertDialog(
            onDismissRequest = {
                if (!uiState.isRotatingToken) viewModel.toggleRotateTokenConfirm(false)
            },
            title = { Text("Cấp lại mã kết nối thiết bị?") },
            text = {
                Text(
                    "Mã kết nối cũ của thiết bị sẽ bị thu hồi ngay lập tức. Bạn sẽ cần nạp Mã kết nối mới vào thiết bị để tiếp tục gửi số liệu."
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmRotateDeviceToken,
                    enabled = !uiState.isRotatingToken,
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    if (uiState.isRotatingToken) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("Cấp lại mã mới")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.toggleRotateTokenConfirm(false) },
                    enabled = !uiState.isRotatingToken,
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Text(stringResource(R.string.ui_action_cancel))
                }
            }
        )
    }

    uiState.rotatedTokenResult?.let { rotated ->
        IssuedDeviceTokenDialog(
            title = "Đã cấp Mã kết nối mới",
            deviceLabel = uiState.device?.name ?: rotated.deviceId,
            accessToken = rotated.accessToken,
            mqttEndpoint = "${rotated.mqttHost}:${rotated.mqttPort}",
            onDismiss = viewModel::dismissRotatedToken,
            onCopiedFeedback = viewModel::showSnackbar
        )
    }

    if (uiState.showDeleteDeviceConfirm) {
        AlertDialog(
            onDismissRequest = {
                if (!uiState.isDeletingDevice) viewModel.toggleDeleteDeviceConfirm(false)
            },
            title = { Text("Gỡ thiết bị khỏi ngôi nhà?") },
            text = {
                Text(
                    "Thiết bị \"${uiState.device?.name ?: uiState.deviceId}\" sẽ bị gỡ khỏi ngôi nhà và thu hồi quyền kết nối."
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmDeleteDevice,
                    enabled = !uiState.isDeletingDevice,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.error,
                        contentColor = scheme.onError
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    if (uiState.isDeletingDevice) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Text("Gỡ thiết bị")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.toggleDeleteDeviceConfirm(false) },
                    enabled = !uiState.isDeletingDevice,
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Text(stringResource(R.string.ui_action_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PendingDeviceControlCard(
    device: SmartDevice,
    canControlEnvironment: Boolean,
    canControlSecurity: Boolean,
    pendingReason: String? = null,
    onRetry: (() -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    val showSecurityViewOnly = device.deviceType == DeviceType.SECURITY && !canControlSecurity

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
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    Icon(
                        imageVector = if (showSecurityViewOnly) Icons.Default.Lock else Icons.Default.Tune,
                        contentDescription = null,
                        tint = scheme.primary
                    )
                    Text(
                        text = "Điều khiển thiết bị",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                }
                Text(
                    text = pendingReason ?: stringResource(R.string.ui_control_pending_backend),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                if (onRetry != null) {
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Text("Tải lại cấu hình điều khiển")
                    }
                }
            }

            when (device.deviceType) {
                DeviceType.ENVIRONMENT -> {
                    if (!canControlEnvironment) {
                        Text(
                            text = "Bạn cần là thành viên ngôi nhà để điều khiển thiết bị này.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                        return@Column
                    }
                    val env = device.environmentTelemetry
                    val isAuto = env?.mode?.equals("AUTO", ignoreCase = true) != false
                    val lampOn = env?.lampOn == true
                    val fanOn = env?.fanOn == true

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
                            onClick = {},
                            enabled = false,
                            label = { Text("Tự động") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = !isAuto,
                            onClick = {},
                            enabled = false,
                            label = { Text("Thủ công") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                    }

                    DisabledSwitchPreviewRow(
                        icon = Icons.Default.Lightbulb,
                        title = "Đèn chiếu sáng",
                        subtitle = when (env?.lampOn) {
                            true -> "Đang bật"
                            false -> "Đang tắt"
                            null -> "Chưa rõ trạng thái"
                        },
                        checked = lampOn
                    )

                    DisabledSwitchPreviewRow(
                        icon = Icons.Default.Air,
                        title = "Quạt thông gió",
                        subtitle = when (env?.fanOn) {
                            true -> "Đang bật"
                            false -> "Đang tắt"
                            null -> "Chưa rõ trạng thái"
                        },
                        checked = fanOn
                    )
                }

                DeviceType.SECURITY -> {
                    if (!canControlSecurity) {
                        Surface(
                            shape = CornerTokens.Input,
                            color = scheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.ui_security_member_view_only),
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(SpacingTokens.sm)
                            )
                        }
                        return@Column
                    }

                    val sec = device.securityTelemetry
                    val isAway = sec?.securityMode?.equals("AWAY", ignoreCase = true) == true
                    val currentAngle = (sec?.servoAngle ?: 0).coerceIn(0, 180)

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
                            onClick = {},
                            enabled = false,
                            label = { Text("Ở nhà") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = isAway,
                            onClick = {},
                            enabled = false,
                            label = { Text("Vắng nhà") },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                    }

                    Text(
                        text = "Mô hình cửa",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                    ) {
                        FilterChip(
                            selected = currentAngle <= 5,
                            onClick = {},
                            enabled = false,
                            label = { Text("0°") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = currentAngle in 40..50,
                            onClick = {},
                            enabled = false,
                            label = { Text("45°") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = currentAngle in 85..95,
                            onClick = {},
                            enabled = false,
                            label = { Text("90°") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                    }

                    Button(
                        onClick = {},
                        enabled = false,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.error,
                            contentColor = scheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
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
                }

                DeviceType.OTHER, DeviceType.UNKNOWN -> {
                    Text(
                        text = "Thiết bị sẽ hỗ trợ bảng điều khiển ngay khi máy chủ mở kết nối.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DisabledSwitchPreviewRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = CornerTokens.Input,
        color = scheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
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
                    tint = scheme.onSurfaceVariant
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface.copy(alpha = 0.7f)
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
                onCheckedChange = null,
                enabled = false
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CurrentTelemetryStatusCard(
    device: SmartDevice,
    sessionSamples: List<TelemetrySamplePoint>
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val isAlarmActive = device.securityTelemetry?.alarmOn == true
    val hasNumericSamples = sessionSamples.any {
        it.temperatureC != null || it.humidityPct != null || it.lightValue != null
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Số liệu & Trạng thái hiện tại",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                device.environmentTelemetry?.let { env ->
                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                    SensorHealthBadge(health = env.sensorHealth)
                }
            }

            if (device.connectionStatus == ConnectionStatus.OFFLINE) {
                Surface(
                    shape = CornerTokens.Input,
                    color = semantic.offlineContainer,
                    contentColor = semantic.onOfflineContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(SpacingTokens.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.ui_device_offline_banner),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            when (device.deviceType) {
                DeviceType.ENVIRONMENT -> EnvironmentMetricsContent(device.environmentTelemetry)
                DeviceType.SECURITY -> SecurityMetricsContent(device.securityTelemetry)
                DeviceType.OTHER, DeviceType.UNKNOWN -> {
                    Text(
                        text = if (device.rawTelemetry.isEmpty()) {
                            "Chưa có số liệu cảm biến"
                        } else {
                            "Đã nhận số liệu hoạt động mới"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }

            if (hasNumericSamples) {
                val lightUnit = when {
                    device.environmentTelemetry?.lightLux != null -> "lux"
                    device.environmentTelemetry?.lightRaw != null -> "mức sáng"
                    device.attributes.lightSensor?.contains("LDR", ignoreCase = true) == true -> "mức sáng"
                    else -> "lux"
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                TelemetrySessionChart(
                    samples = sessionSamples,
                    lightUnitHint = lightUnit
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnvironmentMetricsContent(telemetry: EnvironmentTelemetry?) {
    val scheme = MaterialTheme.colorScheme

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
        telemetry?.lightLux != null -> formatLightLux(telemetry.lightLux)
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
            label = "Chế độ",
            stateText = formatOperationMode(telemetry?.mode)
        )
    }
}

@Composable
private fun SecurityMetricsContent(telemetry: SecurityTelemetry?) {
    val scheme = MaterialTheme.colorScheme
    val isAlarmActive = telemetry?.alarmOn == true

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
        title = "Mô hình cửa",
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManagementAndInfoCard(
    device: SmartDevice,
    canManageDevice: Boolean,
    onOpenRenameAndMove: () -> Unit,
    onOpenRotateToken: () -> Unit,
    onOpenDeleteDevice: () -> Unit
) {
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
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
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
                    text = "Quản lý & Thông tin",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trạng thái kết nối",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                ) {
                    ConnectionStatusBadge(
                        status = device.connectionStatus,
                        isStale = device.isTelemetryStale
                    )
                    DeviceTypeBadge(deviceType = device.deviceType)
                }
            }

            KeyValueRow(
                "Phòng",
                device.roomName?.takeIf { it.isNotBlank() } ?: "Chưa xếp phòng"
            )
            if (!device.serialNumber.isNullOrBlank()) {
                KeyValueRow("Mã Serial", device.serialNumber)
            }
            KeyValueRow("Mã thiết bị", device.id)
            KeyValueRow("Cập nhật gần nhất", formatDateTimeFriendly(lastUpdated))
            uptimeMs?.let { ms ->
                KeyValueRow("Thời gian hoạt động", formatUptime(ms))
            }
            if (!device.provisionedAt.isNullOrBlank()) {
                KeyValueRow("Ngày kích hoạt", formatDateTimeFriendly(device.provisionedAt))
            } else if (!device.createdAt.isNullOrBlank()) {
                KeyValueRow("Ngày thêm thiết bị", formatDateOnly(device.createdAt))
            }

            if (canManageDevice) {
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                FilledTonalButton(
                    onClick = onOpenRenameAndMove,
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

                OutlinedButton(
                    onClick = onOpenRotateToken,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Icon(
                        imageVector = Icons.Default.VpnKey,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                    Text("Cấp lại mã kết nối")
                }

                TextButton(
                    onClick = onOpenDeleteDevice,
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
                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                    Text("Gỡ thiết bị")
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
private fun RenameAndMoveDeviceDialog(
    dialog: RenameAndMoveDialogState,
    availableRooms: List<RoomInfo>,
    onUpdateName: (String) -> Unit,
    onSelectRoom: (Long?) -> Unit,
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
                    text = "Chọn phòng trong nhà",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                ) {
                    FilterChip(
                        selected = dialog.selectedRoomId == null,
                        onClick = { onSelectRoom(null) },
                        enabled = !dialog.isSubmitting,
                        label = { Text("Chưa xếp phòng") },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                    availableRooms.distinctBy { it.id }.forEach { room ->
                        FilterChip(
                            selected = dialog.selectedRoomId == room.id,
                            onClick = { onSelectRoom(room.id) },
                            enabled = !dialog.isSubmitting,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.MeetingRoom,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(room.name) },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                    }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceScopeAttributesCard(
    selectedScope: TelemetryAttributeScope,
    data: DeviceScopeAttributes?,
    isLoading: Boolean,
    errorMessage: String?,
    onSelectScope: (TelemetryAttributeScope) -> Unit,
    onRetry: () -> Unit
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = scheme.primary
                    )
                    Text(
                        text = "Thuộc tính thiết bị",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                }
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
            ) {
                TelemetryAttributeScope.entries.forEach { scope ->
                    FilterChip(
                        selected = selectedScope == scope,
                        onClick = { onSelectScope(scope) },
                        label = { Text(scope.displayLabel) },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                }
            }

            val attrs = data?.attributes.orEmpty()
            when {
                !errorMessage.isNullOrBlank() && attrs.isEmpty() -> {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.error
                    )
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Text(stringResource(R.string.ui_action_retry))
                    }
                }
                attrs.isEmpty() && !isLoading -> {
                    Text(
                        text = "Không có thuộc tính trong nhóm ${selectedScope.displayLabel}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                attrs.isNotEmpty() -> {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)) {
                        attrs.entries.sortedBy { it.key }.forEachIndexed { idx, (key, value) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    text = key,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    modifier = Modifier.weight(0.45f)
                                )
                                Text(
                                    text = value,
                                    style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                    fontWeight = FontWeight.Medium,
                                    color = scheme.onSurface,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.weight(0.55f)
                                )
                            }
                            if (idx < attrs.size - 1) {
                                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.45f))
                            }
                        }
                    }
                }
            }
        }
    }
}
