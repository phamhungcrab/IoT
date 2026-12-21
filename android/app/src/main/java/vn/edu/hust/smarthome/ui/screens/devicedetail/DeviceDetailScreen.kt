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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.Instant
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

    LaunchedEffect(uiState.snackbarNotice?.id) {
        val notice = uiState.snackbarNotice ?: return@LaunchedEffect
        try {
            snackbarHostState.showSnackbar(notice.message)
        } finally {
            viewModel.consumeSnackbar(notice.id)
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
                        uiState.device?.let { loaded ->
                            val roomSubtitle = loaded.roomName?.takeIf { it.isNotBlank() }
                                ?: "Chưa xếp phòng"
                            Text(
                                text = roomSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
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
                    val isRefreshingExisting = uiState.isLoading && uiState.device != null
                    IconButton(
                        onClick = { viewModel.refreshAll() },
                        enabled = !isRefreshingExisting,
                        modifier = Modifier.defaultMinSize(
                            minWidth = SpacingTokens.TouchMin,
                            minHeight = SpacingTokens.TouchMin
                        )
                    ) {
                        if (isRefreshingExisting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Tải lại thông tin thiết bị"
                            )
                        }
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
                                onClick = { viewModel.refreshAll() },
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
                                isLoading = uiState.isLoadingRpc,
                                pendingReason = if (uiState.isLoadingRpc) "Đang tải bảng điều khiển…" else uiState.rpcUnavailableReason,
                                onRetry = if (uiState.isLoadingRpc) null else viewModel::loadRpcSupport
                            )
                        }
                    }

                    // Card 2.5 — Thông số kỹ thuật theo phân quyền:
                    // MEMBER: ẩn hoàn toàn; Chủ nhà: thu gọn (không có SERVER_SCOPE); Quản trị hệ thống: thu gọn đầy đủ 3 mục.
                    if (uiState.canViewTechnicalAttributes) {
                        item(key = "card_scope_attributes") {
                            DeviceScopeAttributesCard(
                                deviceId = device.id,
                                isSystemAdmin = uiState.isSystemAdmin,
                                allowedScopes = uiState.allowedAttributeScopes,
                                selectedScope = uiState.selectedAttributeScope,
                                data = uiState.scopeAttributes,
                                isLoading = uiState.isLoadingAttributes,
                                errorMessage = uiState.attributesError,
                                onExpandLoad = viewModel::ensureTechnicalAttributesLoaded,
                                onSelectScope = viewModel::selectAttributeScope,
                                onRetry = { viewModel.loadDeviceAttributes() }
                            )
                        }
                    }

                    // Card 3 — Thông tin thiết bị / Quản lý & Thông tin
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
            title = { Text("Tạo mới mã kết nối thiết bị?") },
            text = {
                Text(
                    "Mã kết nối cũ sẽ bị vô hiệu hóa ngay lập tức. Bạn cần nạp mã kết nối mới vào thiết bị để tiếp tục hoạt động."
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
                    Text("Tạo mã mới")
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
            title = "Đã tạo mới mã kết nối",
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
            title = { Text("Gỡ thiết bị khỏi Nhà?") },
            text = {
                Text(
                    "Thiết bị \"${uiState.device?.name ?: uiState.deviceId}\" sẽ bị gỡ khỏi Nhà và ngắt kết nối khỏi hệ thống."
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
    isLoading: Boolean = false,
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
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                        modifier = Modifier.weight(1f)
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
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    }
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
                        Text("Tải lại bảng điều khiển")
                    }
                }
            }

            when (device.deviceType) {
                DeviceType.ENVIRONMENT -> {
                    if (!canControlEnvironment) {
                        Text(
                            text = "Bạn cần là Thành viên của Nhà để điều khiển thiết bị này.",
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
                        text = "Cửa",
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
                        text = "Thiết bị này hiện chưa có bảng điều khiển khả dụng.",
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
            String.format(Locale.US, "%.1f%%", it)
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
        title = "Cửa",
        value = telemetry?.servoAngle?.let { angle ->
            when {
                angle <= 0 -> "Đang đóng (0°)"
                angle <= 5 -> "Đang đóng ($angle°)"
                else -> "Góc mở $angle°"
            }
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

@Composable
private fun ManagementAndInfoCard(
    device: SmartDevice,
    canManageDevice: Boolean,
    onOpenRenameAndMove: () -> Unit,
    onOpenRotateToken: () -> Unit,
    onOpenDeleteDevice: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val uptimeMs = device.environmentTelemetry?.uptimeMs ?: device.securityTelemetry?.uptimeMs
    val lastUpdated = device.lastTelemetryTs ?: device.lastSeenAt
    var identityExpanded by remember(device.id) { mutableStateOf(false) }

    val roleLabel = when (device.deviceType) {
        DeviceType.ENVIRONMENT -> "Môi trường"
        DeviceType.SECURITY -> "An ninh"
        DeviceType.OTHER, DeviceType.UNKNOWN -> "Khác"
    }
    val (statusLabel, statusColor) = when {
        device.connectionStatus == ConnectionStatus.ONLINE && device.isTelemetryStale ->
            "Trực tuyến • Chậm" to semantic.warning
        device.connectionStatus == ConnectionStatus.ONLINE ->
            "Trực tuyến" to semantic.online
        device.connectionStatus == ConnectionStatus.OFFLINE ->
            "Ngoại tuyến" to semantic.offline
        else ->
            "Đang kiểm tra" to scheme.onSurfaceVariant
    }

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
                    text = if (canManageDevice) "Quản lý & Thông tin" else "Thông tin thiết bị",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
            }

            KeyValueRow("Vai trò", roleLabel)
            KeyValueRow(
                "Phòng",
                device.roomName?.takeIf { it.isNotBlank() } ?: "Chưa xếp phòng"
            )
            KeyValueRow("Trạng thái", statusLabel, valueColor = statusColor)
            KeyValueRow("Cập nhật gần nhất", formatDateTimeFriendly(lastUpdated))
            uptimeMs?.let { ms ->
                KeyValueRow("Thời gian hoạt động", formatUptime(ms))
            }

            if (canManageDevice) {
                if (!device.provisionedAt.isNullOrBlank()) {
                    KeyValueRow("Ngày kích hoạt", formatDateTimeFriendly(device.provisionedAt))
                } else if (!device.createdAt.isNullOrBlank()) {
                    KeyValueRow("Ngày thêm thiết bị", formatDateOnly(device.createdAt))
                }

                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))

                Surface(
                    shape = CornerTokens.Input,
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { identityExpanded = !identityExpanded }
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                .padding(horizontal = SpacingTokens.sm, vertical = SpacingTokens.xs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Thông tin định danh",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (identityExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (identityExpanded) "Thu gọn" else "Mở rộng",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        AnimatedVisibility(visible = identityExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = SpacingTokens.sm,
                                        end = SpacingTokens.sm,
                                        bottom = SpacingTokens.sm
                                    ),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                            ) {
                                if (!device.serialNumber.isNullOrBlank()) {
                                    KeyValueRow("Số sê-ri", device.serialNumber)
                                }
                                KeyValueRow("Mã thiết bị", device.id)
                            }
                        }
                    }
                }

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
                    Text("Đổi tên & chuyển phòng")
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
                    Text("Tạo mới mã kết nối")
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
private fun KeyValueRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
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
            color = valueColor,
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
        title = { Text("Đổi tên & chuyển phòng") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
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
                    supportingText = dialog.nameError?.let { m -> { Text(m) } },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { if (!dialog.isSubmitting) onSave() }
                    )
                )

                Text(
                    text = "Chọn Phòng trong Nhà",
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
    if (totalSec < 60L) return "$totalSec giây"
    val days = totalSec / 86_400L
    val remHours = (totalSec % 86_400L) / 3600L
    if (days > 0L) return "$days ngày $remHours giờ"
    val hours = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    return if (hours > 0L) "$hours giờ $mins phút" else "$mins phút"
}

private fun TelemetryAttributeScope.friendlyScopeLabel(): String = when (this) {
    TelemetryAttributeScope.CLIENT_SCOPE -> "Từ thiết bị"
    TelemetryAttributeScope.SHARED_SCOPE -> "Cấu hình dùng chung"
    TelemetryAttributeScope.SERVER_SCOPE -> "Từ máy chủ"
}

private val OWNER_HIDDEN_ATTRIBUTE_KEYS = setOf(
    "env",
    "node_id",
    "nodeid",
    "tb_device_name",
    "tbdevicename",
    "tb_device_id",
    "tbdeviceid",
    "tls_enabled",
    "tlsenabled",
    "auth_source",
    "authsource",
    "fw_title",
    "fwtitle",
    "current_fw_title",
    "currentfwtitle",
    "fw_error",
    "fwerror",
    "temp_sensor",
    "tempsensor",
    "light_sensor",
    "lightsensor",
    "cert_serial_number",
    "certserialnumber",
    "home_id",
    "homeid",
    "room_id",
    "roomid",
    "model_code",
    "modelcode",
    "serial_number",
    "serialnumber",
    "active",
    "role",
    "last_activity_time",
    "lastactivitytime",
    "last_connect_time",
    "lastconnecttime",
    "last_disconnect_time",
    "lastdisconnecttime",
    "inactivity_alarm_time",
    "inactivityalarmtime",
    "inactivity_timeout",
    "inactivitytimeout",
    "ota_package_id",
    "otapackageid",
    "manifest_hash",
    "manifesthash"
)

private fun isOwnerHiddenAttributeKey(key: String): Boolean {
    val norm = key.trim().lowercase(Locale.ROOT)
    return norm.startsWith("mqtt") || norm in OWNER_HIDDEN_ATTRIBUTE_KEYS
}

private fun friendlyAttributeLabel(key: String): String = when (key.trim().lowercase(Locale.ROOT)) {
    "firmware_version", "current_fw_version", "firmwareversion", "currentfwversion" -> "Phiên bản phần mềm"
    "fw_title", "current_fw_title", "fwtitle", "currentfwtitle" -> "Tên phần mềm"
    "fw_state", "fwstate" -> "Trạng thái cập nhật"
    "fw_error", "fwerror" -> "Lỗi cập nhật"
    "fw_checksum", "fwchecksum" -> "Mã kiểm tra phần mềm"
    "fw_checksum_algorithm", "fwchecksumalgorithm" -> "Thuật toán kiểm tra"
    "fw_size", "fwsize" -> "Dung lượng phần mềm"
    "fw_tag", "fwtag" -> "Nhãn phần mềm"
    "target_fw_title", "targetfwtitle" -> "Phần mềm đích"
    "target_fw_version", "targetfwversion" -> "Phiên bản đích"
    "temp_sensor", "tempsensor" -> "Cảm biến nhiệt độ"
    "light_sensor", "lightsensor" -> "Cảm biến ánh sáng"
    "light_on_lux", "lightonlux" -> "Ngưỡng bật đèn"
    "light_off_lux", "lightofflux" -> "Ngưỡng tắt đèn"
    "fan_on_temp_c", "fanontempc" -> "Ngưỡng bật quạt"
    "fan_off_temp_c", "fanofftempc" -> "Ngưỡng tắt quạt"
    "thresholds_sync_status", "thresholdssyncstatus" -> "Đồng bộ ngưỡng"
    "active" -> "Trạng thái kết nối"
    "lastactivitytime", "last_activity_time" -> "Hoạt động gần nhất"
    "lastconnecttime", "last_connect_time" -> "Kết nối gần nhất"
    "lastdisconnecttime", "last_disconnect_time" -> "Ngắt kết nối gần nhất"
    "inactivityalarmtime", "inactivity_alarm_time" -> "Cảnh báo mất kết nối"
    "inactivitytimeout", "inactivity_timeout" -> "Thời gian chờ mất kết nối"
    "tls_enabled", "tlsenabled" -> "Kết nối bảo mật"
    "node_id", "nodeid" -> "Mã nút thiết bị"
    "role" -> "Vai trò thiết bị"
    "env" -> "Môi trường chạy"
    "tb_device_name", "tbdevicename" -> "Tên định danh thiết bị"
    "tb_device_id", "tbdeviceid" -> "Mã liên kết thiết bị"
    "auth_source", "authsource" -> "Nguồn xác thực"
    "mqtt_protocol", "mqttprotocol" -> "Giao thức kết nối"
    "mqtt_transport", "mqtttransport" -> "Kênh truyền dữ liệu"
    "certserialnumber", "cert_serial_number" -> "Số sê-ri chứng chỉ"
    "certcn", "cert_cn", "certificatecn", "certificate_cn" -> "Tên chung chứng chỉ"
    "certfingerprint", "cert_fingerprint" -> "Dấu vân tay chứng chỉ"
    "certexpiresat", "cert_expires_at" -> "Hạn chứng chỉ"
    "homeid", "home_id" -> "Mã nhà"
    "homename", "home_name" -> "Tên nhà"
    "ownerid", "owner_id" -> "Mã chủ nhà"
    "roomid", "room_id" -> "Mã phòng"
    "roomname", "room_name" -> "Tên phòng"
    "deviceid", "device_id" -> "Mã thiết bị"
    "devicename", "device_name" -> "Tên thiết bị"
    "devicetype", "device_type" -> "Loại thiết bị"
    "modelcode", "model_code" -> "Mã mẫu thiết bị"
    "serialnumber", "serial_number" -> "Số sê-ri"
    "clientid", "client_id" -> "Mã phiên kết nối"
    "provisioned", "isprovisioned", "is_provisioned" -> "Trạng thái kích hoạt"
    "provisionedat", "provisioned_at" -> "Thời điểm kích hoạt"
    "createdat", "created_at" -> "Ngày tạo"
    "updatedat", "updated_at" -> "Ngày cập nhật"
    "ip_address", "ipaddress", "ip" -> "Địa chỉ IP"
    "wifi_ssid", "wifissid", "ssid" -> "Mạng Wi-Fi"
    "rssi", "wifi_rssi", "wifirssi" -> "Cường độ tín hiệu"
    "uptime", "uptime_ms", "uptimems" -> "Thời gian hoạt động"
    "ota_package_id", "otapackageid" -> "Mã gói cập nhật"
    "manifest_hash", "manifesthash" -> "Mã kiểm tra cấu hình"
    else -> key.trim().replace('_', ' ')
}

private fun formatAttributeValue(key: String, raw: String): String {
    val trimmed = raw.trim()
    val lower = trimmed.lowercase(Locale.ROOT)
    when (key.trim().lowercase(Locale.ROOT)) {
        "active" -> return when (lower) {
            "true" -> "Trực tuyến"
            "false" -> "Ngoại tuyến"
            else -> trimmed
        }
        "tls_enabled", "tlsenabled" -> return when (lower) {
            "true" -> "Đã bật"
            "false" -> "Đã tắt"
            else -> trimmed
        }
        "thresholds_sync_status", "thresholdssyncstatus" -> return when (lower) {
            "applied" -> "Đã áp dụng"
            "synced", "ok" -> "Đã đồng bộ"
            "pending" -> "Đang đồng bộ"
            "failed", "error" -> "Lỗi đồng bộ"
            else -> trimmed
        }
        "role", "device_type", "devicetype" -> return when (lower) {
            "environment", "env" -> "Môi trường"
            "security", "sec" -> "An ninh"
            "other" -> "Khác"
            else -> trimmed
        }
        "env" -> return when (lower) {
            "real" -> "Thực tế"
            "simulation", "sim" -> "Mô phỏng"
            "dev", "development" -> "Thử nghiệm"
            "prod", "production" -> "Chính thức"
            else -> trimmed
        }
        "auth_source", "authsource" -> return when (lower) {
            "nvs_provisioned" -> "Đã kích hoạt trên thiết bị"
            "factory" -> "Mặc định nhà sản xuất"
            else -> trimmed.replace('_', ' ')
        }
        "mqtt_protocol", "mqttprotocol" -> return when (lower) {
            "wss", "tls", "mqtts" -> "Kết nối mã hóa bảo mật"
            "ws", "tcp" -> "Kết nối tiêu chuẩn"
            else -> trimmed
        }
        "mqtt_transport", "mqtttransport" -> return when (lower) {
            "thingsboard_v1" -> "Chuẩn hệ thống v1"
            else -> trimmed.replace('_', ' ')
        }
        "fw_state", "fwstate" -> return when (lower) {
            "updated" -> "Đã cập nhật"
            "installed" -> "Đã cài đặt"
            "idle" -> "Sẵn sàng"
            "downloading" -> "Đang tải xuống"
            "verified" -> "Đã xác thực"
            "failed" -> "Cập nhật thất bại"
            else -> trimmed
        }
        "lastactivitytime", "last_activity_time",
        "lastconnecttime", "last_connect_time",
        "lastdisconnecttime", "last_disconnect_time",
        "inactivityalarmtime", "inactivity_alarm_time" -> {
            val epochMs = trimmed.toLongOrNull()
            if (epochMs == 0L) return "Chưa có"
            if (epochMs != null && epochMs > 1_000_000_000_000L) {
                return formatDateTimeFriendly(Instant.ofEpochMilli(epochMs).toString())
            }
        }
        "inactivitytimeout", "inactivity_timeout", "uptime_ms", "uptimems" -> {
            val ms = trimmed.toLongOrNull()
            if (ms != null && ms > 0L) {
                return formatUptime(ms)
            }
        }
        "light_on_lux", "lightonlux", "light_off_lux", "lightofflux" -> {
            val v = trimmed.toDoubleOrNull()
            if (v != null && v.isFinite()) return formatLightLux(v)
        }
        "fan_on_temp_c", "fanontempc", "fan_off_temp_c", "fanofftempc" -> {
            val v = trimmed.toDoubleOrNull()
            if (v != null && v.isFinite()) return String.format(Locale.US, "%.1f °C", v)
        }
    }
    return when (lower) {
        "true" -> "Có"
        "false" -> "Không"
        else -> trimmed
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceScopeAttributesCard(
    deviceId: String,
    isSystemAdmin: Boolean,
    allowedScopes: List<TelemetryAttributeScope>,
    selectedScope: TelemetryAttributeScope,
    data: DeviceScopeAttributes?,
    isLoading: Boolean,
    errorMessage: String?,
    onExpandLoad: () -> Unit,
    onSelectScope: (TelemetryAttributeScope) -> Unit,
    onRetry: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    var expanded by remember(deviceId) { mutableStateOf(false) }

    val cardTitle = if (isSystemAdmin) {
        "Thông số kỹ thuật (Quản trị)"
    } else {
        "Thông số kỹ thuật"
    }
    val cardSubtitle = if (isSystemAdmin) {
        "Thuộc tính thiết bị, cấu hình & máy chủ"
    } else {
        "Nhấn để xem phiên bản & ngưỡng thiết bị"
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
                    .clickable {
                        val nextExpanded = !expanded
                        expanded = nextExpanded
                        if (nextExpanded) {
                            onExpandLoad()
                        }
                    }
                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    .padding(SpacingTokens.md),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = scheme.primary
                    )
                    Column {
                        Text(
                            text = cardTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface
                        )
                        Text(
                            text = cardSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    if (expanded && isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (expanded) "Thu gọn" else "Mở rộng",
                        tint = scheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = SpacingTokens.md,
                            end = SpacingTokens.md,
                            bottom = SpacingTokens.md
                        ),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                ) {
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))

                    if (allowedScopes.size > 1) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                        ) {
                            allowedScopes.forEach { scope ->
                                FilterChip(
                                    selected = selectedScope == scope,
                                    onClick = { onSelectScope(scope) },
                                    label = { Text(scope.friendlyScopeLabel()) },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                )
                            }
                        }
                    }

                    val rawAttrs = data?.attributes.orEmpty()
                    val attrs = remember(rawAttrs, isSystemAdmin) {
                        val fwVer = rawAttrs["firmware_version"]?.trim()
                        rawAttrs.filterKeys { key ->
                            if (!isSystemAdmin && isOwnerHiddenAttributeKey(key)) return@filterKeys false
                            if (key.equals("current_fw_version", ignoreCase = true) &&
                                !fwVer.isNullOrEmpty() &&
                                rawAttrs[key]?.trim() == fwVer
                            ) {
                                return@filterKeys false
                            }
                            true
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)) {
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
                    }

                    when {
                        attrs.isEmpty() && isLoading -> {
                            Text(
                                text = "Đang tải thông số kỹ thuật…",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        attrs.isEmpty() && errorMessage.isNullOrBlank() -> {
                            Text(
                                text = "Không có thông số trong mục ${selectedScope.friendlyScopeLabel()}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        attrs.isNotEmpty() -> {
                            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)) {
                                attrs.entries.sortedBy { friendlyAttributeLabel(it.key) }.forEachIndexed { idx, (key, value) ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = friendlyAttributeLabel(key),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.onSurfaceVariant,
                                            modifier = Modifier.weight(0.48f)
                                        )
                                        Spacer(modifier = Modifier.width(SpacingTokens.sm))
                                        Text(
                                            text = formatAttributeValue(key, value),
                                            style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                            fontWeight = FontWeight.Medium,
                                            color = scheme.onSurface,
                                            textAlign = TextAlign.End,
                                            modifier = Modifier.weight(0.52f)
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
    }
}
