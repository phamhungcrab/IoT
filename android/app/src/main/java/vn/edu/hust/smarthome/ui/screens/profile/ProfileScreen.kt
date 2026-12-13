package vn.edu.hust.smarthome.ui.screens.profile

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.ui.components.EnvironmentConfigCard
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.components.HomeRoleBadge
import vn.edu.hust.smarthome.ui.components.SemanticPillBadge
import vn.edu.hust.smarthome.ui.components.SystemRoleBadge
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val endpointSettings by viewModel.endpointSettings.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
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
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Làm mới hồ sơ"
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
            if (uiState.profileError != null) {
                item(key = "profile_error") {
                    ErrorStateCard(
                        error = uiState.profileError!!,
                        onRetry = viewModel::refreshProfile
                    )
                }
            }

            // User Identity & RBAC Roles Card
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
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = scheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.fullName,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = scheme.onSurface
                                    )
                                    Text(
                                        text = "@${user.username} • User ID: #${user.id}",
                                        style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                        color = scheme.onSurfaceVariant
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                            ) {
                                SystemRoleBadge(role = user.systemRole)
                                SemanticPillBadge(
                                    label = if (user.isActive) "Đang hoạt động" else "Đã khóa",
                                    icon = Icons.Default.CheckCircle,
                                    containerColor = if (user.isActive) {
                                        semantic.onlineContainer
                                    } else {
                                        scheme.errorContainer
                                    },
                                    contentColor = if (user.isActive) {
                                        semantic.onOnlineContainer
                                    } else {
                                        scheme.onErrorContainer
                                    }
                                )
                            }

                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

                            ProfileInfoRow("Email", user.email)
                            user.createdAt?.let { ProfileInfoRow("Ngày tạo tài khoản", it) }

                            Text(
                                text = "Phân quyền theo Nhà (${user.homes.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = scheme.onSurface
                            )
                            if (user.homes.isEmpty()) {
                                Text(
                                    text = "Chưa thuộc Nhà nào (homes = []).",
                                    style = MaterialTheme.typography.bodySmall,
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
                                                text = "${membership.homeName} (#${membership.homeId})",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = scheme.onSurface
                                            )
                                            HomeRoleBadge(role = membership.homeRole)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Session Security, Change Password & Logout Card (Redacted — Zero Raw Tokens!)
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
                                text = "Bảo mật tài khoản & Phiên đăng nhập",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface
                            )
                        }

                        Text(
                            text = "Khóa phiên JWT & Refresh Token được mã hóa bằng Android Keystore (AES-GCM) và tự động ẩn khỏi giao diện & nhật ký.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )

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
                            Text("Đổi mật khẩu (PUT /auth/change-password)")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                        ) {
                            OutlinedButton(
                                onClick = viewModel::logoutCurrentSession,
                                enabled = !uiState.isLoggingOut,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Đăng xuất")
                            }
                            Button(
                                onClick = { viewModel.toggleLogoutAllConfirm(true) },
                                enabled = !uiState.isLoggingOut,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = scheme.error,
                                    contentColor = scheme.onError
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Text("Đăng xuất mọi TB")
                            }
                        }
                    }
                }
            }

            // Environment & Future DNS Configuration Card
            item(key = "environment_dns_card") {
                EnvironmentConfigCard(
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
            onDismissRequest = { viewModel.toggleLogoutAllConfirm(false) },
            title = { Text("Đăng xuất tất cả thiết bị?") },
            text = {
                Text(
                    "Thao tác này sẽ thu hồi toàn bộ refresh token trên máy chủ (logout_all = true) và đăng xuất mọi thiết bị đang dùng tài khoản này."
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::logoutAllDevices,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.error,
                        contentColor = scheme.onError
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Text("Thu hồi & Đăng xuất")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.toggleLogoutAllConfirm(false) },
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Text(stringResource(R.string.ui_action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ProfileInfoRow(label: String, value: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.tabularFigures(),
            fontWeight = FontWeight.Medium,
            color = scheme.onSurface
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

    AlertDialog(
        onDismissRequest = { if (!dialog.isSubmitting) onDismiss() },
        title = { Text("Đổi mật khẩu tài khoản") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                Text(
                    text = "Lưu ý: Sau khi đổi mật khẩu thành công, máy chủ sẽ thu hồi toàn bộ refresh token hiện có và yêu cầu đăng nhập lại bằng mật khẩu mới.",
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
                                fieldErrors = it.fieldErrors - "current_password"
                            )
                        }
                    },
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
                                contentDescription = "Hiện/ẩn mật khẩu"
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )

                OutlinedTextField(
                    value = dialog.newPassword,
                    onValueChange = { v ->
                        onUpdate {
                            it.copy(
                                newPassword = v,
                                fieldErrors = it.fieldErrors - "new_password"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Mật khẩu mới (8–100 ký tự)") },
                    isError = dialog.fieldErrors.containsKey("new_password"),
                    supportingText = dialog.fieldErrors["new_password"]?.let { m -> { Text(m) } },
                    visualTransformation = transform,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )

                OutlinedTextField(
                    value = dialog.confirmNewPassword,
                    onValueChange = { v ->
                        onUpdate {
                            it.copy(
                                confirmNewPassword = v,
                                fieldErrors = it.fieldErrors - "confirm_new_password"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Xác nhận mật khẩu mới") },
                    isError = dialog.fieldErrors.containsKey("confirm_new_password"),
                    supportingText = dialog.fieldErrors["confirm_new_password"]?.let { m ->
                        { Text(m) }
                    },
                    visualTransformation = transform,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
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
                Text("Cập nhật mật khẩu")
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
