package vn.edu.hust.smarthome.ui.screens.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.core.alert.IntrusionAlertCoordinator
import vn.edu.hust.smarthome.domain.model.HomeRole
import vn.edu.hust.smarthome.ui.components.CollapsibleServerSettingsCard
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.components.HomeRoleBadge
import vn.edu.hust.smarthome.ui.components.IntrusionAlertSettingsCard
import vn.edu.hust.smarthome.ui.components.formatDateOnly
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    intrusionAlertCoordinator: IntrusionAlertCoordinator? = null,
    onOpenHomesAndRooms: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val endpointSettings by viewModel.endpointSettings.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val snackbarHostState = remember { SnackbarHostState() }
    val user = uiState.user

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            try {
                snackbarHostState.showSnackbar(msg)
            } finally {
                viewModel.consumeSnackbar()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ui_nav_profile)) },
                actions = {
                    IconButton(
                        onClick = viewModel::refreshProfile,
                        enabled = !uiState.isRefreshingProfile,
                        modifier = Modifier.defaultMinSize(
                            minWidth = SpacingTokens.TouchMin,
                            minHeight = SpacingTokens.TouchMin
                        )
                    ) {
                        if (uiState.isRefreshingProfile) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Tải lại thông tin tài khoản"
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
            if (uiState.profileError != null) {
                item(key = "profile_error") {
                    ErrorStateCard(
                        error = uiState.profileError!!,
                        onRetry = viewModel::refreshProfile
                    )
                }
            }

            // Consumer Account Card
            if (user != null) {
                item(key = "user_identity_card") {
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = scheme.primaryContainer,
                                    contentColor = scheme.onPrimaryContainer,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = user.fullName,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = scheme.onSurface
                                    )
                                    Text(
                                        text = "@${user.username}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (user.isSystemAdmin ||
                                    user.homes.any { it.homeRole.isHomeAdmin }
                                ) {
                                    HomeRoleBadge(role = HomeRole.ADMIN)
                                } else if (user.homes.isNotEmpty()) {
                                    HomeRoleBadge(role = HomeRole.MEMBER)
                                }
                            }

                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

                            ProfileInfoRow("Email", user.email)
                            if (!user.createdAt.isNullOrBlank()) {
                                ProfileInfoRow("Ngày tham gia", formatDateOnly(user.createdAt))
                            }
                            if (user.isSystemAdmin) {
                                ProfileInfoRow("Mã tài khoản", "#${user.id}")
                            }

                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

                            Text(
                                text = "Nhà của bạn",
                                style = MaterialTheme.typography.titleSmall,
                                color = scheme.onSurface
                            )
                            if (user.homes.isEmpty()) {
                                Text(
                                    text = if (user.isSystemAdmin) {
                                        "Vai trò Chủ nhà • Có quyền quản lý toàn bộ nhà và thiết bị."
                                    } else {
                                        "Bạn chưa tham gia nhà nào."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = scheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                                    user.homes.forEach { membership ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = membership.homeName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = scheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                            HomeRoleBadge(role = membership.homeRole)
                                        }
                                    }
                                }
                            }

                            FilledTonalButton(
                                onClick = viewModel::openEditProfileDialog,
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
                                Text("Chỉnh sửa hồ sơ")
                            }

                            if (onOpenHomesAndRooms != null) {
                                val canManageAnyHome = user.isSystemAdmin ||
                                    user.homes.any { it.homeRole.isHomeAdmin }
                                OutlinedButton(
                                    onClick = onOpenHomesAndRooms,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Home,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                    Text(if (canManageAnyHome) "Quản lý Nhà & Phòng" else "Xem Nhà & Phòng")
                                }
                            }
                        }
                    }
                }
            }

            // Intrusion Alert & Alarm Siren Opt-In Settings Card
            if (intrusionAlertCoordinator != null) {
                item(key = "intrusion_alert_settings_card") {
                    val alertSettings by intrusionAlertCoordinator.settings.collectAsStateWithLifecycle()
                    val fcmSyncState by intrusionAlertCoordinator.fcmSyncState.collectAsStateWithLifecycle()
                    IntrusionAlertSettingsCard(
                        settings = alertSettings,
                        fcmSyncState = fcmSyncState,
                        hasNotificationPermission = intrusionAlertCoordinator::hasSystemNotificationPermission,
                        onSetAlertsEnabled = intrusionAlertCoordinator::setAlertsEnabled,
                        onSetSirenEnabled = intrusionAlertCoordinator::setSirenEnabled,
                        onSetVibrateEnabled = intrusionAlertCoordinator::setVibrateEnabled,
                        onTestAlarm = intrusionAlertCoordinator::triggerTestAlarm
                    )
                }
            }

            // Account Security & Sign-Out Card (Clean Full-Width Single-Line Actions)
            item(key = "security_session_card") {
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
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = scheme.primary
                            )
                            Text(
                                text = "Bảo mật tài khoản",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface
                            )
                        }

                        FilledTonalButton(
                            onClick = viewModel::openChangePasswordDialog,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(SpacingTokens.xs))
                            Text("Đổi mật khẩu")
                        }

                        OutlinedButton(
                            onClick = viewModel::logoutCurrentSession,
                            enabled = !uiState.isLoggingOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            if (uiState.isLoggingOut) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                Text("Đang đăng xuất…")
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                Text("Đăng xuất")
                            }
                        }

                        TextButton(
                            onClick = { viewModel.toggleLogoutAllConfirm(true) },
                            enabled = !uiState.isLoggingOut,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = scheme.error
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Text("Đăng xuất khỏi tất cả thiết bị")
                        }
                    }
                }
            }

            // Discreet Collapsed Advanced Server Settings at Bottom
            item(key = "advanced_server_settings_card") {
                CollapsibleServerSettingsCard(
                    endpointSettings = endpointSettings,
                    healthStatus = uiState.healthStatus,
                    isCheckingHealth = uiState.isCheckingHealth,
                    feedbackMessage = uiState.envFeedbackMessage,
                    isFeedbackError = uiState.isEnvFeedbackError,
                    onApplyEnvironment = viewModel::applyEnvironment,
                    onResetDefault = viewModel::resetEnvironmentDefault,
                    onCheckHealth = viewModel::probeServerHealth
                )
            }
        }
    }

    if (uiState.editProfileDialog.isOpen) {
        EditProfileDialog(
            dialog = uiState.editProfileDialog,
            onUpdate = viewModel::updateEditProfileForm,
            onDismiss = viewModel::closeEditProfileDialog,
            onSubmit = viewModel::submitEditProfile
        )
    }

    if (uiState.changePasswordDialog.isOpen) {
        ChangePasswordDialog(
            dialog = uiState.changePasswordDialog,
            onUpdate = viewModel::updateChangePasswordForm,
            onDismiss = viewModel::closeChangePasswordDialog,
            onSubmit = viewModel::submitChangePassword
        )
    }

    if (uiState.showLogoutAllConfirm) {
        AlertDialog(
            onDismissRequest = { if (!uiState.isLoggingOut) viewModel.toggleLogoutAllConfirm(false) },
            title = { Text("Đăng xuất khỏi tất cả thiết bị?") },
            text = {
                Text(
                    "Tài khoản của bạn sẽ bị đăng xuất trên mọi thiết bị đang đăng nhập, kể cả thiết bị này."
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::logoutAllDevices,
                    enabled = !uiState.isLoggingOut,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.error,
                        contentColor = scheme.onError
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Text("Đăng xuất tất cả")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.toggleLogoutAllConfirm(false) },
                    enabled = !uiState.isLoggingOut,
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Text(stringResource(R.string.ui_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun EditProfileDialog(
    dialog: EditProfileDialogState,
    onUpdate: ((EditProfileDialogState) -> EditProfileDialogState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    val focusManager = LocalFocusManager.current

    AlertDialog(
        onDismissRequest = { if (!dialog.isSubmitting) onDismiss() },
        title = { Text("Chỉnh sửa hồ sơ") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                if (dialog.generalError != null) {
                    ErrorStateCard(error = dialog.generalError, canRetry = false)
                }

                OutlinedTextField(
                    value = dialog.fullName,
                    onValueChange = { v ->
                        onUpdate {
                            it.copy(
                                fullName = v,
                                fieldErrors = it.fieldErrors - "full_name",
                                generalError = null
                            )
                        }
                    },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Họ và tên") },
                    isError = dialog.fieldErrors.containsKey("full_name"),
                    supportingText = dialog.fieldErrors["full_name"]?.let { m -> { Text(m) } },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words,
                        imeAction = ImeAction.Next
                    )
                )

                OutlinedTextField(
                    value = dialog.email,
                    onValueChange = { v ->
                        onUpdate {
                            it.copy(
                                email = v,
                                fieldErrors = it.fieldErrors - "email",
                                generalError = null
                            )
                        }
                    },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Email") },
                    isError = dialog.fieldErrors.containsKey("email"),
                    supportingText = dialog.fieldErrors["email"]?.let { m -> { Text(m) } },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onSubmit()
                        }
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onSubmit()
                },
                enabled = !dialog.isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (dialog.isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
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
private fun ProfileInfoRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(SpacingTokens.sm))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.tabularFigures(),
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ChangePasswordDialog(
    dialog: ChangePasswordDialogState,
    onUpdate: ((ChangePasswordDialogState) -> ChangePasswordDialogState) -> Unit,
    onDismiss: () -> Unit,
    onSubmit: () -> Unit
) {
    var showPasswords by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    AlertDialog(
        onDismissRequest = { if (!dialog.isSubmitting) onDismiss() },
        title = { Text("Đổi mật khẩu") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                Text(
                    text = "Sau khi đổi mật khẩu thành công, bạn sẽ cần đăng nhập lại bằng mật khẩu mới.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (dialog.generalError != null) {
                    ErrorStateCard(error = dialog.generalError, canRetry = false)
                }

                val transform = if (showPasswords) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                }

                OutlinedTextField(
                    value = dialog.currentPassword,
                    onValueChange = { v ->
                        onUpdate {
                            it.copy(
                                currentPassword = v,
                                fieldErrors = it.fieldErrors - "current_password",
                                generalError = null
                            )
                        }
                    },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Mật khẩu hiện tại") },
                    isError = dialog.fieldErrors.containsKey("current_password"),
                    supportingText = dialog.fieldErrors["current_password"]?.let { m -> { Text(m) } },
                    visualTransformation = transform,
                    trailingIcon = {
                        IconButton(
                            onClick = { showPasswords = !showPasswords },
                            modifier = Modifier.defaultMinSize(
                                minWidth = SpacingTokens.TouchMin,
                                minHeight = SpacingTokens.TouchMin
                            )
                        ) {
                            Icon(
                                imageVector = if (showPasswords) {
                                    Icons.Default.VisibilityOff
                                } else {
                                    Icons.Default.Visibility
                                },
                                contentDescription = if (showPasswords) {
                                    stringResource(R.string.ui_auth_hide_password)
                                } else {
                                    stringResource(R.string.ui_auth_show_password)
                                }
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    )
                )

                OutlinedTextField(
                    value = dialog.newPassword,
                    onValueChange = { v ->
                        onUpdate {
                            it.copy(
                                newPassword = v,
                                fieldErrors = it.fieldErrors - "new_password" - "confirm_new_password",
                                generalError = null
                            )
                        }
                    },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Mật khẩu mới (tối thiểu 8 ký tự)") },
                    isError = dialog.fieldErrors.containsKey("new_password"),
                    supportingText = dialog.fieldErrors["new_password"]?.let { m -> { Text(m) } },
                    visualTransformation = transform,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    )
                )

                OutlinedTextField(
                    value = dialog.confirmNewPassword,
                    onValueChange = { v ->
                        onUpdate {
                            it.copy(
                                confirmNewPassword = v,
                                fieldErrors = it.fieldErrors - "confirm_new_password",
                                generalError = null
                            )
                        }
                    },
                    enabled = !dialog.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Nhập lại mật khẩu mới") },
                    isError = dialog.fieldErrors.containsKey("confirm_new_password"),
                    supportingText = dialog.fieldErrors["confirm_new_password"]?.let { m ->
                        { Text(m) }
                    },
                    visualTransformation = transform,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onSubmit()
                        }
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onSubmit()
                },
                enabled = !dialog.isSubmitting,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                if (dialog.isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Lưu mật khẩu")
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
