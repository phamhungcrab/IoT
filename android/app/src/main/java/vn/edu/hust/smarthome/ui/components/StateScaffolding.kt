package vn.edu.hust.smarthome.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import vn.edu.hust.smarthome.core.result.AppError
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

@Composable
fun ConnectivityBanner(
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val semantic = SmartHomeThemeTokens.semanticColors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        color = semantic.warningContainer,
        contentColor = semantic.onWarningContainer,
        shape = CornerTokens.Card
    ) {
        Row(
            modifier = Modifier.padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.WifiOff,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (onRetry != null) {
                Spacer(modifier = Modifier.width(SpacingTokens.sm))
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SpacingTokens.TouchMin,
                        minHeight = SpacingTokens.TouchMin
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(SpacingTokens.xxs))
                    Text("Thử lại")
                }
            }
        }
    }
}

@Composable
fun SkeletonCardList(
    count: Int = 3,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "skeleton_pulse")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeleton_alpha"
    )
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Đang tải dữ liệu" },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
    ) {
        repeat(count) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(alpha),
                shape = CornerTokens.Card,
                colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainer)
            ) {
                Column(
                    modifier = Modifier.padding(SpacingTokens.md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .width(150.dp)
                                .height(18.dp)
                                .clip(CornerTokens.Badge)
                                .background(scheme.surfaceContainerHighest)
                        )
                        Box(
                            modifier = Modifier
                                .width(72.dp)
                                .height(18.dp)
                                .clip(CornerTokens.Badge)
                                .background(scheme.surfaceContainerHighest)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(110.dp)
                            .height(14.dp)
                            .clip(CornerTokens.Badge)
                            .background(scheme.surfaceContainerHighest)
                    )
                    Spacer(modifier = Modifier.height(SpacingTokens.xxs))
                    Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)) {
                        repeat(3) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(CornerTokens.Input)
                                    .background(scheme.surfaceContainerHigh)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    supportingMetadata: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val scheme = MaterialTheme.colorScheme
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow),
        border = BorderStroke(1.dp, scheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SpacingTokens.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
        ) {
            Surface(
                shape = CornerTokens.Card,
                color = scheme.primaryContainer,
                contentColor = scheme.onPrimaryContainer
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(SpacingTokens.sm)
                        .size(28.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!supportingMetadata.isNullOrBlank()) {
                Surface(
                    shape = CornerTokens.Input,
                    color = scheme.surfaceContainerHigh
                ) {
                    Text(
                        text = supportingMetadata,
                        style = MaterialTheme.typography.labelLarge.tabularFigures(),
                        color = scheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(
                            horizontal = SpacingTokens.md,
                            vertical = SpacingTokens.xs
                        )
                    )
                }
            }
            if (!actionLabel.isNullOrBlank() && onAction != null) {
                Spacer(modifier = Modifier.height(SpacingTokens.xxs))
                FilledTonalButton(
                    onClick = onAction,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SpacingTokens.TouchMin,
                        minHeight = SpacingTokens.TouchMin
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun ErrorStateCard(
    error: AppError,
    canRetry: Boolean = true,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors

    val (icon, title, isWarningTone) = when (error) {
        is AppError.Offline -> Triple(Icons.Default.WifiOff, "Mất kết nối tới máy chủ", true)
        is AppError.Timeout -> Triple(Icons.Default.Schedule, "Hết thời gian chờ phản hồi", true)
        is AppError.Forbidden -> Triple(Icons.Default.Lock, "Không đủ quyền truy cập (HTTP 403)", false)
        is AppError.Unauthorized -> Triple(Icons.Default.Lock, "Phiên đăng nhập không hợp lệ (HTTP 401)", false)
        is AppError.InvalidCredentials -> Triple(Icons.Default.Lock, "Thông tin xác thực không đúng", false)
        is AppError.NotFound -> Triple(Icons.Default.Warning, "Không tìm thấy tài nguyên (HTTP 404)", true)
        is AppError.Conflict -> Triple(Icons.Default.Warning, "Xung đột dữ liệu (HTTP 409)", true)
        is AppError.ValidationError -> Triple(Icons.Default.Warning, "Dữ liệu không hợp lệ (HTTP 400)", true)
        is AppError.ServerError -> Triple(
            Icons.Default.ErrorOutline,
            "Lỗi máy chủ (HTTP ${error.statusCode})",
            false
        )
        is AppError.Unknown -> Triple(Icons.Default.ErrorOutline, "Đã xảy ra lỗi", false)
    }

    val containerColor = if (isWarningTone) semantic.warningContainer else scheme.errorContainer
    val contentColor = if (isWarningTone) semantic.onWarningContainer else scheme.onErrorContainer

    Card(
        modifier = modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Assertive },
        shape = CornerTokens.Card,
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor
        )
    ) {
        Column(
            modifier = Modifier.padding(SpacingTokens.md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Text(
                text = error.userMessage,
                style = MaterialTheme.typography.bodyMedium
            )
            if (error is AppError.ValidationError && error.fieldErrors.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(top = SpacingTokens.xxs),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    error.fieldErrors.forEach { (field, msg) ->
                        Text(
                            text = "• $field: $msg",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            if (error is AppError.ServerError && !error.traceId.isNullOrBlank()) {
                Text(
                    text = "Trace ID: ${error.traceId}",
                    style = MaterialTheme.typography.labelSmall.tabularFigures()
                )
            }
            if (canRetry && onRetry != null) {
                Spacer(modifier = Modifier.height(SpacingTokens.xxs))
                Button(
                    onClick = onRetry,
                    modifier = Modifier.defaultMinSize(
                        minWidth = SpacingTokens.TouchMin,
                        minHeight = SpacingTokens.TouchMin
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(SpacingTokens.xs))
                    Text("Thử lại")
                }
            }
        }
    }
}
