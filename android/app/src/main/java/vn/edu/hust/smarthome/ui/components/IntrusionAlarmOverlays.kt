package vn.edu.hust.smarthome.ui.components

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import vn.edu.hust.smarthome.core.alert.ActiveIntrusionAlarm
import vn.edu.hust.smarthome.core.alert.IntrusionAlertSettings
import vn.edu.hust.smarthome.domain.repository.FcmPushSyncState
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens

/**
 * One-time opt-in consent dialog shown after login so the user explicitly approves
 * intrusion notifications and alarm ringing (and grants POST_NOTIFICATIONS on Android 13+).
 */
@Composable
fun IntrusionAlertOptInDialog(
    hasNotificationPermission: () -> Boolean,
    onAllow: () -> Unit,
    onDefer: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Even if the user denies OS notification banners, in-app alarm siren & modal still work if opted in.
        onAllow()
    }

    AlertDialog(
        onDismissRequest = onDefer,
        icon = {
            Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "Bật cảnh báo đột nhập?",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                Text(
                    text = "Cho phép ứng dụng gửi thông báo khẩn cấp và réo chuông báo động khi cảm biến an ninh phát hiện chuyển động ở chế độ Vắng nhà hoặc còi báo động kích hoạt.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant
                )
                Text(
                    text = "Bạn có thể bật, tắt chuông hoặc tùy chỉnh bất cứ lúc nào trong mục Tài khoản.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onAllow()
                    }
                },
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                Text("Cho phép")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDefer,
                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                Text("Để sau")
            }
        }
    )
}

/**
 * High-visibility urgent modal shown over any screen when an intrusion alarm is active.
 */
@Composable
fun ActiveIntrusionAlarmDialog(
    alarm: ActiveIntrusionAlarm,
    isSilencingDevice: Boolean,
    silenceFeedback: String?,
    onDismissPhoneAlarm: () -> Unit,
    onSilenceDeviceAlarm: () -> Unit,
    onOpenDevice: (String) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val infiniteTransition = rememberInfiniteTransition(label = "intrusion_pulse")
    val iconScale by infiniteTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse
        ),
        label = "intrusion_icon_scale"
    )

    AlertDialog(
        onDismissRequest = onDismissPhoneAlarm,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        ),
        containerColor = scheme.surfaceContainerHigh,
        icon = {
            Surface(
                shape = CornerTokens.Card,
                color = semantic.alertContainer,
                contentColor = semantic.onAlertContainer
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(SpacingTokens.sm)
                        .size(34.dp)
                        .scale(iconScale)
                )
            }
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
            ) {
                Text(
                    text = alarm.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = semantic.alert
                )
                if (alarm.isSimulatedTest) {
                    Surface(
                        shape = CornerTokens.Badge,
                        color = semantic.warningContainer,
                        contentColor = semantic.onWarningContainer
                    ) {
                        Text(
                            text = "Thử nghiệm chuông cảnh báo",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = SpacingTokens.xs, vertical = 2.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.sm)) {
                Text(
                    text = alarm.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface
                )
                Text(
                    text = "Thời điểm: ${formatDateTimeFriendly(alarm.triggeredAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
                if (!silenceFeedback.isNullOrBlank()) {
                    Surface(
                        shape = CornerTokens.Input,
                        color = scheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, scheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = silenceFeedback,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurface,
                            modifier = Modifier.padding(SpacingTokens.sm)
                        )
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                    Button(
                        onClick = onDismissPhoneAlarm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.alert,
                            contentColor = scheme.onError
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(SpacingTokens.xs))
                        Text("Tắt chuông điện thoại")
                    }

                    if (!alarm.isSimulatedTest && alarm.canSilenceDevice && !alarm.deviceId.isNullOrBlank()) {
                        FilledTonalButton(
                            onClick = onSilenceDeviceAlarm,
                            enabled = !isSilencingDevice,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            if (isSilencingDevice) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                Text("Đang gửi lệnh tắt còi…")
                            } else {
                                Icon(
                                    imageVector = Icons.Default.NotificationsOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                                Text("Tắt còi trên thiết bị")
                            }
                        }
                    }

                    if (!alarm.isSimulatedTest && !alarm.deviceId.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = {
                                onDismissPhoneAlarm()
                                onOpenDevice(alarm.deviceId)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(SpacingTokens.xs))
                            Text("Xem thiết bị an ninh")
                        }
                    }
                }
            }
        },
        confirmButton = {}
    )
}

/**
 * Settings card placed in ProfileScreen allowing the user to enable/disable intrusion alerts,
 * toggle alarm siren and vibration, grant OS notification permission, and test the alarm.
 */
@Composable
fun IntrusionAlertSettingsCard(
    settings: IntrusionAlertSettings,
    fcmSyncState: FcmPushSyncState = FcmPushSyncState.IDLE,
    hasNotificationPermission: () -> Boolean,
    onSetAlertsEnabled: (Boolean) -> Unit,
    onSetSirenEnabled: (Boolean) -> Unit,
    onSetVibrateEnabled: (Boolean) -> Unit,
    onTestAlarm: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors

    var osPermissionGranted by remember { mutableStateOf(hasNotificationPermission()) }
    var pendingTestAfterPermission by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                osPermissionGranted = hasNotificationPermission()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        osPermissionGranted = granted || hasNotificationPermission()
        onSetAlertsEnabled(true)
        if (pendingTestAfterPermission) {
            pendingTestAfterPermission = false
            onTestAlarm()
        }
    }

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
                    imageVector = Icons.Default.Shield,
                    contentDescription = null,
                    tint = scheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cảnh báo đột nhập",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "Thông báo và réo chuông khi phát hiện chuyển động ở chế độ Vắng nhà",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }

            SettingSwitchRow(
                title = "Nhận cảnh báo đột nhập",
                subtitle = when {
                    !settings.alertsEnabled -> "Đang tắt"
                    fcmSyncState == FcmPushSyncState.REGISTERED -> "Đang bật (nhận cảnh báo cả khi đóng ứng dụng)"
                    fcmSyncState == FcmPushSyncState.SYNCING -> "Đang bật • Đang đồng bộ nhận thông báo nền…"
                    fcmSyncState == FcmPushSyncState.ERROR -> "Đang bật • Chưa đồng bộ được thông báo nền"
                    else -> "Đang bật theo dõi trực tiếp"
                },
                checked = settings.alertsEnabled,
                enabled = true,
                onCheckedChange = { enable ->
                    if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onSetAlertsEnabled(enable)
                    }
                }
            )

            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))

            SettingSwitchRow(
                title = "Réo chuông báo động",
                subtitle = "Phát chuông báo thức lớn trên điện thoại cho tới khi bạn tắt",
                checked = settings.sirenEnabled,
                enabled = settings.alertsEnabled,
                onCheckedChange = onSetSirenEnabled
            )

            SettingSwitchRow(
                title = "Rung cảnh báo",
                subtitle = "Rung liên hồi kèm thông báo khẩn cấp",
                checked = settings.vibrateEnabled,
                enabled = settings.alertsEnabled,
                onCheckedChange = onSetVibrateEnabled
            )

            if (settings.alertsEnabled && !osPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Surface(
                    shape = CornerTokens.Input,
                    color = semantic.warningContainer,
                    contentColor = semantic.onWarningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(SpacingTokens.sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        Text(
                            text = "Quyền thông báo hệ thống đang bị tắt — điện thoại vẫn réo chuông khi mở ứng dụng, nhưng nên bật thông báo để nhận cảnh báo kịp thời.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedButton(
                            onClick = { openAppNotificationSettings(context) },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        ) {
                            Text("Mở cài đặt thông báo")
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission()) {
                        pendingTestAfterPermission = true
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onTestAlarm()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = SpacingTokens.TouchMin)
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(SpacingTokens.xs))
                Text("Thử thông báo & chuông cảnh báo")
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SpacingTokens.TouchMin),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = SpacingTokens.sm)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (enabled) scheme.onSurface else scheme.onSurfaceVariant
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
