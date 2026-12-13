package vn.edu.hust.smarthome.ui.screens.homes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.ui.components.EmptyStateCard
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.components.HomeRoleBadge
import vn.edu.hust.smarthome.ui.components.HonestyNoticeCard
import vn.edu.hust.smarthome.ui.components.SkeletonCardList
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomesRoomsScreen(
    viewModel: HomesRoomsViewModel,
    onFilterDevicesByRoom: (Long?) -> Unit,
    onOpenAllDevices: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val user = uiState.user

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ui_nav_homes)) },
                actions = {
                    IconButton(
                        onClick = viewModel::refreshHomesAndRooms,
                        modifier = Modifier.defaultMinSize(
                            minWidth = SpacingTokens.TouchMin,
                            minHeight = SpacingTokens.TouchMin
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Làm mới Nhà & Phòng"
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
            item(key = "honest_v1_notice") {
                HonestyNoticeCard(
                    badgeTitle = stringResource(R.string.ui_honesty_homes_v1_badge),
                    description = stringResource(R.string.ui_honesty_homes_v1_desc)
                )
            }

            if (uiState.error != null) {
                item(key = "error_card") {
                    ErrorStateCard(
                        error = uiState.error!!,
                        onRetry = viewModel::refreshHomesAndRooms
                    )
                }
            }

            item(key = "homes_header") {
                Text(
                    text = "Danh sách Nhà của bạn (${uiState.homes.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
            }

            if (uiState.homes.isEmpty()) {
                if (user?.isSystemAdmin == true) {
                    item(key = "admin_global_access") {
                        EmptyStateCard(
                            icon = Icons.Default.AdminPanelSettings,
                            title = "Quyền Quản trị hệ thống toàn cục (ROLE_ADMIN)",
                            description = "Tài khoản ROLE_ADMIN có toàn quyền giám sát và quản trị thiết bị trên toàn bộ các Nhà trong hệ thống mà không cần gán thành viên riêng lẻ vào danh sách homes.",
                            supportingMetadata = "Admin ID: ${user.id}  •  Username: @${user.username}",
                            actionLabel = "Xem toàn bộ Thiết bị",
                            onAction = onOpenAllDevices
                        )
                    }
                } else {
                    item(key = "empty_homes") {
                        EmptyStateCard(
                            icon = Icons.Default.Home,
                            title = stringResource(R.string.ui_dashboard_no_home_title),
                            description = stringResource(R.string.ui_dashboard_no_home_desc),
                            supportingMetadata = user?.let { "User ID: ${it.id}  •  Username: @${it.username}" },
                            actionLabel = stringResource(R.string.ui_dashboard_refresh_profile),
                            onAction = viewModel::refreshHomesAndRooms
                        )
                    }
                }
            } else {
                items(
                    items = uiState.homes,
                    key = { it.homeId }
                ) { home ->
                    val isSelected = uiState.selectedHomeId == home.homeId
                    Card(
                        shape = CornerTokens.Card,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                scheme.primaryContainer.copy(alpha = 0.3f)
                            } else {
                                scheme.surfaceContainerLowest
                            }
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) scheme.primary else scheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = home.homeName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = scheme.onSurface
                                    )
                                    Text(
                                        text = "Home ID: #${home.homeId}",
                                        style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                        color = scheme.onSurfaceVariant
                                    )
                                }
                                HomeRoleBadge(role = home.homeRole)
                            }

                            val permSummary = when {
                                home.canDeleteDevices ->
                                    "Quyền hạn: Xem telemetry, Thêm/Sửa/Gán phòng và Xóa thiết bị."
                                home.canWriteDevices ->
                                    "Quyền hạn: Xem telemetry, Thêm/Sửa/Gán phòng thiết bị (không được Xóa)."
                                else ->
                                    "Quyền hạn: Chỉ xem danh sách thiết bị và dữ liệu cảm biến (Read-Only)."
                            }
                            Text(
                                text = permSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )

                            if (isSelected) {
                                FilledTonalButton(
                                    onClick = {},
                                    enabled = false,
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Đang là Nhà hiện tại")
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.selectActiveHome(home.homeId) },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                ) {
                                    Text("Chọn làm Nhà hiện tại")
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.homes.isNotEmpty() || user?.isSystemAdmin == true) {
                item(key = "rooms_header") {
                    Text(
                        text = "Phòng suy diễn từ Thiết bị (${uiState.derivedRooms.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                }

                when {
                    uiState.isLoadingRooms -> {
                        item(key = "rooms_loading") {
                            SkeletonCardList(count = 2)
                        }
                    }
                    uiState.derivedRooms.isEmpty() -> {
                        item(key = "rooms_empty") {
                            EmptyStateCard(
                                icon = Icons.Default.MeetingRoom,
                                title = "Chưa có dữ liệu Phòng từ thiết bị",
                                description = "Khi các thiết bị trong Nhà được gán room_id / room_name, danh sách Phòng sẽ tự động tổng hợp tại đây."
                            )
                        }
                    }
                    else -> {
                        items(
                            items = uiState.derivedRooms,
                            key = { it.roomId ?: -1L }
                        ) { room ->
                            Card(
                                onClick = {
                                    if (room.roomId != null) {
                                        onFilterDevicesByRoom(room.roomId)
                                    } else {
                                        onOpenAllDevices()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = SpacingTokens.TouchMin),
                                shape = CornerTokens.Card,
                                colors = CardDefaults.cardColors(
                                    containerColor = scheme.surfaceContainerLowest
                                ),
                                border = BorderStroke(1.dp, scheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(SpacingTokens.md),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MeetingRoom,
                                            contentDescription = null,
                                            tint = scheme.primary
                                        )
                                        Column {
                                            Text(
                                                text = room.displayName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = scheme.onSurface
                                            )
                                            Text(
                                                text = if (room.roomId != null) {
                                                    "Room ID: #${room.roomId} • Chạm để lọc thiết bị"
                                                } else {
                                                    "Thiết bị chưa gán vào phòng cụ thể • Chạm để xem"
                                                },
                                                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                                color = scheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${room.onlineDevices}/${room.totalDevices} Online",
                                        style = MaterialTheme.typography.labelLarge.tabularFigures(),
                                        color = scheme.primary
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
