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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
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

@Composable
fun AuthScreen(
    viewModel: AuthViewModel,
    expiryReason: String?
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val endpointSettings by viewModel.endpointSettings.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val focusManager = LocalFocusManager.current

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

                // Friendly Consumer Header + Discreet Top-Right Server Gear Icon
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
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

                    IconButton(
                        onClick = { viewModel.toggleEnvironmentSheet(true) },
                        modifier = Modifier.defaultMinSize(
                            minWidth = SpacingTokens.TouchMin,
                            minHeight = SpacingTokens.TouchMin
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = stringResource(R.string.ui_auth_server_settings_cd),
                            tint = scheme.onSurfaceVariant
                        )
                    }
                }

                // Simple Warning Banner ONLY When Server Is Unreachable
                val health = uiState.healthStatus
                if (!uiState.isCheckingHealth && health != null && !health.isReachable) {
                    Surface(
                        shape = CornerTokens.Card,
                        color = semantic.warningContainer,
                        contentColor = semantic.onWarningContainer
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WifiOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.ui_auth_server_unreachable),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            TextButton(
                                onClick = { viewModel.toggleEnvironmentSheet(true) },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            ) {
                                Text("Kiểm tra")
                            }
                        }
                    }
                }

                // Session Notice Banner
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
                                    contentDescription = "Đóng thông báo"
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
                                enabled = !uiState.isSubmitting,
                                onClick = {
                                    focusManager.clearFocus()
                                    showPassword = false
                                    showConfirmPassword = false
                                    viewModel.switchMode(AuthTabMode.LOGIN)
                                },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin),
                                text = { Text(stringResource(R.string.ui_auth_tab_login)) }
                            )
                            Tab(
                                selected = uiState.mode == AuthTabMode.REGISTER,
                                enabled = !uiState.isSubmitting,
                                onClick = {
                                    focusManager.clearFocus()
                                    showPassword = false
                                    showConfirmPassword = false
                                    viewModel.switchMode(AuthTabMode.REGISTER)
                                },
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
                                enabled = !uiState.isSubmitting,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ui_auth_username_or_email)) },
                                isError = uiState.fieldErrors.containsKey("username_or_email"),
                                supportingText = uiState.fieldErrors["username_or_email"]?.let { msg ->
                                    { Text(msg) }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    autoCorrectEnabled = false,
                                    imeAction = ImeAction.Next
                                )
                            )

                            OutlinedTextField(
                                value = uiState.loginPassword,
                                onValueChange = viewModel::updateLoginPassword,
                                enabled = !uiState.isSubmitting,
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
                                    onDone = {
                                        focusManager.clearFocus()
                                        viewModel.submitLogin()
                                    }
                                )
                            )

                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    viewModel.submitLogin()
                                },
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
                                value = uiState.registerFullName,
                                onValueChange = viewModel::updateRegisterFullName,
                                enabled = !uiState.isSubmitting,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ui_auth_full_name)) },
                                isError = uiState.fieldErrors.containsKey("full_name"),
                                supportingText = uiState.fieldErrors["full_name"]?.let { msg ->
                                    { Text(msg) }
                                },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Next
                                )
                            )

                            OutlinedTextField(
                                value = uiState.registerUsername,
                                onValueChange = viewModel::updateRegisterUsername,
                                enabled = !uiState.isSubmitting,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ui_auth_username)) },
                                isError = uiState.fieldErrors.containsKey("username"),
                                supportingText = uiState.fieldErrors["username"]?.let { msg ->
                                    { Text(msg) }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Ascii,
                                    autoCorrectEnabled = false,
                                    imeAction = ImeAction.Next
                                )
                            )

                            OutlinedTextField(
                                value = uiState.registerEmail,
                                onValueChange = viewModel::updateRegisterEmail,
                                enabled = !uiState.isSubmitting,
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true,
                                label = { Text(stringResource(R.string.ui_auth_email)) },
                                isError = uiState.fieldErrors.containsKey("email"),
                                supportingText = uiState.fieldErrors["email"]?.let { msg ->
                                    { Text(msg) }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    autoCorrectEnabled = false,
                                    imeAction = ImeAction.Next
                                )
                            )

                            OutlinedTextField(
                                value = uiState.registerPassword,
                                onValueChange = viewModel::updateRegisterPassword,
                                enabled = !uiState.isSubmitting,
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
                                enabled = !uiState.isSubmitting,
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
                                    onDone = {
                                        focusManager.clearFocus()
                                        viewModel.submitRegister()
                                    }
                                )
                            )

                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    viewModel.submitRegister()
                                },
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
