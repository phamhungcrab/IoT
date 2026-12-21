package vn.edu.hust.smarthome.ui.screens.homes

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.domain.model.JoinRequestStatus
import vn.edu.hust.smarthome.ui.components.EmptyStateCard
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.components.HomeRoleBadge
import vn.edu.hust.smarthome.ui.components.SkeletonCardList
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens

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
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val user = uiState.user
    var roomsSectionExpanded by rememberSaveable(uiState.selectedHomeId) { mutableStateOf(true) }
    var showAllRooms by rememberSaveable(uiState.selectedHomeId) { mutableStateOf(false) }
    var membersSectionExpanded by rememberSaveable(uiState.selectedHomeId) { mutableStateOf(true) }
    var showAllMembers by rememberSaveable(uiState.selectedHomeId) { mutableStateOf(false) }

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
                    if (user?.isSystemAdmin == true) {
                        FilledTonalButton(
                            onClick = viewModel::openCreateHomeDialog,
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tạo nhà")
                        }
                    }
                    IconButton(
                        onClick = viewModel::refreshHomesAndRooms,
                        enabled = !uiState.isRefreshingProfile,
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
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        val isPullRefreshing = uiState.isRefreshingProfile ||
            (uiState.isLoadingHomeData && uiState.activeHomeDetail != null)
        PullToRefreshBox(
            isRefreshing = isPullRefreshing,
            onRefresh = viewModel::refreshHomesAndRooms,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
        ) {
            if (uiState.error != null) {
                item(key = "homes_error_card") {
                    ErrorStateCard(
                        error = uiState.error!!,
                        onRetry = viewModel::refreshHomesAndRooms
                    )
                }
            }

            // 1. Join Home Section (Strictly for ROLE_USER; hidden for ROLE_ADMIN per #110)
            if (uiState.isResidentUser) {
                val showJoinCard = uiState.homes.isEmpty() || uiState.showJoinSectionWhenHasHome
                if (showJoinCard) {
                    item(key = "join_home_form_card") {
                        JoinHomeByInviteCodeCard(
                            inviteCode = uiState.inviteCodeInput,
                            joinMessage = uiState.joinMessageInput,
                            lookupPreview = uiState.lookupPreview,
                            isLookingUp = uiState.isLookingUpHome,
                            isSubmitting = uiState.isSubmittingJoinRequest,
                            errorMessage = uiState.joinSectionError,
                            onUpdateInviteCode = viewModel::updateInviteCodeInput,
                            onUpdateMessage = viewModel::updateJoinMessageInput,
                            onLookupHome = viewModel::lookupHomeByInviteCode,
                            onSubmitJoin = viewModel::submitJoinRequestByCode,
                            onCollapse = if (uiState.homes.isNotEmpty()) {
                                { viewModel.toggleJoinSection(false) }
                            } else {
                                null
                            }
                        )
                    }
                } else {
                    val pendingJoinCount = uiState.myJoinRequests.count {
                        it.status == JoinRequestStatus.PENDING
                    }
                    item(key = "join_other_home_button") {
                        OutlinedButton(
                            onClick = { viewModel.toggleJoinSection(true) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GroupAdd,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(SpacingTokens.xs))
                            Text(
                                if (pendingJoinCount > 0) {
                                    "Tham gia nhà khác ($pendingJoinCount chờ duyệt)"
                                } else {
                                    "Tham gia nhà khác bằng mã mời"
                                }
                            )
                        }
                    }
                }

                val uniqueMyReqs = uiState.myJoinRequests.distinctBy { it.id }
                if (uniqueMyReqs.isNotEmpty() && (uiState.homes.isEmpty() || uiState.showJoinSectionWhenHasHome)) {
                    item(key = "my_join_requests_header") {
                        Text(
                            text = "Yêu cầu đã gửi của tôi (${uniqueMyReqs.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface
                        )
                    }
                    items(
                        items = uniqueMyReqs,
                        key = { "my_join_req_${it.id}" }
                    ) { req ->
                        MySentJoinRequestCard(
                            request = req,
                            isBusy = uiState.isActionBusy,
                            onCancel = { viewModel.cancelMyJoinRequest(req.id) }
                        )
                    }
                }
            }

            // 2. Homes Selector / Empty State
            val uniqueHomes = uiState.homes.distinctBy { it.homeId }
            if (uniqueHomes.isEmpty()) {
                when {
                    (user == null || user.isSystemAdmin) &&
                        (uiState.isLoadingHomeData || uiState.isRefreshingProfile) -> {
                        item(key = "homes_initial_loading") {
                            SkeletonCardList(count = 2)
                        }
                    }
                    user?.isSystemAdmin == true && uiState.error == null -> {
                        item(key = "system_admin_empty_homes") {
                            EmptyStateCard(
                                icon = Icons.Default.Home,
                                title = "Chưa có nhà nào trên hệ thống",
                                description = "Nhấn \"Tạo nhà\" để tạo nhà mới và gán tài khoản Chủ nhà.",
                                actionLabel = "Tạo nhà mới",
                                onAction = viewModel::openCreateHomeDialog
                            )
                        }
                    }
                }
            } else {
                if (uniqueHomes.size > 1) {
                    item(key = "homes_selector_header") {
                        Text(
                            text = "Danh sách nhà (${uniqueHomes.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface
                        )
                    }
                    items(
                        items = uniqueHomes,
                        key = { "home_card_${it.homeId}" }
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(SpacingTokens.md),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = home.homeName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = scheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    HomeRoleBadge(role = home.homeRole)
                                }
                                if (isSelected) {
                                    FilledTonalButton(
                                        onClick = {},
                                        enabled = false,
                                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Đang chọn")
                                    }
                                } else {
                                    Button(
                                        onClick = { viewModel.selectActiveHome(home.homeId) },
                                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                    ) {
                                        Text("Chọn")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Active Home Management (Info, Invite Code, Join Requests, Members, Rooms)
            val activeHomeId = uiState.selectedHomeId
            if (activeHomeId != null &&
                (uniqueHomes.any { it.homeId == activeHomeId } || uiState.activeHomeDetail != null)
            ) {
                val activeHomeFallbackName = uniqueHomes
                    .find { it.homeId == activeHomeId }?.homeName ?: "Nhà của tôi"

                item(key = "active_home_management_card") {
                    ActiveHomeManagementCard(
                        homeNameFallback = activeHomeFallbackName,
                        detail = uiState.activeHomeDetail,
                        canManageHome = uiState.canManageActiveHome,
                        isResidentUser = uiState.isResidentUser,
                        isBusy = uiState.isActionBusy,
                        onCopyInviteCode = { code ->
                            copyToClipboard(context, "Mã mời vào nhà", code)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("Đã sao chép mã mời: $code")
                            }
                        },
                        onRegenerateInviteCode = viewModel::regenerateInviteCode,
                        onEditHomeInfo = viewModel::openEditHomeDialog,
                        onLeaveHome = { viewModel.toggleLeaveHomeConfirm(true) }
                    )
                }

                // 3A. Pending Join Requests for Chủ nhà
                val uniquePendingReqs = uiState.pendingHomeJoinRequests.distinctBy { it.id }
                if (uiState.canManageActiveHome && uniquePendingReqs.isNotEmpty()) {
                    item(key = "pending_home_join_header") {
                        Text(
                            text = "Yêu cầu tham gia nhà (${uniquePendingReqs.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface
                        )
                    }
                    items(
                        items = uniquePendingReqs,
                        key = { "pending_join_req_${it.id}" }
                    ) { req ->
                        PendingHomeJoinRequestCard(
                            request = req,
                            isBusy = uiState.isActionBusy,
                            onApprove = { viewModel.approveJoinRequest(req.id) },
                            onReject = { viewModel.rejectJoinRequest(req.id) }
                        )
                    }
                }

                // 3B. Rooms in Home (Real Rooms API!)
                val uniqueRooms = uiState.rooms.distinctBy { it.id }
                item(key = "rooms_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { roomsSectionExpanded = !roomsSectionExpanded }
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                        ) {
                            Text(
                                text = "Phòng trong nhà (${uniqueRooms.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = if (roomsSectionExpanded) {
                                    Icons.Default.ExpandLess
                                } else {
                                    Icons.Default.ExpandMore
                                },
                                contentDescription = if (roomsSectionExpanded) {
                                    "Thu gọn danh sách phòng"
                                } else {
                                    "Mở rộng danh sách phòng"
                                },
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (uiState.canManageActiveHome) {
                            Spacer(modifier = Modifier.width(SpacingTokens.xs))
                            FilledTonalButton(
                                onClick = viewModel::openCreateRoomDialog,
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Thêm phòng")
                            }
                        }
                    }
                }

                if (roomsSectionExpanded) {
                    when {
                        uiState.isLoadingHomeData && uniqueRooms.isEmpty() -> {
                            item(key = "rooms_loading") {
                                SkeletonCardList(count = 2)
                            }
                        }
                        uniqueRooms.isEmpty() -> {
                            item(key = "rooms_empty") {
                                EmptyStateCard(
                                    icon = Icons.Default.MeetingRoom,
                                    title = "Chưa có phòng nào",
                                    description = if (uiState.canManageActiveHome) {
                                        "Nhấn \"Thêm phòng\" để tạo phòng mới (ví dụ: Phòng khách, Phòng ngủ)."
                                    } else {
                                        "Danh sách phòng trong nhà sẽ hiển thị tại đây khi Chủ nhà tạo phòng."
                                    },
                                    actionLabel = if (uiState.canManageActiveHome) "Xem tất cả thiết bị" else null,
                                    onAction = if (uiState.canManageActiveHome) onOpenAllDevices else null
                                )
                            }
                        }
                        else -> {
                            item(key = "rooms_collapsible_card") {
                                CollapsibleRoomsCard(
                                    rooms = uniqueRooms,
                                    canManageRooms = uiState.canManageActiveHome,
                                    showAll = showAllRooms,
                                    onToggleShowAll = { showAllRooms = !showAllRooms },
                                    onClick = { room -> onFilterDevicesByRoom(room.id) },
                                    onEdit = viewModel::openEditRoomDialog,
                                    onDelete = viewModel::requestDeleteRoom
                                )
                            }
                        }
                    }
                }

                // 3C. Members in Home
                val uniqueMembers = uiState.homeMembers.distinctBy { it.userId }
                item(key = "members_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { membersSectionExpanded = !membersSectionExpanded }
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                        ) {
                            Text(
                                text = "Thành viên (${uniqueMembers.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = if (membersSectionExpanded) {
                                    Icons.Default.ExpandLess
                                } else {
                                    Icons.Default.ExpandMore
                                },
                                contentDescription = if (membersSectionExpanded) {
                                    "Thu gọn danh sách thành viên"
                                } else {
                                    "Mở rộng danh sách thành viên"
                                },
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (uiState.canManageActiveHome) {
                            Spacer(modifier = Modifier.width(SpacingTokens.xs))
                            FilledTonalButton(
                                onClick = viewModel::openAddMemberDialog,
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PersonAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Thêm thành viên")
                            }
                        }
                    }
                }

                if (membersSectionExpanded) {
                    when {
                        uiState.isLoadingHomeData && uniqueMembers.isEmpty() -> {
                            item(key = "members_loading") {
                                SkeletonCardList(count = 1)
                            }
                        }
                        uniqueMembers.isNotEmpty() -> {
                            item(key = "members_collapsible_card") {
                                CollapsibleMembersCard(
                                    members = uniqueMembers,
                                    currentUserId = user?.id,
                                    canManageMembers = uiState.canManageActiveHome,
                                    isBusy = uiState.isActionBusy,
                                    showAll = showAllMembers,
                                    onToggleShowAll = { showAllMembers = !showAllMembers },
                                    onToggleRole = viewModel::toggleMemberRole,
                                    onRemove = viewModel::requestRemoveMember
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (uiState.createHomeDialog.isOpen) {
        CreateHomeAdminDialog(
            dialog = uiState.createHomeDialog,
            onUpdate = viewModel::updateCreateHomeForm,
            onLookupOwner = viewModel::lookupOwnerForCreateHome,
            onSubmit = viewModel::submitCreateHomeAsAdmin,
            onDismiss = viewModel::closeCreateHomeDialog
        )
    }

    if (uiState.editHomeDialog.isOpen) {
        EditHomeInfoDialog(
            dialog = uiState.editHomeDialog,
            onUpdate = viewModel::updateEditHomeForm,
            onSubmit = viewModel::submitEditHomeInfo,
            onDismiss = viewModel::closeEditHomeDialog
        )
    }

    if (uiState.addMemberDialog.isOpen) {
        AddHomeMemberDialog(
            dialog = uiState.addMemberDialog,
            onUpdate = viewModel::updateAddMemberForm,
            onSubmit = viewModel::submitAddMember,
            onDismiss = viewModel::closeAddMemberDialog
        )
    }

    if (uiState.roomFormDialog.isOpen) {
        RoomFormDialog(
            dialog = uiState.roomFormDialog,
            onUpdate = viewModel::updateRoomForm,
            onSubmit = viewModel::submitRoomForm,
            onDismiss = viewModel::closeRoomDialog
        )
    }

    uiState.confirmRemoveMember?.let { member ->
        ConfirmRemoveMemberDialog(
            member = member,
            isSubmitting = uiState.isActionBusy,
            onConfirm = viewModel::confirmRemoveMember,
            onDismiss = viewModel::dismissRemoveMember
        )
    }

    uiState.confirmDeleteRoom?.let { room ->
        ConfirmDeleteRoomDialog(
            room = room,
            isSubmitting = uiState.isActionBusy,
            onConfirm = viewModel::confirmDeleteRoom,
            onDismiss = viewModel::dismissDeleteRoom
        )
    }

    if (uiState.showLeaveHomeConfirm) {
        val activeName = uiState.activeHomeDetail?.name
            ?: uiState.homes.find { it.homeId == uiState.selectedHomeId }?.homeName
            ?: "nhà này"
        ConfirmLeaveHomeDialog(
            homeName = activeName,
            isSubmitting = uiState.isActionBusy,
            onConfirm = viewModel::confirmLeaveActiveHome,
            onDismiss = { viewModel.toggleLeaveHomeConfirm(false) }
        )
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}
