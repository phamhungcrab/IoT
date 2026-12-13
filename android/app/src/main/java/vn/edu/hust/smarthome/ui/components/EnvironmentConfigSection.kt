package vn.edu.hust.smarthome.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import vn.edu.hust.smarthome.core.config.AppEnvironment
import vn.edu.hust.smarthome.core.config.EndpointSettings
import vn.edu.hust.smarthome.domain.model.ServerHealthStatus
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@OptIn(ExperimentalLayoutApi::class)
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
    val semantic = SmartHomeThemeTokens.semanticColors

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

    val previewSettings = EndpointSettings(
        environment = draftEnvironment,
        customOriginOverride = draftOriginOverride.trim().takeIf { it.isNotEmpty() }
    )
    val isInvalidProductionHttp = draftEnvironment == AppEnvironment.PRODUCTION &&
        !previewSettings.activeOriginUrl.startsWith("https://", ignoreCase = true)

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
                    imageVector = Icons.Default.Dns,
                    contentDescription = null,
                    tint = scheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Môi trường máy chủ & Sẵn sàng DNS HTTPS",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "Đang hoạt động: ${endpointSettings.environment.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                SemanticPillBadge(
                    label = if (endpointSettings.isHttps) "HTTPS TLS" else "HTTP Dev/Test",
                    icon = if (endpointSettings.isHttps) Icons.Default.Lock else Icons.Default.Warning,
                    containerColor = if (endpointSettings.isHttps) {
                        semantic.onlineContainer
                    } else {
                        semantic.warningContainer
                    },
                    contentColor = if (endpointSettings.isHttps) {
                        semantic.onOnlineContainer
                    } else {
                        semantic.onWarningContainer
                    }
                )
            }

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
                        label = { Text(env.name) },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                }
            }

            OutlinedTextField(
                value = draftOriginOverride,
                onValueChange = { draftOriginOverride = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Custom Origin URL (tùy chọn — để trống dùng mặc định)") },
                placeholder = { Text(draftEnvironment.defaultOriginUrl) },
                isError = isInvalidProductionHttp,
                supportingText = {
                    if (isInvalidProductionHttp) {
                        Text("PRODUCTION bắt buộc sử dụng giao thức bảo mật https://")
                    } else {
                        Text("Mặc định của ${draftEnvironment.name}: ${draftEnvironment.defaultOriginUrl}")
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Done
                )
            )

            Surface(
                shape = CornerTokens.Input,
                color = scheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(SpacingTokens.sm),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "API Base URL: ${endpointSettings.apiBaseUrl}",
                        style = MaterialTheme.typography.labelMedium.tabularFigures(),
                        color = scheme.onSurface
                    )
                    Text(
                        text = "Health Probe: ${endpointSettings.healthUrl}",
                        style = MaterialTheme.typography.bodySmall.tabularFigures(),
                        color = scheme.onSurfaceVariant
                    )
                }
            }

            if (!feedbackMessage.isNullOrBlank()) {
                Surface(
                    shape = CornerTokens.Input,
                    color = if (isFeedbackError) scheme.errorContainer else semantic.onlineContainer,
                    contentColor = if (isFeedbackError) scheme.onErrorContainer else semantic.onOnlineContainer
                ) {
                    Text(
                        text = feedbackMessage,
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
                        onApplyEnvironment(
                            draftEnvironment,
                            draftOriginOverride.trim().takeIf { it.isNotEmpty() }
                        )
                    },
                    enabled = !isInvalidProductionHttp,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) {
                    Text("Áp dụng cấu hình")
                }
                OutlinedButton(
                    onClick = {
                        draftEnvironment = AppEnvironment.DEVELOPMENT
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

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = onCheckHealth,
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
                        Text("Đang kiểm tra /actuator/health…")
                    } else {
                        Icon(
                            imageVector = Icons.Default.NetworkCheck,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(SpacingTokens.xs))
                        Text("Kiểm tra kết nối (/actuator/health)")
                    }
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
                    Column(
                        modifier = Modifier.padding(SpacingTokens.sm),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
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
                                text = "Trạng thái: ${healthStatus.statusText} • Độ trễ: ${healthStatus.latencyMs} ms",
                                style = MaterialTheme.typography.labelLarge.tabularFigures()
                            )
                        }
                        Text(
                            text = "URL: ${healthStatus.checkedUrl}",
                            style = MaterialTheme.typography.bodySmall.tabularFigures()
                        )
                        if (!healthStatus.errorDetail.isNullOrBlank()) {
                            Text(
                                text = "Chi tiết lỗi: ${healthStatus.errorDetail}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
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
