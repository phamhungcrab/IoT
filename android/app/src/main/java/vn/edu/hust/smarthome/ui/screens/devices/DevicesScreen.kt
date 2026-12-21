package vn.edu.hust.smarthome.ui.screens.devices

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items as lazyRowItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.core.ble.BleProvisioningClient
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DerivedRoomSummary
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.ui.components.ConnectivityBanner
import vn.edu.hust.smarthome.ui.components.DeviceSummaryCard
import vn.edu.hust.smarthome.ui.components.EmptyStateCard
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.components.RealtimeStatusBadge
import vn.edu.hust.smarthome.ui.components.SkeletonCardList
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DevicesScreen(
    viewModel: DevicesViewModel,
    onOpenDeviceDetail: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val snackbarHostState = remember { SnackbarHostState() }
    val user = uiState.user
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val bleProbe = remember(context) { BleProvisioningClient(context.applicationContext) }
    var bleStateVersion by remember { mutableIntStateOf(0) }
    val bleAvailable = remember(bleProbe) { bleProbe.isBluetoothSupported() }
    val hasBlePermissions = remember(bleProbe, bleStateVersion, uiState.provisionWizard.isOpen) {
        bleProbe.hasBlePermissions()
    }
    val isBluetoothEnabled = remember(bleProbe, bleStateVersion, uiState.provisionWizard.isOpen) {
        bleProbe.isBluetoothEnabled()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bleStateVersion++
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
                        Text(stringResource(R.string.ui_nav_devices))
                        if (uiState.totalElements > 0 || uiState.devices.isNotEmpty()) {
                            val totalDisplay = maxOf(uiState.totalElements, uiState.devices.size.toLong())
                            Text(
                                text = "Hiển thị ${uiState.devices.size} / $totalDisplay thiết bị",
                                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    if (uiState.canAddDevice) {
                        FilledTonalButton(
                            onClick = viewModel::openProvisionWizard,
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Thêm thiết bị")
                        }
                    }
                    IconButton(
                        onClick = viewModel::refreshProfileAndDevices,
                        modifier = Modifier.defaultMinSize(
                            minWidth = SpacingTokens.TouchMin,
                            minHeight = SpacingTokens.TouchMin
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Làm mới danh sách thiết bị"
                        )
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = uiState.isLoading && uiState.devices.isNotEmpty(),
            onRefresh = viewModel::refreshProfileAndDevices,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 310.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = SpacingTokens.md,
                end = SpacingTokens.md,
                top = SpacingTokens.xs,
                bottom = SpacingTokens.xl
            ),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
        ) {
            // Search & Room/Status Filter Controls Header (Full Span)
            item(
                key = "filters_header",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    RealtimeStatusBadge(
                        state = uiState.wsConnectionState,
                        autoRefreshEnabled = true
                    )
                    val homesList = uiState.availableHomes.distinctBy { it.homeId }
                    if (user != null && (homesList.size > 1 || (user.isSystemAdmin && homesList.isNotEmpty()))) {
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
                            homesList.forEach { h ->
                                FilterChip(
                                    selected = uiState.selectedHomeId == h.homeId,
                                    onClick = { viewModel.selectHome(h.homeId) },
                                    label = { Text(h.homeName) },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                )
                            }
                        }
                    }

                    // Room filter chips in a compact single-row horizontal scrollable LazyRow
                    if (uiState.knownRooms.isNotEmpty() || uiState.filterRoomId != null) {
                        val orderedRooms = remember(uiState.knownRooms) {
                            uiState.knownRooms
                                .filter { it.roomId != null }
                                .distinctBy { it.roomId }
                                .sortedWith(
                                    compareByDescending<DerivedRoomSummary> { it.totalDevices > 0 }
                                        .thenBy { it.displayName.lowercase() }
                                )
                        }
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item(key = "room_filter_all") {
                                FilterChip(
                                    selected = uiState.filterRoomId == null,
                                    onClick = { viewModel.setRoomFilter(null) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.MeetingRoom,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = "Tất cả phòng",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                )
                            }
                            lazyRowItems(
                                items = orderedRooms,
                                key = { "room_filter_${it.roomId}" }
                            ) { room ->
                                val rId = room.roomId ?: return@lazyRowItems
                                FilterChip(
                                    selected = uiState.filterRoomId == rId,
                                    onClick = {
                                        viewModel.setRoomFilter(
                                            if (uiState.filterRoomId == rId) null else rId
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = room.displayName,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                )
                            }
                            if (uiState.filterRoomId != null &&
                                orderedRooms.none { it.roomId == uiState.filterRoomId }
                            ) {
                                item(key = "room_filter_selected_fallback") {
                                    FilterChip(
                                        selected = true,
                                        onClick = { viewModel.setRoomFilter(null) },
                                        label = {
                                            Text(
                                                text = "Phòng đã chọn ✕",
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = uiState.keyword,
                        onValueChange = viewModel::onKeywordChanged,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Tìm thiết bị theo tên hoặc phòng…") },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            if (uiState.keyword.isNotEmpty()) {
                                IconButton(
                                    onClick = { viewModel.onKeywordChanged("") },
                                    modifier = Modifier.defaultMinSize(
                                        minWidth = SpacingTokens.TouchMin,
                                        minHeight = SpacingTokens.TouchMin
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Xóa từ khóa tìm kiếm"
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = { viewModel.submitSearchNow() }
                        )
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                    ) {
                        FilterChip(
                            selected = uiState.filterDeviceType == null &&
                                uiState.filterConnectionStatus == null,
                            onClick = viewModel::clearTypeAndStatusFilters,
                            label = { Text("Tất cả") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = uiState.filterDeviceType == DeviceType.ENVIRONMENT,
                            onClick = {
                                viewModel.setDeviceTypeFilter(
                                    if (uiState.filterDeviceType == DeviceType.ENVIRONMENT) null
                                    else DeviceType.ENVIRONMENT
                                )
                            },
                            label = { Text("Môi trường") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = uiState.filterDeviceType == DeviceType.SECURITY,
                            onClick = {
                                viewModel.setDeviceTypeFilter(
                                    if (uiState.filterDeviceType == DeviceType.SECURITY) null
                                    else DeviceType.SECURITY
                                )
                            },
                            label = { Text("An ninh") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = uiState.filterDeviceType == DeviceType.OTHER,
                            onClick = {
                                viewModel.setDeviceTypeFilter(
                                    if (uiState.filterDeviceType == DeviceType.OTHER) null
                                    else DeviceType.OTHER
                                )
                            },
                            label = { Text("Thiết bị khác") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = uiState.filterConnectionStatus == ConnectionStatus.ONLINE,
                            onClick = {
                                viewModel.setConnectionStatusFilter(
                                    if (uiState.filterConnectionStatus == ConnectionStatus.ONLINE) null
                                    else ConnectionStatus.ONLINE
                                )
                            },
                            label = { Text("Trực tuyến") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                        FilterChip(
                            selected = uiState.filterConnectionStatus == ConnectionStatus.OFFLINE,
                            onClick = {
                                viewModel.setConnectionStatusFilter(
                                    if (uiState.filterConnectionStatus == ConnectionStatus.OFFLINE) null
                                    else ConnectionStatus.OFFLINE
                                )
                            },
                            label = { Text("Ngoại tuyến") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                    }

                    if (uiState.hasActiveFilters) {
                        TextButton(
                            onClick = viewModel::clearAllFilters,
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Xóa bộ lọc")
                        }
                    }
                }
            }

            if ((uiState.error is AppError.Offline || uiState.error is AppError.Timeout) &&
                uiState.devices.isNotEmpty()
            ) {
                item(
                    key = "offline_banner",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                    ConnectivityBanner(
                        message = "Kết nối mạng không ổn định. Đang hiển thị danh sách gần nhất.",
                        onRetry = viewModel::loadFirstPage
                    )
                }
            }

            when {
                uiState.isLoading && uiState.devices.isEmpty() -> {
                    item(
                        key = "loading_skeleton",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        SkeletonCardList(count = 3)
                    }
                }
                uiState.error != null && uiState.devices.isEmpty() -> {
                    item(
                        key = "error_card",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        ErrorStateCard(
                            error = uiState.error!!,
                            canRetry = uiState.canRetry,
                            onRetry = viewModel::loadFirstPage
                        )
                    }
                }
                uiState.devices.isEmpty() -> {
                    item(
                        key = "empty_devices",
                        span = { GridItemSpan(maxLineSpan) }
                    ) {
                        val isNoHomeAssigned = !uiState.hasActiveFilters &&
                            user != null &&
                            user.homes.isEmpty() &&
                            !user.isSystemAdmin

                        if (isNoHomeAssigned) {
                            EmptyStateCard(
                                icon = Icons.Default.Home,
                                title = stringResource(R.string.ui_dashboard_no_home_title),
                                description = "Tài khoản @${user.username} chưa tham gia nhà nào. Hãy nhập mã mời hoặc nhờ Chủ nhà thêm bạn để bắt đầu sử dụng.",
                                actionLabel = stringResource(R.string.ui_dashboard_refresh_profile),
                                onAction = viewModel::refreshProfileAndDevices
                            )
                        } else {
                            EmptyStateCard(
                                icon = Icons.Default.Sensors,
                                title = if (uiState.hasActiveFilters) {
                                    "Không tìm thấy thiết bị phù hợp"
                                } else {
                                    "Chưa có thiết bị nào"
                                },
                                description = if (uiState.hasActiveFilters) {
                                    "Hãy thử từ khóa khác hoặc bỏ bớt bộ lọc đang chọn."
                                } else if (uiState.canAddDevice) {
                                    "Nhấn \"Thêm thiết bị\" để cài đặt và kết nối thiết bị mới vào nhà."
                                } else {
                                    "Các thiết bị trong nhà sẽ tự động hiển thị tại đây."
                                },
                                actionLabel = when {
                                    uiState.hasActiveFilters -> "Xóa bộ lọc"
                                    uiState.canAddDevice -> "Thêm thiết bị"
                                    else -> null
                                },
                                onAction = when {
                                    uiState.hasActiveFilters -> viewModel::clearAllFilters
                                    uiState.canAddDevice -> viewModel::openProvisionWizard
                                    else -> null
                                }
                            )
                        }
                    }
                }
                else -> {
                    val uniqueDevices = uiState.devices.distinctBy { it.id }
                    items(
                        items = uniqueDevices,
                        key = { "device_grid_${it.id}" }
                    ) { device ->
                        DeviceSummaryCard(
                            device = device,
                            onClick = { onOpenDeviceDetail(device.id) }
                        )
                    }

                    if (uiState.loadMoreError != null) {
                        item(
                            key = "load_more_error",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            ErrorStateCard(
                                error = uiState.loadMoreError!!,
                                onRetry = viewModel::loadNextPage
                            )
                        }
                    }

                    if (uiState.hasNext) {
                        item(
                            key = "load_more_btn",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            FilledTonalButton(
                                onClick = viewModel::loadNextPage,
                                enabled = !uiState.isLoadingMore,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                if (uiState.isLoadingMore) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                    Text("Đang tải thêm…")
                                } else {
                                    Text(stringResource(R.string.ui_action_load_more))
                                }
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (uiState.provisionWizard.isOpen) {
        ProvisionDeviceWizardDialog(
            wizard = uiState.provisionWizard,
            writableHomes = uiState.writableHomes,
            roomsForTargetHome = uiState.wizardRooms,
            bleAvailable = bleAvailable,
            hasBlePermissions = hasBlePermissions,
            isBluetoothEnabled = isBluetoothEnabled,
            onSelectHome = viewModel::selectWizardTargetHome,
            onSelectMode = viewModel::setWizardMode,
            onUpdateSerial = viewModel::updateWizardSerial,
            onOpenQrScanner = { viewModel.setQrScannerOpen(true) },
            onCloseQrScanner = { viewModel.setQrScannerOpen(false) },
            onQrParsed = viewModel::onQrPayloadScanned,
            onRequestChallenge = viewModel::requestProvisionChallenge,
            onGoToStep = viewModel::goToWizardStep,
            onUpdateDeviceName = viewModel::updateWizardDeviceName,
            onSelectRoom = viewModel::selectWizardRoom,
            onPastePayloadJson = viewModel::pasteDeviceAttestationJson,
            onToggleManualFields = viewModel::toggleWizardManualFields,
            onUpdateManualField = viewModel::updateWizardManualFields,
            onStartBleScan = {
                bleStateVersion++
                viewModel.startBleScan()
            },
            onStopBleScan = viewModel::stopBleScan,
            onConnectAndAttestBle = viewModel::connectAndAttestBle,
            onUpdateWifiSsid = viewModel::updateWizardWifiSsid,
            onUpdateWifiPassword = viewModel::updateWizardWifiPassword,
            onRegisterAndSendBleConfig = viewModel::registerAndSendBleConfig,
            onBlePermissionResult = { bleStateVersion++ },
            onSubmitRegister = viewModel::submitRegisterDeviceX509,
            onDismiss = viewModel::closeProvisionWizard,
            onCopiedFeedback = viewModel::showSnackbar
        )
    }

    uiState.issuedCredentials?.let { (devName, creds) ->
        IssuedDeviceTokenDialog(
            title = "Đã thêm thiết bị thành công",
            deviceLabel = devName.ifBlank { creds.serialNumber },
            accessToken = creds.accessToken,
            mqttEndpoint = "${creds.mqttHost}:${creds.mqttPort}",
            onDismiss = viewModel::dismissIssuedCredentials,
            onCopiedFeedback = viewModel::showSnackbar
        )
    }
}
