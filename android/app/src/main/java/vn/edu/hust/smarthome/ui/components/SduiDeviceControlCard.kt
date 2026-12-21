package vn.edu.hust.smarthome.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import vn.edu.hust.smarthome.domain.model.DeviceRpcSupport
import vn.edu.hust.smarthome.domain.model.RpcMinRole
import vn.edu.hust.smarthome.domain.model.SduiComponent
import vn.edu.hust.smarthome.domain.model.SduiComponentType
import vn.edu.hust.smarthome.domain.model.SduiFormField
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

/**
 * Resolves SDUI `binding` paths (`telemetry.x`, `attributes.client.x`, `attributes.shared.x`)
 * against the latest known device values. Returns null when missing (never coerced to 0).
 */
class SduiBindingResolver(
    private val telemetry: Map<String, String>,
    private val clientAttributes: Map<String, String>,
    private val sharedAttributes: Map<String, String>
) {
    fun resolve(binding: String?): String? {
        val path = binding?.trim().orEmpty()
        if (path.isEmpty()) return null
        val raw = when {
            path.startsWith("telemetry.") -> telemetry[path.removePrefix("telemetry.")]
            path.startsWith("attributes.client.") -> clientAttributes[path.removePrefix("attributes.client.")]
            path.startsWith("attributes.shared.") -> sharedAttributes[path.removePrefix("attributes.shared.")]
            path.startsWith("attributes.") -> {
                val attrKey = path.removePrefix("attributes.")
                clientAttributes[attrKey] ?: sharedAttributes[attrKey]
            }
            else -> telemetry[path]
        }
        return raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    fun resolveWithFallback(binding: String?, fallback: String?): Pair<String?, Boolean> {
        resolve(binding)?.let { return it to false }
        val fb = resolve(fallback)
        return fb to (fb != null)
    }

    fun resolveBoolean(binding: String?): Boolean? = when (resolve(binding)?.lowercase(Locale.ROOT)) {
        "true", "1", "on" -> true
        "false", "0", "off" -> false
        else -> null
    }
}

/** Human-friendly Vietnamese value for SDUI `display` components. */
fun formatSduiDisplayValue(component: SduiComponent, raw: String?, usedFallback: Boolean): String {
    val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return component.nullText ?: "--"
    val key = component.binding?.substringAfterLast('.').orEmpty()
    val lower = trimmed.lowercase(Locale.ROOT)
    if (lower == "true" || lower == "false") {
        val on = lower == "true"
        return when {
            key.contains("motion") -> if (on) "Có chuyển động" else "Bình thường"
            key.contains("alarm") -> if (on) "Đang báo động" else "Tắt"
            else -> if (on) "Đang bật" else "Đang tắt"
        }
    }
    when (key) {
        "sensor_health" -> return when (lower) {
            "ok" -> "Tốt"
            "degraded" -> "Tín hiệu yếu"
            "fault" -> "Lỗi cảm biến"
            "uninitialized" -> "Đang khởi tạo"
            else -> trimmed
        }
        "mode" -> return formatOperationMode(trimmed)
        "security_mode" -> return formatSecurityMode(trimmed)
        "event_type" -> return formatSecurityEvent(trimmed)
        "trigger_source" -> return formatTriggerSource(trimmed)
        "thresholds_sync_status" -> return when (lower) {
            "applied" -> "Đã áp dụng"
            "synced", "ok" -> "Đã đồng bộ"
            "pending" -> "Đang đồng bộ"
            "failed", "error" -> "Lỗi đồng bộ"
            else -> trimmed
        }
        "fw_state" -> return when (lower) {
            "updated" -> "Đã cập nhật"
            "installed" -> "Đã cài đặt"
            "idle" -> "Sẵn sàng"
            "downloading" -> "Đang tải xuống"
            "verified" -> "Đã xác thực"
            "failed" -> "Cập nhật thất bại"
            else -> trimmed
        }
    }
    val number = trimmed.toDoubleOrNull()
    val fallbackKey = component.fallbackBinding?.substringAfterLast('.').orEmpty()
    val unit = if (usedFallback) {
        if (fallbackKey.contains("raw", ignoreCase = true) || fallbackKey.isEmpty()) {
            "mức sáng"
        } else {
            metricUnitForKey(fallbackKey).ifBlank { displayUnit(component.unit) }
        }
    } else {
        displayUnit(component.unit)
    }
    if (number != null && number.isFinite()) {
        val formatted = when {
            unit == "lux" -> formatLightLux(number).removeSuffix(" lux")
            number == Math.floor(number) && abs(number) < 1e12 -> number.toLong().toString()
            else -> String.format(Locale.US, "%.1f", number)
        }
        return when {
            unit.isBlank() -> formatted
            unit == "°" || unit == "%" -> "$formatted$unit"
            else -> "$formatted $unit"
        }
    }
    return trimmed
}

fun displayUnit(unit: String?): String = when (unit?.trim()?.lowercase(Locale.ROOT)) {
    null, "" -> ""
    "deg" -> "°"
    "adc" -> "mức sáng"
    else -> unit.trim()
}

private fun sduiIcon(icon: String?, type: SduiComponentType): ImageVector = when (icon?.lowercase(Locale.ROOT)) {
    "thermometer" -> Icons.Default.Thermostat
    "humidity" -> Icons.Default.WaterDrop
    "sun" -> Icons.Default.LightMode
    "lamp" -> Icons.Default.Lightbulb
    "fan" -> Icons.Default.Air
    "motion" -> Icons.Default.Sensors
    "alarm" -> Icons.Default.NotificationsActive
    "volume_off" -> Icons.Default.NotificationsOff
    "door" -> Icons.Default.MeetingRoom
    "refresh" -> Icons.Default.Refresh
    else -> if (type == SduiComponentType.DISPLAY) Icons.Default.Info else Icons.Default.Tune
}

/**
 * Renders the minimal Server-Driven UI defined by `rpc-manifest.json` (`sdui.sections`).
 * `onCommand(componentId, method, params, actionLabel)` triggers `POST /devices/rpc/command`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SduiDeviceControlCard(
    support: DeviceRpcSupport,
    resolver: SduiBindingResolver,
    isHomeAdmin: Boolean,
    isDeviceOnline: Boolean,
    pendingComponentIds: Set<String>,
    onCommand: (componentId: String, method: String, params: Map<String, Any?>, actionLabel: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val manifest = support.manifest
    val sections = remember(manifest, isHomeAdmin) { manifest.visibleSections(isHomeAdmin) }
    val hasHiddenAdminSections = remember(manifest) {
        manifest.sections.any { section ->
            section.minRole == RpcMinRole.ADMIN && section.components.any { comp ->
                comp.type != SduiComponentType.UNKNOWN &&
                    (comp.rpcMethod.isNullOrBlank() || manifest.findMethod(comp.rpcMethod)?.isInternal != true)
            }
        }
    }
    val busy = pendingComponentIds.isNotEmpty()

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
                Icon(Icons.Default.Tune, contentDescription = null, tint = scheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Điều khiển thiết bị",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                    val version = support.firmwareVersion?.trim()?.takeIf { it.isNotEmpty() }
                    Text(
                        text = if (isHomeAdmin && version != null) {
                            "Phiên bản phần mềm $version"
                        } else {
                            "Đồng bộ trực tiếp với thiết bị"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                if (busy) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }

            if (!isDeviceOnline) {
                Surface(
                    shape = CornerTokens.Input,
                    color = semantic.warningContainer,
                    contentColor = semantic.onWarningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(SpacingTokens.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                    ) {
                        Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Thiết bị đang ngoại tuyến — lệnh điều khiển có thể không được phản hồi.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            if (sections.isEmpty()) {
                Text(
                    text = "Không có điều khiển nào khả dụng cho vai trò của bạn.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }

            sections.forEachIndexed { index, section ->
                if (index > 0) HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant
                )
                section.components.forEach { comp ->
                    val methodSpec = manifest.findMethod(comp.rpcMethod)
                    val isAdminRestricted = methodSpec != null &&
                        !methodSpec.isInternal &&
                        methodSpec.minRole == RpcMinRole.ADMIN &&
                        !isHomeAdmin
                    val canInvoke = !comp.rpcMethod.isNullOrBlank() && manifest.canInvoke(comp.rpcMethod, isHomeAdmin)
                    val isPending = comp.id in pendingComponentIds
                    val enabled = !isPending && canInvoke
                    when (comp.type) {
                        SduiComponentType.DISPLAY -> SduiDisplayRow(comp, resolver)
                        SduiComponentType.SWITCH -> SduiSwitchRow(comp, resolver, enabled, isPending, isAdminRestricted, onCommand)
                        SduiComponentType.SELECT -> SduiSelectRow(comp, resolver, enabled, isPending, isAdminRestricted, onCommand)
                        SduiComponentType.SLIDER -> SduiSliderRow(comp, resolver, enabled, isPending, isAdminRestricted, onCommand)
                        SduiComponentType.BUTTON -> SduiButtonRow(comp, enabled, isPending, isAdminRestricted, onCommand)
                        SduiComponentType.FORM -> SduiFormBlock(comp, resolver, enabled, isPending, isAdminRestricted, onCommand)
                        SduiComponentType.UNKNOWN -> Unit
                    }
                }
            }

            if (hasHiddenAdminSections && !isHomeAdmin) {
                Text(
                    text = "Một số cấu hình nâng cao chỉ hiển thị với Chủ nhà.",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SduiRowSurface(content: @Composable () -> Unit) {
    Surface(
        shape = CornerTokens.Input,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = SpacingTokens.md, vertical = SpacingTokens.xs)) {
            content()
        }
    }
}

@Composable
private fun SduiLabelBlock(comp: SduiComponent, subtitle: String?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.sm)
    ) {
        Icon(sduiIcon(comp.icon, comp.type), contentDescription = null, tint = scheme.primary)
        Column {
            Text(comp.label, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
            val sub = subtitle ?: comp.description
            if (!sub.isNullOrBlank()) {
                Text(sub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun AdminOnlyNote(showAdminOnlyNote: Boolean) {
    if (showAdminOnlyNote) {
        Text(
            text = "Chỉ Chủ nhà mới có quyền thay đổi mục này.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SduiDisplayRow(comp: SduiComponent, resolver: SduiBindingResolver) {
    val (raw, usedFallback) = resolver.resolveWithFallback(comp.binding, comp.fallbackBinding)
    SduiRowSurface {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = SpacingTokens.xxs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SduiLabelBlock(comp, subtitle = null, modifier = Modifier.weight(1f))
            Text(
                text = formatSduiDisplayValue(comp, raw, usedFallback),
                style = MaterialTheme.typography.titleMedium.tabularFigures(),
                fontWeight = FontWeight.SemiBold,
                color = if (raw == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SduiSwitchRow(
    comp: SduiComponent,
    resolver: SduiBindingResolver,
    enabled: Boolean,
    isPending: Boolean,
    showAdminOnlyNote: Boolean,
    onCommand: (String, String, Map<String, Any?>, String) -> Unit
) {
    val current = resolver.resolveBoolean(comp.binding)
    val stateText = when (current) {
        true -> "Đang bật"
        false -> "Đang tắt"
        null -> "Chưa rõ trạng thái"
    }
    SduiRowSurface {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SduiLabelBlock(comp, subtitle = stateText, modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier.defaultMinSize(minWidth = 52.dp, minHeight = SpacingTokens.TouchMin),
                contentAlignment = Alignment.Center
            ) {
                if (isPending) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Switch(
                        checked = current == true,
                        enabled = enabled && comp.paramKey != null,
                        onCheckedChange = { next ->
                            val key = comp.paramKey ?: return@Switch
                            onCommand(
                                comp.id,
                                comp.rpcMethod.orEmpty(),
                                mapOf(key to next),
                                "${if (next) "Bật" else "Tắt"} ${comp.label.lowercase(Locale.forLanguageTag("vi"))}"
                            )
                        }
                    )
                }
            }
        }
        if (!comp.description.isNullOrBlank()) {
            Text(comp.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AdminOnlyNote(showAdminOnlyNote)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SduiSelectRow(
    comp: SduiComponent,
    resolver: SduiBindingResolver,
    enabled: Boolean,
    isPending: Boolean,
    showAdminOnlyNote: Boolean,
    onCommand: (String, String, Map<String, Any?>, String) -> Unit
) {
    val current = resolver.resolve(comp.binding)
    val unmatchedSubtitle = remember(current, comp.options, comp.binding) {
        if (current != null && comp.options.none { current.equals(it.value.trim(), ignoreCase = true) }) {
            "Hiện tại: ${formatSduiDisplayValue(comp, current, false)}"
        } else {
            null
        }
    }
    SduiRowSurface {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SduiLabelBlock(comp, subtitle = unmatchedSubtitle, modifier = Modifier.weight(1f))
            if (isPending) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }
        if (unmatchedSubtitle != null && !comp.description.isNullOrBlank()) {
            Text(comp.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (comp.options.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs),
                modifier = Modifier.padding(top = SpacingTokens.xxs)
            ) {
                comp.options.forEach { opt ->
                    val selected = current != null && current.equals(opt.value.trim(), ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        enabled = enabled && comp.paramKey != null,
                        onClick = {
                            val key = comp.paramKey ?: return@FilterChip
                            if (!selected) {
                                onCommand(comp.id, comp.rpcMethod.orEmpty(), mapOf(key to opt.value), "${comp.label}: ${opt.label}")
                            }
                        },
                        label = { Text(opt.label) },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                }
            }
        }
        AdminOnlyNote(showAdminOnlyNote)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SduiSliderRow(
    comp: SduiComponent,
    resolver: SduiBindingResolver,
    enabled: Boolean,
    isPending: Boolean,
    showAdminOnlyNote: Boolean,
    onCommand: (String, String, Map<String, Any?>, String) -> Unit
) {
    val min = (comp.min ?: 0.0).toFloat()
    val step = (comp.step ?: 1.0).toFloat().coerceAtLeast(0.0001f)
    val max = (comp.max ?: 100.0).toFloat().coerceAtLeast(min + step)
    val reported = resolver.resolve(comp.binding)?.toFloatOrNull()?.takeIf { it.isFinite() }
    val unit = displayUnit(comp.unit)
    var dragging by remember(comp.id) { mutableStateOf(false) }
    var localValue by remember(comp.id) { mutableFloatStateOf((reported ?: min).coerceIn(min, max)) }

    // Hold localValue while dragging or waiting for RPC completion to prevent visual snap-back flicker;
    // sync back to reported once idle (both on success and on failure/revert).
    LaunchedEffect(reported, isPending, dragging, min, max) {
        if (!dragging && !isPending && reported != null) {
            localValue = reported.coerceIn(min, max)
        }
    }

    val rawSteps = ((max - min) / step).roundToInt() - 1
    val stepsCount = if (rawSteps in 0..200) rawSteps else 0

    fun snapValue(value: Float): Float =
        (min + (((value - min) / step).roundToInt() * step)).coerceIn(min, max)

    fun send(value: Float) {
        val key = comp.paramKey ?: return
        val snapped = snapValue(value)
        val asNumber: Number = if (step >= 1f && step == step.roundToInt().toFloat()) snapped.roundToInt() else snapped.toDouble()
        onCommand(comp.id, comp.rpcMethod.orEmpty(), mapOf(key to asNumber), "${comp.label}: ${formatSliderValue(snapped, unit)}")
    }

    val effectiveValue = if (dragging || isPending) localValue else reported

    SduiRowSurface {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SduiLabelBlock(
                comp,
                subtitle = "Hiện tại: ${reported?.let { formatSliderValue(it, unit) } ?: "--"}",
                modifier = Modifier.weight(1f)
            )
            if (isPending) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(
                    if (reported != null || dragging) formatSliderValue(localValue, unit) else "--",
                    style = MaterialTheme.typography.titleMedium.tabularFigures(),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (!comp.description.isNullOrBlank()) {
            Text(comp.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            value = localValue.coerceIn(min, max),
            onValueChange = {
                dragging = true
                localValue = it
            },
            onValueChangeFinished = {
                val snapped = snapValue(localValue)
                localValue = snapped
                dragging = false
                send(snapped)
            },
            valueRange = min..max,
            steps = stepsCount,
            enabled = enabled && comp.paramKey != null
        )
        if (comp.presets.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                comp.presets.forEach { preset ->
                    val p = preset.toFloat().coerceIn(min, max)
                    FilterChip(
                        selected = effectiveValue != null && abs(effectiveValue - p) < step / 2f,
                        enabled = enabled && comp.paramKey != null,
                        onClick = {
                            localValue = p
                            send(p)
                        },
                        label = { Text(formatSliderValue(p, unit)) },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                }
            }
        }
        AdminOnlyNote(showAdminOnlyNote)
    }
}

private fun formatSliderValue(value: Float, unit: String): String {
    val text = if (value == value.roundToInt().toFloat()) value.roundToInt().toString()
    else String.format(Locale.US, "%.1f", value)
    return when {
        unit.isBlank() -> text
        unit == "°" || unit == "%" -> "$text$unit"
        else -> "$text $unit"
    }
}

@Composable
private fun SduiButtonRow(
    comp: SduiComponent,
    enabled: Boolean,
    isPending: Boolean,
    showAdminOnlyNote: Boolean,
    onCommand: (String, String, Map<String, Any?>, String) -> Unit
) {
    var confirmOpen by remember(comp.id) { mutableStateOf(false) }
    LaunchedEffect(enabled) {
        if (!enabled && confirmOpen) confirmOpen = false
    }
    SduiRowSurface {
        FilledTonalButton(
            onClick = {
                if (comp.confirmMessage.isNullOrBlank()) {
                    onCommand(comp.id, comp.rpcMethod.orEmpty(), emptyMap(), comp.label)
                } else {
                    confirmOpen = true
                }
            },
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = SpacingTokens.xxs)
                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
        ) {
            if (isPending) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(sduiIcon(comp.icon, comp.type), contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(comp.label)
        }
        if (!comp.description.isNullOrBlank()) {
            Text(comp.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AdminOnlyNote(showAdminOnlyNote)
    }
    if (confirmOpen && enabled) {
        AlertDialog(
            onDismissRequest = { confirmOpen = false },
            title = { Text(comp.label) },
            text = { Text(comp.confirmMessage.orEmpty()) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmOpen = false
                        onCommand(comp.id, comp.rpcMethod.orEmpty(), emptyMap(), comp.label)
                    },
                    enabled = enabled,
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) { Text("Xác nhận") }
            },
            dismissButton = {
                TextButton(
                    onClick = { confirmOpen = false },
                    modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                ) { Text("Hủy") }
            }
        )
    }
}

@Composable
private fun SduiFormBlock(
    comp: SduiComponent,
    resolver: SduiBindingResolver,
    enabled: Boolean,
    isPending: Boolean,
    showAdminOnlyNote: Boolean,
    onCommand: (String, String, Map<String, Any?>, String) -> Unit
) {
    val resolvedValues = comp.fields.associate { f -> f.paramKey to (resolver.resolve(f.binding) ?: "") }
    var values by remember(comp.id) { mutableStateOf(resolvedValues) }
    var lastResolvedValues by remember(comp.id) { mutableStateOf(resolvedValues) }
    var dirtyFields by remember(comp.id) { mutableStateOf(emptySet<String>()) }
    var submittedSnapshot by remember(comp.id) { mutableStateOf<Map<String, String>?>(null) }
    var localError by remember(comp.id) { mutableStateOf<String?>(null) }

    // Preserve user edits while typing or retrying after an error, while cleanly syncing
    // untouched fields and clearing dirty flags only when server attributes actually reflect the submission.
    LaunchedEffect(resolvedValues) {
        val prevResolved = lastResolvedValues
        lastResolvedValues = resolvedValues
        val submitted = submittedSnapshot
        val remainingDirty = dirtyFields.filterTo(mutableSetOf()) { key ->
            val resolvedChanged = resolvedValues[key] != prevResolved[key]
            val syncedAfterSubmit = submitted != null && values[key] == submitted[key] && resolvedChanged
            !syncedAfterSubmit
        }
        if (remainingDirty != dirtyFields) {
            dirtyFields = remainingDirty
        }
        if (remainingDirty.isEmpty()) {
            submittedSnapshot = null
        }
        values = comp.fields.associate { f ->
            val key = f.paramKey
            key to if (key in remainingDirty) values[key].orEmpty() else resolvedValues[key].orEmpty()
        }
    }

    SduiRowSurface {
        Text(comp.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = SpacingTokens.xxs))
        if (!comp.description.isNullOrBlank()) {
            Text(comp.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        comp.fields.forEach { field ->
            val isText = field.inputType.equals("string", ignoreCase = true) ||
                field.inputType.equals("text", ignoreCase = true)
            val isInteger = field.inputType.equals("integer", ignoreCase = true)
            val keyboardType = when {
                isText -> KeyboardType.Text
                isInteger -> KeyboardType.Number
                else -> KeyboardType.Decimal
            }
            OutlinedTextField(
                value = values[field.paramKey].orEmpty(),
                onValueChange = { text ->
                    val normalized = if (isText) text else text.replace(',', '.')
                    values = values + (field.paramKey to normalized)
                    dirtyFields = dirtyFields + field.paramKey
                    localError = null
                },
                enabled = enabled,
                singleLine = true,
                label = { Text(fieldLabel(field)) },
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                modifier = Modifier.fillMaxWidth()
            )
        }
        localError?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Button(
            onClick = {
                val params = LinkedHashMap<String, Any?>()
                for (field in comp.fields) {
                    val text = values[field.paramKey].orEmpty().trim()
                    if (text.isEmpty()) continue
                    val isText = field.inputType.equals("string", ignoreCase = true) ||
                        field.inputType.equals("text", ignoreCase = true)
                    val isInteger = field.inputType.equals("integer", ignoreCase = true)
                    if (isText) {
                        params[field.paramKey] = text
                        continue
                    }
                    val number = text.toDoubleOrNull()
                    if (number == null || !number.isFinite()) {
                        localError = "${field.label}: giá trị không hợp lệ."
                        return@Button
                    }
                    if (isInteger && number != Math.floor(number)) {
                        localError = "${field.label}: vui lòng nhập số nguyên."
                        return@Button
                    }
                    if ((field.min != null && number < field.min) || (field.max != null && number > field.max)) {
                        val minText = field.min?.let(::formatBoundNumber) ?: "-∞"
                        val maxText = field.max?.let(::formatBoundNumber) ?: "∞"
                        localError = "${field.label}: phải nằm trong khoảng $minText – $maxText."
                        return@Button
                    }
                    params[field.paramKey] = if (isInteger) number.toLong() else number
                }
                if (params.isEmpty()) {
                    localError = "Vui lòng nhập ít nhất một giá trị."
                    return@Button
                }
                submittedSnapshot = values
                onCommand(comp.id, comp.rpcMethod.orEmpty(), params, comp.submitLabel ?: comp.label)
            },
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = SpacingTokens.xs)
                .defaultMinSize(minHeight = SpacingTokens.TouchMin)
        ) {
            if (isPending) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(comp.submitLabel ?: "Lưu")
        }
        AdminOnlyNote(showAdminOnlyNote)
    }
}

private fun formatBoundNumber(value: Double): String =
    if (value == Math.floor(value) && abs(value) < 1e12) value.toLong().toString() else value.toString()

private fun fieldLabel(field: SduiFormField): String {
    val unit = displayUnit(field.unit)
    return if (unit.isBlank()) field.label else "${field.label} ($unit)"
}
