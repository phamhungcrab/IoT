package vn.edu.hust.smarthome.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import vn.edu.hust.smarthome.R
import vn.edu.hust.smarthome.ui.components.EnvironmentQuickModalSheet
import vn.edu.hust.smarthome.ui.components.ErrorStateCard
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@Composable
fun AuthScreen(
    viewModel: AuthViewModel,
    expiryReason: String?
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val endpointSettings by viewModel.endpointSettings.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors

    var showPassword by rememberSaveable { mutableStateOf(false) }
    var showConfirmPassword by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        containerColor = scheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(SpacingTokens.md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
            ) {
                Spacer(modifier = Modifier.height(SpacingTokens.xs))

                // App Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                ) {
                    Surface(
                        shape = CornerTokens.Card,
                        color = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer
                    ) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(SpacingTokens.sm)
                                .size(28.dp)
                        )
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.ui_brand_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = scheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.ui_brand_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }

                // Server Health & Environment Bar (accessible pre-login!)
                Card(
                    shape = CornerTokens.Card,
                    colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, scheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val health = uiState.healthStatus
                                Icon(
                                    imageVector = when {
                                        uiState.isCheckingHealth -> Icons.Default.Refresh
                                        health?.isReachable == true -> Icons.Default.CheckCircle
                                        health != null -> Icons.Default.ErrorOutline
                                        else -> Icons.Default.Dns
                                    },
                                    contentDescription = null,
                                    tint = when {
                                        health?.isReachable == true -> semantic.online
                                        health != null -> scheme.error
                                        else -> scheme.primary
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = when {
                                        uiState.isCheckingHealth -> "Đang kiểm tra máy chủ…"
                                        health?.isReachable == true ->
                                            "Server ${health.statusText} (${health.latencyMs} ms)"
                                        health != null -> "Máy chủ không phản hồi"
                                        else -> endpointSettings.environment.label
                                    },
                                    style = MaterialTheme.typography.labelLarge.tabularFigures(),
                                    color = scheme.onSurface
                                )
                            }
                            Text(
                                text = endpointSettings.activeOriginUrl,
                                style = MaterialTheme.typography.bodySmall.tabularFigures(),
                                color = scheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(SpacingTokens.xs))
                        OutlinedButton(
                            onClick = { viewModel.toggleEnvironmentSheet(true) },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Dns,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.ui_auth_server_config_btn))
                        }
                    }
                }

                // Session Expiry Banner
                if (!expiryReason.isNullOrBlank()) {
                    Surface(
                        shape = CornerTokens.Card,
                        color = semantic.warningContainer,
                        contentColor = semantic.onWarningContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(SpacingTokens.xs))
                            Text(
                                text = expiryReason,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = viewModel::dismissExpiryNotice,
                                modifier = Modifier.defaultMinSize(
                                    minWidth = SpacingTokens.TouchMin,
                                    minHeight = SpacingTokens.TouchMin
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Đóng thông báo phiên hết hạn"
                                )
                            }
                        }
                    }
                }

                // Main Login / Register Card
                Card(
                    shape = CornerTokens.Card,
                    colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
                    border = BorderStroke(1.dp, scheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(SpacingTokens.md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.md)
                    ) {
                        TabRow(
                            selectedTabIndex = if (uiState.mode == AuthTabMode.LOGIN) 0 else 1,
                            containerColor = scheme.surfaceContainerLowest
                        ) {
                            Tab(
                                selected = uiState.mode == AuthTabMode.LOGIN,
                                onClick = { viewModel.switchMode(AuthTabMode.LOGIN) },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin),
                                text = { Text(stringResource(R.string.ui_auth_tab_login)) }
                            )
                            Tab(
                                selected = uiState.mode == AuthTabMode.REGISTER,
                                onClick = { viewModel.switchMode(AuthTabMode.REGISTER) },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin),
                                text = { Text(stringResource(R.string.ui_auth_tab_register)) }
                            )
                        }

                        if (uiState.generalError != null) {
                            ErrorStateCard(
                                error = uiState.generalError!!,
                                canRetry = false
                            )
                        }

                        if (uiState.mode == AuthTabMode.LOGIN) {
                            OutlinedTextField(
                                value = uiState.loginIdentifier,
                                onValueChange = viewModel::updateLoginIdentifier,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ui_auth_username_or_email)) },
                                isError = uiState.fieldErrors.containsKey("username_or_email"),
                                supportingText = uiState.fieldErrors["username_or_email"]?.let { msg ->
                                    { Text(msg) }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                )
                            )

                            OutlinedTextField(
                                value = uiState.loginPassword,
                                onValueChange = viewModel::updateLoginPassword,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ui_auth_password)) },
                                isError = uiState.fieldErrors.containsKey("login_password"),
                                supportingText = uiState.fieldErrors["login_password"]?.let { msg ->
                                    { Text(msg) }
                                },
                                visualTransformation = if (showPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showPassword = !showPassword },
                                        modifier = Modifier.defaultMinSize(
                                            minWidth = SpacingTokens.TouchMin,
                                            minHeight = SpacingTokens.TouchMin
                                        )
                                    ) {
                                        Icon(
                                            imageVector = if (showPassword) {
                                                Icons.Default.VisibilityOff
                                            } else {
                                                Icons.Default.Visibility
                                            },
                                            contentDescription = if (showPassword) {
                                                stringResource(R.string.ui_auth_hide_password)
                                            } else {
                                                stringResource(R.string.ui_auth_show_password)
                                            }
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { viewModel.submitLogin() }
                                )
                            )

                            Button(
                                onClick = viewModel::submitLogin,
                                enabled = !uiState.isSubmitting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                if (uiState.isSubmitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = scheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                }
                                Text(stringResource(R.string.ui_auth_submit_login))
                            }
                        } else {
                            OutlinedTextField(
                                value = uiState.registerUsername,
                                onValueChange = viewModel::updateRegisterUsername,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ui_auth_username)) },
                                isError = uiState.fieldErrors.containsKey("username"),
                                supportingText = uiState.fieldErrors["username"]?.let { msg ->
                                    { Text(msg) }
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                            )

                            OutlinedTextField(
                                value = uiState.registerFullName,
                                onValueChange = viewModel::updateRegisterFullName,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ui_auth_full_name)) },
                                isError = uiState.fieldErrors.containsKey("full_name"),
                                supportingText = uiState.fieldErrors["full_name"]?.let { msg ->
                                    { Text(msg) }
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next)
                            )

                            OutlinedTextField(
                                value = uiState.registerEmail,
                                onValueChange = viewModel::updateRegisterEmail,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ui_auth_email)) },
                                isError = uiState.fieldErrors.containsKey("email"),
                                supportingText = uiState.fieldErrors["email"]?.let { msg ->
                                    { Text(msg) }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Next
                                )
                            )

                            OutlinedTextField(
                                value = uiState.registerPassword,
                                onValueChange = viewModel::updateRegisterPassword,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ui_auth_password_hint)) },
                                isError = uiState.fieldErrors.containsKey("password"),
                                supportingText = uiState.fieldErrors["password"]?.let { msg ->
                                    { Text(msg) }
                                },
                                visualTransformation = if (showPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showPassword = !showPassword },
                                        modifier = Modifier.defaultMinSize(
                                            minWidth = SpacingTokens.TouchMin,
                                            minHeight = SpacingTokens.TouchMin
                                        )
                                    ) {
                                        Icon(
                                            imageVector = if (showPassword) {
                                                Icons.Default.VisibilityOff
                                            } else {
                                                Icons.Default.Visibility
                                            },
                                            contentDescription = if (showPassword) {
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
                                value = uiState.registerConfirmPassword,
                                onValueChange = viewModel::updateRegisterConfirmPassword,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ui_auth_confirm_password)) },
                                isError = uiState.fieldErrors.containsKey("confirm_password"),
                                supportingText = uiState.fieldErrors["confirm_password"]?.let { msg ->
                                    { Text(msg) }
                                },
                                visualTransformation = if (showConfirmPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showConfirmPassword = !showConfirmPassword },
                                        modifier = Modifier.defaultMinSize(
                                            minWidth = SpacingTokens.TouchMin,
                                            minHeight = SpacingTokens.TouchMin
                                        )
                                    ) {
                                        Icon(
                                            imageVector = if (showConfirmPassword) {
                                                Icons.Default.VisibilityOff
                                            } else {
                                                Icons.Default.Visibility
                                            },
                                            contentDescription = if (showConfirmPassword) {
                                                stringResource(R.string.ui_auth_hide_password)
                                            } else {
                                                stringResource(R.string.ui_auth_show_password)
                                            }
                                        )
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { viewModel.submitRegister() }
                                )
                            )

                            Button(
                                onClick = viewModel::submitRegister,
                                enabled = !uiState.isSubmitting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                if (uiState.isSubmitting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = scheme.onPrimary
                                    )
                                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                }
                                Text(stringResource(R.string.ui_auth_submit_register))
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showEnvironmentSheet) {
        EnvironmentQuickModalSheet(
            endpointSettings = endpointSettings,
            healthStatus = uiState.healthStatus,
            isCheckingHealth = uiState.isCheckingHealth,
            feedbackMessage = uiState.envFeedbackMessage,
            isFeedbackError = uiState.isEnvFeedbackError,
            onApplyEnvironment = viewModel::applyEnvironment,
            onResetDefault = viewModel::resetEnvironmentDefault,
            onCheckHealth = viewModel::probeServerHealth,
            onDismiss = { viewModel.toggleEnvironmentSheet(false) }
        )
    }
}
