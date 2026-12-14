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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.domain.model.ConnectionStatus
import vn.edu.hust.smarthome.domain.model.DeviceType
import vn.edu.hust.smarthome.ui.components.ConnectivityBanner
import vn.edu.hust.smarthome.ui.components.DeviceSummaryCard
import vn.edu.hust.smarthome.ui.components.EmptyStateCard
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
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
                        Text(stringResource(R.string.ui_nav_devices))
                        if (uiState.totalElements > 0 || uiState.devices.isNotEmpty()) {
                            Text(
                                text = "Hiển thị ${uiState.devices.size} / ${uiState.totalElements} thiết bị",
                                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::loadFirstPage,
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (uiState.canCreateDevice) {
                ExtendedFloatingActionButton(
                    onClick = viewModel::openCreateDialog,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Thêm thiết bị") },
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                )
            }
        }
    ) { innerPadding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 310.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = SpacingTokens.md,
                end = SpacingTokens.md,
                top = SpacingTokens.xs,
                bottom = 88.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
        ) {
            // Search & Filter Controls Header (Full Span)
            item(
                key = "filters_header",
                span = { GridItemSpan(maxLineSpan) }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    if (user != null && (user.homes.size > 1 || user.isSystemAdmin)) {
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
                            user.homes.forEach { h ->
                                FilterChip(
                                    selected = uiState.selectedHomeId == h.homeId,
                                    onClick = { viewModel.selectHome(h.homeId) },
                                    label = { Text(h.homeName) },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                )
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
                            onClick = {
                                viewModel.setDeviceTypeFilter(null)
                                viewModel.setConnectionStatusFilter(null)
                            },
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
                            selected = uiState.filterConnectionStatus == ConnectionStatus.ONLINE,
                            onClick = {
                                viewModel.setConnectionStatusFilter(
                                    if (uiState.filterConnectionStatus == ConnectionStatus.ONLINE) null
                                    else ConnectionStatus.ONLINE
                                )
                            },
                            label = { Text("Đang hoạt động") },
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

                    if (uiState.knownRooms.isNotEmpty() || uiState.filterRoomId != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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
                                label = { Text("Tất cả phòng") },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            )
                            uiState.knownRooms.forEach { room ->
                                val rId = room.roomId ?: return@forEach
                                FilterChip(
                                    selected = uiState.filterRoomId == rId,
                                    onClick = {
                                        viewModel.setRoomFilter(
                                            if (uiState.filterRoomId == rId) null else rId
                                        )
                                    },
                                    label = { Text(room.displayName) },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                )
                            }
                            if (uiState.filterRoomId != null &&
                                uiState.knownRooms.none { it.roomId == uiState.filterRoomId }
                            ) {
                                FilterChip(
                                    selected = true,
                                    onClick = { viewModel.setRoomFilter(null) },
                                    label = { Text("Phòng đã chọn ✕") },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                )
                            }
                        }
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
                                description = "Tài khoản @${user.username} chưa được thêm vào ngôi nhà nào. Hãy nhờ Chủ nhà thêm bạn vào nhà để bắt đầu sử dụng.",
                                supportingMetadata = "Mã tài khoản: #${user.id}",
                                actionLabel = stringResource(R.string.ui_dashboard_refresh_profile),
                                onAction = viewModel::loadFirstPage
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
                                } else if (uiState.canCreateDevice) {
                                    "Nhấn nút \"Thêm thiết bị\" ở góc dưới để thêm thiết bị thông minh mới."
                                } else {
                                    "Ngôi nhà này hiện chưa có thiết bị nào được thêm vào."
                                },
                                actionLabel = if (uiState.hasActiveFilters) "Xóa bộ lọc" else null,
                                onAction = if (uiState.hasActiveFilters) viewModel::clearAllFilters else null
                            )
                        }
                    }
                }
                else -> {
                    items(
                        items = uiState.devices,
                        key = { it.id }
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

    if (uiState.createForm.isOpen) {
        CreateDeviceDialog(
            form = uiState.createForm,
            isHomeIdEditable = user?.isSystemAdmin == true,
            onUpdate = viewModel::updateCreateForm,
            onDismiss = viewModel::closeCreateDialog,
            onSubmit = viewModel::submitCreateDevice
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateDeviceDialog(
    form: CreateDeviceFormState,
    isHomeIdEditable: Boolean,
    onUpdate: ((CreateDeviceFormState) -> CreateDeviceFormState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!form.isSubmitting) onDismiss() },
        title = { Text("Thêm thiết bị mới") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                if (form.generalError != null) {
                    ErrorStateCard(
                        error = form.generalError,
                        canRetry = false
                    )
                }

                // Basic consumer fields first
                OutlinedTextField(
                    value = form.name,
                    onValueChange = { v ->
                        onUpdate { it.copy(name = v, fieldErrors = it.fieldErrors - "name") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Tên thiết bị") },
                    placeholder = { Text("Ví dụ: Cảm biến phòng khách") },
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
                        onClick = {
                            onUpdate { it.copy(deviceType = DeviceType.ENVIRONMENT) }
                        },
                        label = { Text("Cảm biến môi trường") },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                    FilterChip(
                        selected = form.deviceType == DeviceType.SECURITY,
                        onClick = {
                            onUpdate { it.copy(deviceType = DeviceType.SECURITY) }
                        },
                        label = { Text("Thiết bị an ninh") },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                }

                OutlinedTextField(
                    value = form.id,
                    onValueChange = { v ->
                        onUpdate { it.copy(id = v, fieldErrors = it.fieldErrors - "id") }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Mã thiết bị") },
                    placeholder = { Text("Ví dụ: phong-khach-01") },
                    isError = form.fieldErrors.containsKey("id"),
                    supportingText = form.fieldErrors["id"]?.let { m -> { Text(m) } }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    OutlinedTextField(
                        value = form.homeIdText,
                        onValueChange = { v ->
                            onUpdate { it.copy(homeIdText = v, fieldErrors = it.fieldErrors - "home_id") }
                        },
                        enabled = isHomeIdEditable || form.homeIdText.isBlank(),
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Mã ngôi nhà") },
                        isError = form.fieldErrors.containsKey("home_id"),
                        supportingText = form.fieldErrors["home_id"]?.let { m -> { Text(m) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = form.roomIdText,
                        onValueChange = { v ->
                            onUpdate { it.copy(roomIdText = v, fieldErrors = it.fieldErrors - "room_id") }
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Mã phòng (tùy chọn)") },
                        isError = form.fieldErrors.containsKey("room_id"),
                        supportingText = form.fieldErrors["room_id"]?.let { m -> { Text(m) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }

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
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Thêm thiết bị")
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
