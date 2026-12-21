package vn.edu.hust.smarthome.ui.screens.homes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.edu.hust.smarthome.domain.model.HomeDetail
import vn.edu.hust.smarthome.domain.model.HomeJoinRequest
import vn.edu.hust.smarthome.domain.model.HomeLookupPreview
import vn.edu.hust.smarthome.domain.model.HomeMember
import vn.edu.hust.smarthome.domain.model.JoinRequestStatus
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.ui.components.HomeRoleBadge
import vn.edu.hust.smarthome.ui.components.JoinRequestStatusBadge
import vn.edu.hust.smarthome.ui.components.formatDateTimeFriendly
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@Composable
internal fun JoinHomeByInviteCodeCard(
    inviteCode: String,
    joinMessage: String,
    lookupPreview: HomeLookupPreview?,
    isLookingUp: Boolean,
    isSubmitting: Boolean,
    errorMessage: String?,
    onUpdateInviteCode: (String) -> Unit,
    onUpdateMessage: (String) -> Unit,
    onLookupHome: () -> Unit,
    onSubmitJoin: () -> Unit,
    onCollapse: (() -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors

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
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.GroupAdd,
                        contentDescription = null,
                        tint = scheme.primary
                    )
                    Text(
                        text = "Tham gia nhà bằng mã mời",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                }
                if (onCollapse != null) {
                    TextButton(onClick = onCollapse) {
                        Text("Thu gọn")
                    }
                }
            }

            Text(
                text = "Nhập mã mời từ Chủ nhà để xem thông tin và gửi yêu cầu tham gia.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = CornerTokens.Input,
                    color = semantic.alertContainer,
                    contentColor = semantic.onAlertContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(SpacingTokens.sm)
                    )
                }
            }

            OutlinedTextField(
                value = inviteCode,
                onValueChange = onUpdateInviteCode,
                enabled = !isSubmitting,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Mã mời vào nhà") },
                placeholder = { Text("Ví dụ: HUST2026") }
            )

            FilledTonalButton(
                onClick = onLookupHome,
                enabled = !isLookingUp && !isSubmitting && inviteCode.trim().length >= 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (isLookingUp) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("Xem thông tin nhà")
            }

            if (lookupPreview != null) {
                val previewBlocked = lookupPreview.alreadyMember || lookupPreview.hasPendingRequest
                Surface(
                    shape = CornerTokens.Input,
                    color = if (previewBlocked) semantic.warningContainer else semantic.onlineContainer,
                    contentColor = if (previewBlocked) semantic.onWarningContainer else semantic.onOnlineContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(SpacingTokens.sm),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = lookupPreview.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface
                        )
                        if (!lookupPreview.address.isNullOrBlank()) {
                            Text(
                                text = "Địa chỉ: ${lookupPreview.address}",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                        val ownerText = lookupPreview.primaryAdminName ?: "Chủ nhà"
                        Text(
                            text = "Chủ nhà: $ownerText • ${lookupPreview.memberCount} thành viên",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                        if (lookupPreview.alreadyMember) {
                            Text(
                                text = "Bạn đã là thành viên của nhà này.",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = semantic.onWarningContainer
                            )
                        } else if (lookupPreview.hasPendingRequest) {
                            Text(
                                text = "Bạn đã gửi yêu cầu và đang chờ Chủ nhà duyệt.",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = semantic.onWarningContainer
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = joinMessage,
                onValueChange = onUpdateMessage,
                enabled = !isSubmitting && lookupPreview?.alreadyMember != true && lookupPreview?.hasPendingRequest != true,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Lời nhắn gửi Chủ nhà (tùy chọn)") }
            )

            Button(
                onClick = onSubmitJoin,
                enabled = !isSubmitting &&
                    inviteCode.trim().length >= 4 &&
                    lookupPreview?.alreadyMember != true &&
                    lookupPreview?.hasPendingRequest != true,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Gửi yêu cầu tham gia")
            }
        }
    }
}

@Composable
internal fun MySentJoinRequestCard(
    request: HomeJoinRequest,
    isBusy: Boolean,
    onCancel: () -> Unit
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = request.homeName,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                JoinRequestStatusBadge(status = request.status)
            }
            if (!request.message.isNullOrBlank()) {
                Text(
                    text = "Lời nhắn: ${request.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            if (!request.reviewNote.isNullOrBlank()) {
                Text(
                    text = "Phản hồi: ${request.reviewNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            if (!request.createdAt.isNullOrBlank()) {
                Text(
                    text = "Gửi lúc: ${formatDateTimeFriendly(request.createdAt)}",
                    style = MaterialTheme.typography.labelSmall.tabularFigures(),
                    color = scheme.onSurfaceVariant
                )
            }
            if (request.status == JoinRequestStatus.PENDING) {
                OutlinedButton(
                    onClick = onCancel,
                    enabled = !isBusy,
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Text("Hủy yêu cầu")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveHomeManagementCard(
    homeNameFallback: String,
    detail: HomeDetail?,
    canManageHome: Boolean,
    isResidentUser: Boolean,
    isBusy: Boolean,
    onCopyInviteCode: (String) -> Unit,
    onRegenerateInviteCode: () -> Unit,
    onEditHomeInfo: () -> Unit,
    onLeaveHome: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val displayName = detail?.name ?: homeNameFallback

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
                    imageVector = Icons.Default.Home,
                    contentDescription = null,
                    tint = scheme.primary
                )
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }

            if (!detail?.address.isNullOrBlank()) {
                Text(
                    text = "Địa chỉ: ${detail?.address}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
            }
            detail?.primaryAdmin?.let { owner ->
                Text(
                    text = "Chủ nhà chính: ${owner.fullName} (@${owner.username})",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            if (detail != null) {
                Text(
                    text = "${detail.memberCount} thành viên • ${detail.roomCount} phòng • ${detail.deviceCount} thiết bị",
                    style = MaterialTheme.typography.labelMedium.tabularFigures(),
                    color = scheme.primary
                )
            }

            if (canManageHome && !detail?.inviteCode.isNullOrBlank()) {
                val code = detail?.inviteCode.orEmpty()
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                Surface(
                    shape = CornerTokens.Input,
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(SpacingTokens.sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        Text(
                            text = "Mã mời tham gia nhà",
                            style = MaterialTheme.typography.labelMedium,
                            color = scheme.onSurfaceVariant
                        )
                        Text(
                            text = code,
                            style = MaterialTheme.typography.titleLarge.tabularFigures(),
                            fontWeight = FontWeight.Bold,
                            color = scheme.primary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                        ) {
                            FilledTonalButton(
                                onClick = { onCopyInviteCode(code) },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sao chép mã")
                            }
                            OutlinedButton(
                                onClick = onRegenerateInviteCode,
                                enabled = !isBusy,
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Autorenew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Đổi mã mới")
                            }
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
            ) {
                if (canManageHome) {
                    FilledTonalButton(
                        onClick = onEditHomeInfo,
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sửa thông tin nhà")
                    }
                }
                if (isResidentUser) {
                    TextButton(
                        onClick = onLeaveHome,
                        enabled = !isBusy,
                        colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Rời khỏi nhà")
                    }
                }
            }
        }
    }
}

@Composable
internal fun PendingHomeJoinRequestCard(
    request: HomeJoinRequest,
    isBusy: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val requesterLabel = request.requester?.let { "${it.fullName} (@${it.username})" }
        ?: "Thành viên mới"

    Card(
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, scheme.primary.copy(alpha = 0.5f)),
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
                    text = requesterLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                JoinRequestStatusBadge(status = request.status)
            }
            if (!request.message.isNullOrBlank()) {
                Text(
                    text = "Lời nhắn: ${request.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
            if (!request.createdAt.isNullOrBlank()) {
                Text(
                    text = "Gửi lúc: ${formatDateTimeFriendly(request.createdAt)}",
                    style = MaterialTheme.typography.labelSmall.tabularFigures(),
                    color = scheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                Button(
                    onClick = onApprove,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Duyệt")
                }
                OutlinedButton(
                    onClick = onReject,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Từ chối")
                }
            }
        }
    }
}

private const val MAX_PREVIEW_SECTION_ITEMS = 4

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CollapsibleMembersCard(
    members: List<HomeMember>,
    currentUserId: Long?,
    canManageMembers: Boolean,
    isBusy: Boolean,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    onToggleRole: (HomeMember) -> Unit,
    onRemove: (HomeMember) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val orderedMembers = remember(members) {
        members.sortedWith(
            compareByDescending<HomeMember> { it.isPrimaryAdmin }
                .thenByDescending { it.homeRole.isHomeAdmin }
                .thenBy { it.fullName.lowercase() }
        )
    }
    val visibleMembers = if (showAll || orderedMembers.size <= MAX_PREVIEW_SECTION_ITEMS) {
        orderedMembers
    } else {
        orderedMembers.take(MAX_PREVIEW_SECTION_ITEMS)
    }

    Card(
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            visibleMembers.forEachIndexed { index, member ->
                val isSelf = currentUserId == member.userId
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isSelf) "${member.fullName} (Bạn)" else member.fullName,
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = buildString {
                                append("@${member.username}")
                                if (member.isPrimaryAdmin) append(" • Chủ nhà chính")
                            }
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(SpacingTokens.xs))
                        HomeRoleBadge(role = member.homeRole)
                    }

                    if (canManageMembers && !member.isPrimaryAdmin) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                        ) {
                            TextButton(
                                onClick = { onToggleRole(member) },
                                enabled = !isBusy,
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    if (member.homeRole.isHomeAdmin) {
                                        "Đổi thành Thành viên"
                                    } else {
                                        "Đổi thành Chủ nhà"
                                    }
                                )
                            }
                            if (!isSelf) {
                                TextButton(
                                    onClick = { onRemove(member) },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.textButtonColors(contentColor = scheme.error),
                                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Xóa")
                                }
                            }
                        }
                    }
                }
                if (index < visibleMembers.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = SpacingTokens.md),
                        color = scheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }
            }

            if (orderedMembers.size > MAX_PREVIEW_SECTION_ITEMS) {
                val hiddenCount = orderedMembers.size - MAX_PREVIEW_SECTION_ITEMS
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                TextButton(
                    onClick = onToggleShowAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Icon(
                        imageVector = if (showAll) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (showAll) {
                            "Thu gọn danh sách"
                        } else {
                            "Xem thêm ($hiddenCount thành viên)"
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun CollapsibleRoomsCard(
    rooms: List<RoomInfo>,
    canManageRooms: Boolean,
    showAll: Boolean,
    onToggleShowAll: () -> Unit,
    onClick: (RoomInfo) -> Unit,
    onEdit: (RoomInfo) -> Unit,
    onDelete: (RoomInfo) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val orderedRooms = remember(rooms) {
        rooms.sortedWith(
            compareByDescending<RoomInfo> { it.deviceCount > 0L }
                .thenBy { it.name.lowercase() }
        )
    }
    val visibleRooms = if (showAll || orderedRooms.size <= MAX_PREVIEW_SECTION_ITEMS) {
        orderedRooms
    } else {
        orderedRooms.take(MAX_PREVIEW_SECTION_ITEMS)
    }

    Card(
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            visibleRooms.forEachIndexed { index, room ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onClick(room) }
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        .padding(
                            start = SpacingTokens.md,
                            end = if (canManageRooms) SpacingTokens.xs else SpacingTokens.md,
                            top = SpacingTokens.sm,
                            bottom = SpacingTokens.sm
                        ),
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
                            tint = scheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = room.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val desc = room.description?.takeIf { it.isNotBlank() }
                            val subtitle = if (desc != null) {
                                "${room.deviceCount} thiết bị • $desc"
                            } else {
                                "${room.deviceCount} thiết bị"
                            }
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (canManageRooms) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onEdit(room) },
                                modifier = Modifier.defaultMinSize(
                                    minWidth = SpacingTokens.TouchMin,
                                    minHeight = SpacingTokens.TouchMin
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Sửa phòng",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDelete(room) },
                                modifier = Modifier.defaultMinSize(
                                    minWidth = SpacingTokens.TouchMin,
                                    minHeight = SpacingTokens.TouchMin
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Xóa phòng",
                                    tint = scheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = scheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (index < visibleRooms.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = SpacingTokens.md),
                        color = scheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }
            }

            if (orderedRooms.size > MAX_PREVIEW_SECTION_ITEMS) {
                val hiddenCount = orderedRooms.size - MAX_PREVIEW_SECTION_ITEMS
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                TextButton(
                    onClick = onToggleShowAll,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Icon(
                        imageVector = if (showAll) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (showAll) {
                            "Thu gọn danh sách"
                        } else {
                            "Xem thêm ($hiddenCount phòng)"
                        }
                    )
                }
            }
        }
    }
}
