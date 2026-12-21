package vn.edu.hust.smarthome.ui.screens.homes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.domain.model.HomeMember
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.domain.model.RoomInfo
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens

@Composable
internal fun CreateHomeAdminDialog(
    dialog: CreateHomeAdminDialogState,
    onUpdate: ((CreateHomeAdminDialogState) -> CreateHomeAdminDialogState) -> Unit,
    onLookupOwner: () -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val semantic = SmartHomeThemeTokens.semanticColors
    val scheme = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = { if (!dialog.isSubmitting) onDismiss() },
        title = { Text("Tạo nhà mới") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
                if (!dialog.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = CornerTokens.Input,
                        color = semantic.alertContainer,
                        contentColor = semantic.onAlertContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = dialog.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(SpacingTokens.sm)
                        )
                    }
                }

                OutlinedTextField(
                    value = dialog.name,
                    onValueChange = { v -> onUpdate { it.copy(name = v, errorMessage = null) } },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Tên nhà") }
                )

                OutlinedTextField(
                    value = dialog.address,
                    onValueChange = { v -> onUpdate { it.copy(address = v, errorMessage = null) } },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Địa chỉ (tùy chọn)") }
                )

                OutlinedTextField(
                    value = dialog.ownerIdentifier,
                    onValueChange = { v ->
                        onUpdate {
                            it.copy(
                                ownerIdentifier = v,
                                lookedUpOwner = null,
                                errorMessage = null
                            )
                        }
                    },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Tên đăng nhập hoặc email Chủ nhà") }
                )

                FilledTonalButton(
                    onClick = onLookupOwner,
                    enabled = !dialog.isLookingUpOwner && !dialog.isSubmitting &&
                        dialog.ownerIdentifier.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    if (dialog.isLookingUpOwner) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kiểm tra tài khoản Chủ nhà")
                }

                dialog.lookedUpOwner?.let { found ->
                    Surface(
                        shape = CornerTokens.Input,
                        color = semantic.onlineContainer,
                        contentColor = semantic.onOnlineContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(SpacingTokens.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Chủ nhà: ${found.fullName} (@${found.username})",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurface
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
                enabled = !dialog.isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (dialog.isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Tạo nhà")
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
internal fun EditHomeInfoDialog(
    dialog: EditHomeInfoDialogState,
    onUpdate: ((EditHomeInfoDialogState) -> EditHomeInfoDialogState) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val semantic = SmartHomeThemeTokens.semanticColors

    AlertDialog(
        onDismissRequest = { if (!dialog.isSubmitting) onDismiss() },
        title = { Text("Sửa thông tin nhà") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
                if (!dialog.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = CornerTokens.Input,
                        color = semantic.alertContainer,
                        contentColor = semantic.onAlertContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = dialog.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(SpacingTokens.sm)
                        )
                    }
                }

                OutlinedTextField(
                    value = dialog.name,
                    onValueChange = { v -> onUpdate { it.copy(name = v, errorMessage = null) } },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Tên nhà") }
                )

                OutlinedTextField(
                    value = dialog.address,
                    onValueChange = { v -> onUpdate { it.copy(address = v, errorMessage = null) } },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Địa chỉ") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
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
internal fun AddHomeMemberDialog(
    dialog: AddHomeMemberDialogState,
    onUpdate: ((AddHomeMemberDialogState) -> AddHomeMemberDialogState) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val semantic = SmartHomeThemeTokens.semanticColors

    AlertDialog(
        onDismissRequest = { if (!dialog.isSubmitting) onDismiss() },
        title = { Text("Thêm thành viên vào nhà") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
                if (!dialog.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = CornerTokens.Input,
                        color = semantic.alertContainer,
                        contentColor = semantic.onAlertContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = dialog.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(SpacingTokens.sm)
                        )
                    }
                }

                OutlinedTextField(
                    value = dialog.usernameOrEmail,
                    onValueChange = { v ->
                        onUpdate { it.copy(usernameOrEmail = v, errorMessage = null) }
                    },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Tên đăng nhập hoặc email") }
                )

                Text(
                    text = "Vai trò trong nhà",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    FilterChip(
                        selected = !dialog.role.isHomeAdmin,
                        onClick = { onUpdate { it.copy(role = HomeRole.MEMBER) } },
                        enabled = !dialog.isSubmitting,
                        label = { Text("Thành viên") },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                    FilterChip(
                        selected = dialog.role.isHomeAdmin,
                        onClick = { onUpdate { it.copy(role = HomeRole.ADMIN) } },
                        enabled = !dialog.isSubmitting,
                        label = { Text("Chủ nhà") },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
                enabled = !dialog.isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (dialog.isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Thêm thành viên")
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
internal fun RoomFormDialog(
    dialog: RoomFormDialogState,
    onUpdate: ((RoomFormDialogState) -> RoomFormDialogState) -> Unit,
    onSubmit: () -> Unit,
    onDismiss: () -> Unit
) {
    val semantic = SmartHomeThemeTokens.semanticColors
    val isEditing = dialog.editingRoomId != null

    AlertDialog(
        onDismissRequest = { if (!dialog.isSubmitting) onDismiss() },
        title = { Text(if (isEditing) "Sửa thông tin phòng" else "Thêm phòng mới") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
                if (!dialog.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = CornerTokens.Input,
                        color = semantic.alertContainer,
                        contentColor = semantic.onAlertContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = dialog.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(SpacingTokens.sm)
                        )
                    }
                }

                OutlinedTextField(
                    value = dialog.name,
                    onValueChange = { v -> onUpdate { it.copy(name = v, errorMessage = null) } },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Tên phòng (ví dụ: Phòng khách)") }
                )

                OutlinedTextField(
                    value = dialog.description,
                    onValueChange = { v ->
                        onUpdate { it.copy(description = v, errorMessage = null) }
                    },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Mô tả (tùy chọn)") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSubmit,
                enabled = !dialog.isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (dialog.isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(if (isEditing) stringResource(R.string.ui_action_save) else "Thêm phòng")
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
internal fun ConfirmRemoveMemberDialog(
    member: HomeMember,
    isSubmitting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("Xóa thành viên khỏi nhà?") },
        text = {
            Text("Bạn có chắc muốn xóa ${member.fullName} (@${member.username}) khỏi nhà này không?")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.error,
                    contentColor = scheme.onError
                ),
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = scheme.onError
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Xóa thành viên")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                Text(stringResource(R.string.ui_action_cancel))
            }
        }
    )
}

@Composable
internal fun ConfirmDeleteRoomDialog(
    room: RoomInfo,
    isSubmitting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("Xóa phòng \"${room.name}\"?") },
        text = {
            Text(
                "Phòng sẽ bị xóa khỏi nhà. Các thiết bị đang đặt trong phòng vẫn được giữ nguyên và chuyển về mục \"Chưa xếp phòng\"."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.error,
                    contentColor = scheme.onError
                ),
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = scheme.onError
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Xóa phòng")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                Text(stringResource(R.string.ui_action_cancel))
            }
        }
    )
}

@Composable
internal fun ConfirmLeaveHomeDialog(
    homeName: String,
    isSubmitting: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text("Rời khỏi nhà?") },
        text = {
            Text("Bạn sẽ rời khỏi \"$homeName\" và không thể xem hay điều khiển thiết bị trong nhà này cho đến khi tham gia lại.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !isSubmitting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = scheme.error,
                    contentColor = scheme.onError
                ),
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = scheme.onError
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Rời khỏi nhà")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                Text(stringResource(R.string.ui_action_cancel))
            }
        }
    )
}
