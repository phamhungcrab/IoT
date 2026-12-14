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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import vn.edu.hust.smarthome.ui.components.SkeletonCardList
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomesRoomsScreen(
    viewModel: HomesRoomsViewModel,
    onFilterDevicesByRoom: (Long?) -> Unit,
    onOpenAllDevices: () -> Unit,
    onNavigateBack: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val user = uiState.user

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (onNavigateBack != null) {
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
                    }
                },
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
                            contentDescription = "Tải lại Nhà & Phòng"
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
                    text = "Ngôi nhà của tôi",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
            }

            if (uiState.homes.isEmpty()) {
                if (user?.isSystemAdmin == true) {
                    item(key = "homeowner_global_access") {
                        EmptyStateCard(
                            icon = Icons.Default.Home,
                            title = "Chủ nhà • Quản lý ngôi nhà thông minh",
                            description = "Bạn đang đăng nhập với quyền Chủ nhà và có thể điều khiển, theo dõi toàn bộ thiết bị trong các phòng.",
                            actionLabel = "Xem danh sách thiết bị",
                            onAction = onOpenAllDevices
                        )
                    }
                } else {
                    item(key = "empty_homes") {
                        EmptyStateCard(
                            icon = Icons.Default.Home,
                            title = stringResource(R.string.ui_dashboard_no_home_title),
                            description = user?.let {
                                "Tài khoản @${it.username} chưa được thêm vào ngôi nhà nào. Hãy nhờ Chủ nhà thêm bạn vào nhà để bắt đầu sử dụng."
                            } ?: "Bạn chưa tham gia ngôi nhà nào.",
                            supportingMetadata = user?.let { "Mã tài khoản: #${it.id}" },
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
                                Text(
                                    text = home.homeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = scheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                HomeRoleBadge(role = home.homeRole)
                            }

                            val permSummary = when {
                                home.canDeleteDevices ->
                                    "Bạn có thể quản lý tất cả thiết bị và phòng trong ngôi nhà này."
                                home.canWriteDevices ->
                                    "Bạn có thể thêm, chỉnh sửa và sắp xếp thiết bị trong nhà."
                                else ->
                                    "Bạn có thể theo dõi trạng thái các thiết bị trong nhà."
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
                                    Text("Đang chọn")
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.selectActiveHome(home.homeId) },
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                ) {
                                    Text("Chọn ngôi nhà này")
                                }
                            }
                        }
                    }
                }
            }

            if (uiState.homes.isNotEmpty() || user?.isSystemAdmin == true) {
                item(key = "rooms_header") {
                    Text(
                        text = "Phòng trong nhà (${uiState.derivedRooms.size})",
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
                                title = "Chưa có phòng nào",
                                description = "Khi các thiết bị trong nhà được sắp xếp vào từng phòng, danh sách phòng sẽ hiển thị tại đây."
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
                                                text = "Chạm để xem thiết bị trong phòng",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = scheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                    Text(
                                        text = "${room.onlineDevices}/${room.totalDevices} hoạt động",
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
