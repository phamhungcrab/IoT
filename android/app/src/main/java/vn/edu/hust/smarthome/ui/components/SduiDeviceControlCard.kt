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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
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
import androidx.compose.material.icons.filled.CloudOff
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
            path.startsWith("attributes.") -> clientAttributes[path.removePrefix("attributes.")]
            else -> telemetry[path]
        }
        return raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
    }

    fun resolveWithFallback(binding: String?, fallback: String?): Pair<String?, Boolean> {
        resolve(binding)?.let { return it to false }
        return resolve(fallback) to true
    }

    fun resolveBoolean(binding: String?): Boolean? = when (resolve(binding)?.lowercase(Locale.ROOT)) {
        "true", "1", "on" -> true
        "false", "0", "off" -> false
        else -> null
    }
}

/** Human-friendly Vietnamese value for SDUI `display` components. */
fun formatSduiDisplayValue(component: SduiComponent, raw: String?, usedFallback: Boolean): String {
    if (raw == null) return component.nullText ?: "--"
    val key = component.binding?.substringAfterLast('.').orEmpty()
    val lower = raw.lowercase(Locale.ROOT)
    if (lower == "true" || lower == "false") {
        val on = lower == "true"
        return when {
            key.contains("motion") -> if (on) "Có chuyển động" else "Bình thường"
            key.contains("alarm") -> if (on) "Đang báo động" else "Tắt"
            else -> if (on) "Bật" else "Tắt"
        }
    }
    when (key) {
        "sensor_health" -> return when (lower) {
            "ok" -> "Tốt"
            "degraded" -> "Tín hiệu yếu"
            "fault" -> "Lỗi cảm biến"
            "uninitialized" -> "Đang khởi tạo"
            else -> raw
        }
        "mode" -> return formatOperationMode(raw)
        "security_mode" -> return formatSecurityMode(raw)
        "event_type" -> return formatSecurityEvent(raw)
        "trigger_source" -> return formatTriggerSource(raw)
    }
    val number = raw.toDoubleOrNull()
    val unit = if (usedFallback) "mức sáng" else displayUnit(component.unit)
    if (number != null) {
        val formatted = when {
            unit == "lux" -> formatLightLux(number).removeSuffix(" lux")
            number == Math.floor(number) && abs(number) < 1e12 -> number.toLong().toString()
            else -> String.format(Locale.US, "%.1f", number)
        }
        return if (unit.isBlank()) formatted else if (unit == "°") "$formatted°" else "$formatted $unit"
    }
    return raw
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
    val hiddenAdminSections = if (manifest.sections.any { it.minRole == RpcMinRole.ADMIN }) 1 else 0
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
                    val fw = listOfNotNull(support.firmwareTitle, support.firmwareVersion?.let { "v$it" })
                        .joinToString(" ")
                    Text(
                        text = if (fw.isBlank()) "Giao diện điều khiển do máy chủ cung cấp" else "Theo firmware $fw",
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
                            text = "Thiết bị đang ngoại tuyến — lệnh gửi đi có thể hết thời gian chờ.",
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
                    val canInvoke = comp.rpcMethod.isNullOrBlank() || manifest.canInvoke(comp.rpcMethod, isHomeAdmin)
                    val isPending = comp.id in pendingComponentIds
                    val enabled = !isPending && canInvoke
                    when (comp.type) {
                        SduiComponentType.DISPLAY -> SduiDisplayRow(comp, resolver)
                        SduiComponentType.SWITCH -> SduiSwitchRow(comp, resolver, enabled, isPending, canInvoke, onCommand)
                        SduiComponentType.SELECT -> SduiSelectRow(comp, resolver, enabled, isPending, canInvoke, onCommand)
                        SduiComponentType.SLIDER -> SduiSliderRow(comp, resolver, enabled, isPending, canInvoke, onCommand)
                        SduiComponentType.BUTTON -> SduiButtonRow(comp, enabled, isPending, canInvoke, onCommand)
                        SduiComponentType.FORM -> SduiFormBlock(comp, resolver, enabled, isPending, canInvoke, onCommand)
                        SduiComponentType.UNKNOWN -> Unit
                    }
                }
            }

            if (hiddenAdminSections > 0 && !isHomeAdmin) {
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
private fun AdminOnlyNote(canInvoke: Boolean) {
    if (!canInvoke) {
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
    canInvoke: Boolean,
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
            if (isPending) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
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
                            "${if (next) "Bật" else "Tắt"} ${comp.label.lowercase()}"
                        )
                    }
                )
            }
        }
        if (!comp.description.isNullOrBlank()) {
            Text(comp.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AdminOnlyNote(canInvoke)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SduiSelectRow(
    comp: SduiComponent,
    resolver: SduiBindingResolver,
    enabled: Boolean,
    isPending: Boolean,
    canInvoke: Boolean,
    onCommand: (String, String, Map<String, Any?>, String) -> Unit
) {
    val current = resolver.resolve(comp.binding)
    SduiRowSurface {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SduiLabelBlock(comp, subtitle = null, modifier = Modifier.weight(1f))
            if (isPending) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs),
            modifier = Modifier.padding(top = SpacingTokens.xxs)
        ) {
            comp.options.forEach { opt ->
                val selected = current.equals(opt.value, ignoreCase = true)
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
        AdminOnlyNote(canInvoke)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SduiSliderRow(
    comp: SduiComponent,
    resolver: SduiBindingResolver,
    enabled: Boolean,
    isPending: Boolean,
    canInvoke: Boolean,
    onCommand: (String, String, Map<String, Any?>, String) -> Unit
) {
    val min = (comp.min ?: 0.0).toFloat()
    val max = (comp.max ?: 100.0).toFloat().coerceAtLeast(min + 1f)
    val step = (comp.step ?: 1.0).toFloat().coerceAtLeast(0.0001f)
    val reported = resolver.resolve(comp.binding)?.toFloatOrNull()
    val unit = displayUnit(comp.unit)
    var dragging by remember(comp.id) { mutableStateOf(false) }
    var localValue by remember(comp.id) { mutableFloatStateOf(reported ?: min) }
    if (!dragging && reported != null && localValue != reported) {
        localValue = reported.coerceIn(min, max)
    }
    val stepsCount = (((max - min) / step).roundToInt() - 1).coerceIn(0, 200)

    fun send(value: Float) {
        val key = comp.paramKey ?: return
        val snapped = (min + (((value - min) / step).roundToInt() * step)).coerceIn(min, max)
        val asNumber: Number = if (step >= 1f && step == step.roundToInt().toFloat()) snapped.roundToInt() else snapped.toDouble()
        onCommand(comp.id, comp.rpcMethod.orEmpty(), mapOf(key to asNumber), "${comp.label}: ${formatSliderValue(snapped, unit)}")
    }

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
        Slider(
            value = localValue.coerceIn(min, max),
            onValueChange = {
                dragging = true
                localValue = it
            },
            onValueChangeFinished = {
                dragging = false
                send(localValue)
            },
            valueRange = min..max,
            steps = stepsCount,
            enabled = enabled && comp.paramKey != null
        )
        if (comp.presets.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs)) {
                comp.presets.forEach { preset ->
                    val p = preset.toFloat()
                    FilterChip(
                        selected = reported != null && abs(reported - p) < step / 2f,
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
        AdminOnlyNote(canInvoke)
    }
}

private fun formatSliderValue(value: Float, unit: String): String {
    val text = if (value == value.roundToInt().toFloat()) value.roundToInt().toString()
    else String.format(Locale.US, "%.1f", value)
    return when {
        unit.isBlank() -> text
        unit == "°" -> "$text°"
        else -> "$text $unit"
    }
}

@Composable
private fun SduiButtonRow(
    comp: SduiComponent,
    enabled: Boolean,
    isPending: Boolean,
    canInvoke: Boolean,
    onCommand: (String, String, Map<String, Any?>, String) -> Unit
) {
    var confirmOpen by remember(comp.id) { mutableStateOf(false) }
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
        AdminOnlyNote(canInvoke)
    }
    if (confirmOpen) {
        AlertDialog(
            onDismissRequest = { confirmOpen = false },
            title = { Text(comp.label) },
            text = { Text(comp.confirmMessage.orEmpty()) },
            confirmButton = {
                Button(onClick = {
                    confirmOpen = false
                    onCommand(comp.id, comp.rpcMethod.orEmpty(), emptyMap(), comp.label)
                }) { Text("Xác nhận") }
            },
            dismissButton = {
                TextButton(onClick = { confirmOpen = false }) { Text("Hủy") }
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
    canInvoke: Boolean,
    onCommand: (String, String, Map<String, Any?>, String) -> Unit
) {
    val initialValues = comp.fields.associate { f -> f.paramKey to (resolver.resolve(f.binding) ?: "") }
    var values by remember(comp.id, initialValues) { mutableStateOf(initialValues) }
    var localError by remember(comp.id) { mutableStateOf<String?>(null) }

    SduiRowSurface {
        Text(comp.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = SpacingTokens.xxs))
        comp.fields.forEach { field ->
            OutlinedTextField(
                value = values[field.paramKey].orEmpty(),
                onValueChange = { text ->
                    values = values + (field.paramKey to text.replace(',', '.'))
                    localError = null
                },
                enabled = enabled,
                singleLine = true,
                label = { Text(fieldLabel(field)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
                    val number = text.toDoubleOrNull()
                    if (number == null) {
                        localError = "${field.label}: giá trị không hợp lệ"
                        return@Button
                    }
                    if ((field.min != null && number < field.min) || (field.max != null && number > field.max)) {
                        localError = "${field.label}: phải trong khoảng ${field.min ?: "-∞"} – ${field.max ?: "∞"}"
                        return@Button
                    }
                    params[field.paramKey] = number
                }
                if (params.isEmpty()) {
                    localError = "Vui lòng nhập ít nhất một giá trị."
                    return@Button
                }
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
        AdminOnlyNote(canInvoke)
    }
}

private fun fieldLabel(field: SduiFormField): String {
    val unit = displayUnit(field.unit)
    return if (unit.isBlank()) field.label else "${field.label} ($unit)"
}
