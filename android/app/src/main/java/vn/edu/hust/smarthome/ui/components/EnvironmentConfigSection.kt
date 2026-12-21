package vn.edu.hust.smarthome.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import vn.edu.hust.smarthome.core.config.AppEnvironment
import vn.edu.hust.smarthome.core.config.EndpointSettings
import vn.edu.hust.smarthome.domain.model.ServerHealthStatus
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@Composable
fun CollapsibleServerSettingsCard(
    endpointSettings: EndpointSettings,
    healthStatus: ServerHealthStatus?,
    isCheckingHealth: Boolean,
    feedbackMessage: String?,
    isFeedbackError: Boolean,
    onApplyEnvironment: (AppEnvironment, String?) -> Unit,
    onResetDefault: () -> Unit,
    onCheckHealth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    var isExpanded by rememberSaveable { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, scheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    .clickable { isExpanded = !isExpanded }
                    .padding(SpacingTokens.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Cài đặt máy chủ",
                            style = MaterialTheme.typography.titleSmall,
                            color = scheme.onSurface
                        )
                        Text(
                            text = "Đang dùng: ${endpointSettings.environment.consumerLabel()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (isExpanded) {
                        Icons.Default.ExpandLess
                    } else {
                        Icons.Default.ExpandMore
                    },
                    contentDescription = if (isExpanded) "Thu gọn" else "Mở rộng",
                    tint = scheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = SpacingTokens.md,
                            end = SpacingTokens.md,
                            bottom = SpacingTokens.md
                        ),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
                ) {
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                    ServerSettingsFormContent(
                        endpointSettings = endpointSettings,
                        healthStatus = healthStatus,
                        isCheckingHealth = isCheckingHealth,
                        feedbackMessage = feedbackMessage,
                        isFeedbackError = isFeedbackError,
                        onApplyEnvironment = onApplyEnvironment,
                        onResetDefault = onResetDefault,
                        onCheckHealth = onCheckHealth
                    )
                }
            }
        }
    }
}

@Composable
fun EnvironmentConfigCard(
    endpointSettings: EndpointSettings,
    healthStatus: ServerHealthStatus?,
    isCheckingHealth: Boolean,
    feedbackMessage: String?,
    isFeedbackError: Boolean,
    onApplyEnvironment: (AppEnvironment, String?) -> Unit,
    onResetDefault: () -> Unit,
    onCheckHealth: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, scheme.outlineVariant)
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
                    imageVector = Icons.Default.Settings,
                    contentDescription = null,
                    tint = scheme.primary
                )
                Column {
                    Text(
                        text = "Cài đặt máy chủ",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "Đang dùng: ${endpointSettings.environment.consumerLabel()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }

            ServerSettingsFormContent(
                endpointSettings = endpointSettings,
                healthStatus = healthStatus,
                isCheckingHealth = isCheckingHealth,
                feedbackMessage = feedbackMessage,
                isFeedbackError = isFeedbackError,
                onApplyEnvironment = onApplyEnvironment,
                onResetDefault = onResetDefault,
                onCheckHealth = onCheckHealth
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerSettingsFormContent(
    endpointSettings: EndpointSettings,
    healthStatus: ServerHealthStatus?,
    isCheckingHealth: Boolean,
    feedbackMessage: String?,
    isFeedbackError: Boolean,
    onApplyEnvironment: (AppEnvironment, String?) -> Unit,
    onResetDefault: () -> Unit,
    onCheckHealth: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val focusManager = LocalFocusManager.current

    var draftEnvironment by rememberSaveable(endpointSettings.environment) {
        mutableStateOf(endpointSettings.environment)
    }
    var draftOriginOverride by rememberSaveable(
        endpointSettings.environment,
        endpointSettings.customOriginOverride
    ) {
        mutableStateOf(endpointSettings.customOriginOverride.orEmpty())
    }

    LaunchedEffect(endpointSettings) {
        draftEnvironment = endpointSettings.environment
        draftOriginOverride = endpointSettings.customOriginOverride.orEmpty()
    }

    val trimmedOverride = draftOriginOverride.trim().takeIf { it.isNotEmpty() }
    val savedOverride = endpointSettings.customOriginOverride?.trim()?.takeIf { it.isNotEmpty() }
    val hasUnsavedChanges = draftEnvironment != endpointSettings.environment || trimmedOverride != savedOverride

    val previewSettings = EndpointSettings(
        environment = draftEnvironment,
        customOriginOverride = trimmedOverride
    )
    val isInvalidProductionHttp = draftEnvironment == AppEnvironment.PRODUCTION &&
        !previewSettings.activeOriginUrl.startsWith("https://", ignoreCase = true)

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
    ) {
        AppEnvironment.entries.forEach { env ->
            FilterChip(
                selected = draftEnvironment == env,
                onClick = {
                    draftEnvironment = env
                    if (draftOriginOverride.isBlank()) {
                        draftOriginOverride = ""
                    }
                },
                label = { Text(env.consumerLabel()) },
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            )
        }
    }

    OutlinedTextField(
        value = draftOriginOverride,
        onValueChange = { draftOriginOverride = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text("Địa chỉ máy chủ") },
        placeholder = {
            Text(
                text = draftEnvironment.defaultOriginUrl,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        isError = isInvalidProductionHttp,
        supportingText = {
            if (isInvalidProductionHttp) {
                Text("Máy chủ chính thức yêu cầu địa chỉ bắt đầu bằng https://")
            } else {
                Text("Để trống nếu muốn sử dụng địa chỉ mặc định")
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(
            onDone = { focusManager.clearFocus() }
        )
    )

    if (!feedbackMessage.isNullOrBlank()) {
        Surface(
            shape = CornerTokens.Input,
            color = if (isFeedbackError) scheme.errorContainer else semantic.onlineContainer,
            contentColor = if (isFeedbackError) scheme.onErrorContainer else semantic.onOnlineContainer
        ) {
            Text(
                text = sanitizeServerFeedback(feedbackMessage),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SpacingTokens.sm)
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
    ) {
        Button(
            onClick = {
                focusManager.clearFocus()
                onApplyEnvironment(draftEnvironment, trimmedOverride)
            },
            enabled = !isInvalidProductionHttp,
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
        ) {
            Text("Lưu cài đặt")
        }
        OutlinedButton(
            onClick = {
                focusManager.clearFocus()
                draftEnvironment = AppEnvironment.PRODUCTION
                draftOriginOverride = ""
                onResetDefault()
            },
            modifier = Modifier.defaultMinSize(
                minWidth = SpacingTokens.TouchMin,
                minHeight = SpacingTokens.TouchMin
            )
        ) {
            Icon(
                imageVector = Icons.Default.RestartAlt,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Mặc định")
        }
    }

    if (hasUnsavedChanges && !isInvalidProductionHttp) {
        Text(
            text = "Bạn có thay đổi chưa lưu. Nhấn \"Lưu cài đặt\" để áp dụng trước khi kiểm tra kết nối.",
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant
        )
    }

    FilledTonalButton(
        onClick = {
            focusManager.clearFocus()
            onCheckHealth()
        },
        enabled = !isCheckingHealth,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
    ) {
        if (isCheckingHealth) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp
            )
            Spacer(modifier = Modifier.width(SpacingTokens.xs))
            Text("Đang kiểm tra kết nối…")
        } else {
            Icon(
                imageVector = Icons.Default.NetworkCheck,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(SpacingTokens.xs))
            Text("Kiểm tra kết nối")
        }
    }

    if (healthStatus != null) {
        val container = if (healthStatus.isReachable) {
            semantic.onlineContainer
        } else {
            scheme.errorContainer
        }
        val onContainer = if (healthStatus.isReachable) {
            semantic.onOnlineContainer
        } else {
            scheme.onErrorContainer
        }
        Surface(
            shape = CornerTokens.Input,
            color = container,
            contentColor = onContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(SpacingTokens.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                Icon(
                    imageVector = if (healthStatus.isReachable) {
                        Icons.Default.CheckCircle
                    } else {
                        Icons.Default.ErrorOutline
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (healthStatus.isReachable) {
                        "Kết nối ổn định (${healthStatus.latencyMs} ms)"
                    } else {
                        "Chưa kết nối được với máy chủ"
                    },
                    style = MaterialTheme.typography.labelLarge.tabularFigures()
                )
            }
        }
    }
}

private fun sanitizeServerFeedback(raw: String): String {
    return when {
        raw.contains("PRODUCTION", ignoreCase = true) && raw.contains("https", ignoreCase = true) ->
            "Máy chủ chính thức yêu cầu địa chỉ bắt đầu bằng https://"
        raw.contains("cleartext", ignoreCase = true) ->
            "Địa chỉ này yêu cầu kết nối an toàn bắt đầu bằng https://"
        raw.contains("Origin URL", ignoreCase = true) ->
            "Vui lòng chỉ nhập địa chỉ gốc của máy chủ (ví dụ: https://api.taika.id.vn)."
        else -> raw
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnvironmentQuickModalSheet(
    endpointSettings: EndpointSettings,
    healthStatus: ServerHealthStatus?,
    isCheckingHealth: Boolean,
    feedbackMessage: String?,
    isFeedbackError: Boolean,
    onApplyEnvironment: (AppEnvironment, String?) -> Unit,
    onResetDefault: () -> Unit,
    onCheckHealth: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SpacingTokens.md)
                .padding(bottom = SpacingTokens.xl),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
        ) {
            EnvironmentConfigCard(
                endpointSettings = endpointSettings,
                healthStatus = healthStatus,
                isCheckingHealth = isCheckingHealth,
                feedbackMessage = feedbackMessage,
                isFeedbackError = isFeedbackError,
                onApplyEnvironment = onApplyEnvironment,
                onResetDefault = onResetDefault,
                onCheckHealth = onCheckHealth
            )
            Spacer(modifier = Modifier.height(SpacingTokens.xs))
        }
    }
}
