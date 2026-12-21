package vn.edu.hust.smarthome.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import vn.edu.hust.smarthome.domain.model.DeviceTelemetryHistory
import vn.edu.hust.smarthome.domain.model.TelemetrySamplePoint
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

enum class TelemetryMetricSeries(
    val title: String
) {
    TEMPERATURE("Nhiệt độ"),
    HUMIDITY("Độ ẩm"),
    LIGHT("Ánh sáng")
}

private data class PlottedPoint(
    val label: String,
    val value: Double
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelemetrySessionChart(
    samples: List<TelemetrySamplePoint>,
    lightUnitHint: String = "lux",
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    var selectedSeries by remember { mutableStateOf(TelemetryMetricSeries.TEMPERATURE) }

    val activeUnit = when (selectedSeries) {
        TelemetryMetricSeries.TEMPERATURE -> "°C"
        TelemetryMetricSeries.HUMIDITY -> "%"
        TelemetryMetricSeries.LIGHT -> lightUnitHint
    }

    val seriesColor = when (selectedSeries) {
        TelemetryMetricSeries.TEMPERATURE -> semantic.chartTemp
        TelemetryMetricSeries.HUMIDITY -> semantic.chartHumidity
        TelemetryMetricSeries.LIGHT -> semantic.chartLight
    }

    val plottedPoints = remember(samples, selectedSeries) {
        samples.mapNotNull { pt ->
            val v = when (selectedSeries) {
                TelemetryMetricSeries.TEMPERATURE -> pt.temperatureC
                TelemetryMetricSeries.HUMIDITY -> pt.humidityPct
                TelemetryMetricSeries.LIGHT -> pt.lightValue
            }
            if (v != null && !v.isNaN() && !v.isInfinite()) {
                PlottedPoint(label = pt.label, value = v)
            } else {
                null
            }
        }
    }

    var selectedIndex by remember(plottedPoints.size, selectedSeries) {
        mutableIntStateOf((plottedPoints.size - 1).coerceAtLeast(0))
    }
    val safeIndex = selectedIndex.coerceIn(0, (plottedPoints.size - 1).coerceAtLeast(0))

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
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Biểu đồ theo dõi",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface
                )
                Text(
                    text = "Số liệu ghi nhận trực tiếp từ lúc mở màn hình",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
            ) {
                TelemetryMetricSeries.entries.forEach { series ->
                    FilterChip(
                        selected = selectedSeries == series,
                        onClick = { selectedSeries = series },
                        label = { Text(series.title) },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                }
            }

            if (plottedPoints.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp),
                    shape = CornerTokens.Input,
                    color = scheme.surfaceContainerLow
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(SpacingTokens.md)
                    ) {
                        Text(
                            text = "Chưa có dữ liệu ${selectedSeries.title.lowercase(Locale.forLanguageTag("vi"))}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val minVal = plottedPoints.minOf { it.value }
                val maxVal = plottedPoints.maxOf { it.value }
                val latestPoint = plottedPoints[safeIndex]

                Surface(
                    shape = CornerTokens.Input,
                    color = scheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SpacingTokens.sm, vertical = SpacingTokens.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Thời điểm ${latestPoint.label}",
                                style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatMetricValue(latestPoint.value, activeUnit),
                                style = MaterialTheme.typography.titleMedium.tabularFigures(),
                                fontWeight = FontWeight.Bold,
                                color = seriesColor
                            )
                        }
                        Spacer(modifier = Modifier.width(SpacingTokens.xs))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Thấp nhất: ${formatMetricValue(minVal, activeUnit)}",
                                style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = "Cao nhất: ${formatMetricValue(maxVal, activeUnit)}",
                                style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }

                PureCanvasLinePlot(
                    points = plottedPoints,
                    selectedIndex = safeIndex,
                    onSelectIndex = { idx -> selectedIndex = idx },
                    lineColor = seriesColor,
                    gridColor = scheme.outlineVariant,
                    cursorColor = scheme.onSurface,
                    accessibilitySummary = "Biểu đồ ${selectedSeries.title}, ${plottedPoints.size} điểm, giá trị ${formatMetricValue(latestPoint.value, activeUnit)}"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = plottedPoints.first().label,
                        style = MaterialTheme.typography.labelSmall.tabularFigures(),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    if (plottedPoints.size > 1) {
                        Text(
                            text = "Chạm hoặc kéo để xem chi tiết",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = SpacingTokens.xs)
                        )
                        Text(
                            text = plottedPoints.last().label,
                            style = MaterialTheme.typography.labelSmall.tabularFigures(),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    } else {
                        Text(
                            text = "1 điểm dữ liệu",
                            style = MaterialTheme.typography.labelSmall.tabularFigures(),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PureCanvasLinePlot(
    points: List<PlottedPoint>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    lineColor: Color,
    gridColor: Color,
    cursorColor: Color,
    accessibilitySummary: String
) {
    if (points.isEmpty()) return

    val minRaw = points.minOf { it.value }
    val maxRaw = points.maxOf { it.value }
    val delta = abs(maxRaw - minRaw)
    val pad = if (delta < 1e-6) max(abs(minRaw) * 0.05, 0.5) else delta * 0.12
    val paddedMin = minRaw - pad
    val paddedMax = maxRaw + pad
    val range = (paddedMax - paddedMin).coerceAtLeast(1e-6)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .semantics { contentDescription = accessibilitySummary }
            .pointerInput(points.size) {
                if (points.size > 1) {
                    val padH = 12.dp.toPx()
                    detectTapGestures { offset ->
                        val plotW = size.width.toFloat() - padH * 2f
                        if (plotW > 0f) {
                            val fraction = ((offset.x - padH) / plotW).coerceIn(0f, 1f)
                            val idx = (fraction * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
                }
            }
            .pointerInput(points.size) {
                if (points.size > 1) {
                    val padH = 12.dp.toPx()
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val plotW = size.width.toFloat() - padH * 2f
                        if (plotW > 0f) {
                            val fraction = ((change.position.x - padH) / plotW).coerceIn(0f, 1f)
                            val idx = (fraction * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                            onSelectIndex(idx)
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val padH = 12.dp.toPx()
            val padV = 14.dp.toPx()
            val plotWidth = (size.width - padH * 2f).coerceAtLeast(1f)
            val plotHeight = (size.height - padV * 2f).coerceAtLeast(1f)

            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
            listOf(0f, 0.5f, 1f).forEach { ratio ->
                val y = padV + plotHeight * ratio
                drawLine(
                    color = gridColor.copy(alpha = 0.6f),
                    start = Offset(padH, y),
                    end = Offset(padH + plotWidth, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash
                )
            }

            fun pointOffset(index: Int): Offset {
                val x = if (points.size == 1) {
                    padH + plotWidth / 2f
                } else {
                    padH + (index.toFloat() / (points.size - 1).toFloat()) * plotWidth
                }
                val normalized = ((points[index].value - paddedMin) / range).toFloat().coerceIn(0f, 1f)
                val y = padV + plotHeight * (1f - normalized)
                return Offset(x, y)
            }

            if (points.size == 1) {
                val center = pointOffset(0)
                drawLine(
                    color = lineColor.copy(alpha = 0.45f),
                    start = Offset(padH, center.y),
                    end = Offset(padH + plotWidth, center.y),
                    strokeWidth = 2.dp.toPx()
                )
                drawCircle(
                    color = lineColor,
                    radius = 6.dp.toPx(),
                    center = center
                )
            } else {
                val strokePath = Path()
                val fillPath = Path()
                val first = pointOffset(0)
                strokePath.moveTo(first.x, first.y)
                fillPath.moveTo(first.x, padV + plotHeight)
                fillPath.lineTo(first.x, first.y)

                for (i in 1 until points.size) {
                    val pt = pointOffset(i)
                    strokePath.lineTo(pt.x, pt.y)
                    fillPath.lineTo(pt.x, pt.y)
                }
                val last = pointOffset(points.size - 1)
                fillPath.lineTo(last.x, padV + plotHeight)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lineColor.copy(alpha = 0.25f),
                            lineColor.copy(alpha = 0.02f)
                        ),
                        startY = padV,
                        endY = padV + plotHeight
                    )
                )
                drawPath(
                    path = strokePath,
                    color = lineColor,
                    style = Stroke(
                        width = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                val selectedOffset = pointOffset(selectedIndex.coerceIn(0, points.lastIndex))
                drawLine(
                    color = cursorColor.copy(alpha = 0.45f),
                    start = Offset(selectedOffset.x, padV),
                    end = Offset(selectedOffset.x, padV + plotHeight),
                    strokeWidth = 1.2.dp.toPx(),
                    pathEffect = dash
                )
                drawCircle(
                    color = lineColor,
                    radius = 5.5.dp.toPx(),
                    center = selectedOffset
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.5.dp.toPx(),
                    center = selectedOffset
                )
            }
        }
    }
}

private fun formatMetricValue(value: Double, unit: String, metricKey: String? = null): String {
    if (metricKey in setOf("motion_detected", "alarm_on", "lamp_on", "fan_on")) {
        return when {
            abs(value) < 1e-6 -> when (metricKey) {
                "motion_detected" -> "Bình thường"
                else -> "Tắt"
            }
            abs(value - 1.0) < 1e-6 -> when (metricKey) {
                "motion_detected" -> "Có chuyển động"
                "alarm_on" -> "Báo động"
                else -> "Bật"
            }
            value in 0.0..1.0 -> "${(value * 100.0).roundToInt()}%"
            else -> String.format(Locale.US, "%.1f", value)
        }
    }
    val formatted = when {
        unit == "mức sáng" -> String.format(Locale.US, "%.0f", value)
        unit == "°" && abs(value - value.roundToInt()) < 1e-6 -> value.roundToInt().toString()
        unit == "lux" && abs(value) >= 10.0 -> String.format(Locale.US, "%.0f", value)
        unit.isBlank() && value == Math.floor(value) && abs(value) < 1e12 -> value.toLong().toString()
        else -> String.format(Locale.US, "%.1f", value)
    }
    return when {
        unit.isBlank() -> formatted
        unit == "°" || unit == "%" -> "$formatted$unit"
        else -> "$formatted $unit"
    }
}

enum class TelemetryHistoryRange(
    val label: String,
    val durationMs: Long,
    val intervalMs: Long
) {
    ONE_HOUR("1 giờ", 3_600_000L, 60_000L),
    SIX_HOURS("6 giờ", 21_600_000L, 300_000L),
    TWENTY_FOUR_HOURS("24 giờ", 86_400_000L, 900_000L),
    SEVEN_DAYS("7 ngày", 604_800_000L, 3_600_000L)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TelemetryHistoryChartCard(
    history: DeviceTelemetryHistory?,
    selectedRange: TelemetryHistoryRange,
    isLoading: Boolean,
    errorMessage: String?,
    onSelectRange: (TelemetryHistoryRange) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val semantic = SmartHomeThemeTokens.semanticColors
    val availableKeys = remember(history) {
        val preferred = listOf("temperature_c", "humidity_pct", "light_lux", "light_raw", "servo_angle")
        val internalNonMetricKeys = setOf("buffered", "uptime_ms")
        val rawKeys = history?.series?.keys.orEmpty().filter { k ->
            history?.series?.get(k)?.any { it.numericValue != null } == true
        }
        val visibleKeys = rawKeys.filterNot { it in internalNonMetricKeys }.ifEmpty { rawKeys }
        val ordered = preferred.filter { it in visibleKeys } + visibleKeys.filter { it !in preferred }.sorted()
        ordered
    }

    var selectedKey by remember { mutableStateOf<String?>(null) }
    val activeKey = selectedKey?.takeIf { it in availableKeys } ?: availableKeys.firstOrNull()

    val formatter = remember(selectedRange) {
        val pattern = if (selectedRange == TelemetryHistoryRange.SEVEN_DAYS) "dd/MM HH:mm" else "HH:mm"
        DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).withZone(ZoneId.systemDefault())
    }

    val plottedPoints = remember(history, activeKey, selectedRange) {
        if (history == null || activeKey == null) {
            emptyList()
        } else {
            history.series[activeKey].orEmpty().mapNotNull { pt ->
                val v = pt.numericValue ?: return@mapNotNull null
                if (!v.isFinite()) return@mapNotNull null
                val lbl = if (pt.epochMs > 0L) {
                    formatter.format(Instant.ofEpochMilli(pt.epochMs))
                } else {
                    pt.ts.takeLast(8)
                }
                PlottedPoint(label = lbl, value = v)
            }
        }
    }

    var selectedIndex by remember(plottedPoints.size, activeKey) {
        mutableIntStateOf((plottedPoints.size - 1).coerceAtLeast(0))
    }
    val safeIndex = selectedIndex.coerceIn(0, (plottedPoints.size - 1).coerceAtLeast(0))

    val seriesColor = when (activeKey) {
        "temperature_c" -> semantic.chartTemp
        "humidity_pct" -> semantic.chartHumidity
        "light_lux", "light_raw" -> semantic.chartLight
        else -> scheme.primary
    }
    val activeUnit = metricUnitForKey(activeKey)
    val activeTitle = metricLabelForKey(activeKey)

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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lịch sử đo",
                        style = MaterialTheme.typography.titleMedium,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "Giá trị trung bình theo từng khoảng thời gian",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .padding(start = SpacingTokens.xs)
                            .size(18.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
            ) {
                TelemetryHistoryRange.entries.forEach { range ->
                    FilterChip(
                        selected = selectedRange == range,
                        onClick = { onSelectRange(range) },
                        label = { Text(range.label) },
                        modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                    )
                }
            }

            if (availableKeys.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.xs),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.xxs)
                ) {
                    availableKeys.forEach { key ->
                        FilterChip(
                            selected = activeKey == key,
                            onClick = { selectedKey = key },
                            label = { Text(metricLabelForKey(key)) },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank() && plottedPoints.isNotEmpty()) {
                Surface(
                    shape = CornerTokens.Input,
                    color = scheme.errorContainer,
                    contentColor = scheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = SpacingTokens.sm, vertical = SpacingTokens.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(SpacingTokens.xs))
                        FilterChip(
                            selected = false,
                            onClick = onRetry,
                            label = { Text("Tải lại") },
                            modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                        )
                    }
                }
            }

            when {
                !errorMessage.isNullOrBlank() && plottedPoints.isEmpty() -> {
                    Surface(
                        shape = CornerTokens.Input,
                        color = scheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(SpacingTokens.md),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.xs)
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.error
                            )
                            FilterChip(
                                selected = false,
                                onClick = onRetry,
                                label = { Text("Tải lại") },
                                modifier = Modifier.defaultMinSize(minHeight = SpacingTokens.TouchMin)
                            )
                        }
                    }
                }
                isLoading && plottedPoints.isEmpty() -> {
                    Surface(
                        shape = CornerTokens.Input,
                        color = scheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(strokeWidth = 2.dp)
                        }
                    }
                }
                plottedPoints.isEmpty() -> {
                    Surface(
                        shape = CornerTokens.Input,
                        color = scheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(SpacingTokens.md)
                        ) {
                            Text(
                                text = "Chưa có dữ liệu trong ${selectedRange.label.lowercase(Locale.forLanguageTag("vi"))} qua.",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant
                            )
                        }
                    }
                }
                else -> {
                    val minVal = plottedPoints.minOf { it.value }
                    val maxVal = plottedPoints.maxOf { it.value }
                    val selectedPoint = plottedPoints[safeIndex]

                    Surface(
                        shape = CornerTokens.Input,
                        color = scheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SpacingTokens.sm, vertical = SpacingTokens.xs),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$activeTitle • ${selectedPoint.label}",
                                    style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = formatMetricValue(selectedPoint.value, activeUnit, activeKey),
                                    style = MaterialTheme.typography.titleMedium.tabularFigures(),
                                    fontWeight = FontWeight.Bold,
                                    color = seriesColor
                                )
                            }
                            Spacer(modifier = Modifier.width(SpacingTokens.xs))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Thấp nhất: ${formatMetricValue(minVal, activeUnit, activeKey)}",
                                    style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Text(
                                    text = "Cao nhất: ${formatMetricValue(maxVal, activeUnit, activeKey)}",
                                    style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    PureCanvasLinePlot(
                        points = plottedPoints,
                        selectedIndex = safeIndex,
                        onSelectIndex = { idx -> selectedIndex = idx },
                        lineColor = seriesColor,
                        gridColor = scheme.outlineVariant,
                        cursorColor = scheme.onSurface,
                        accessibilitySummary = "Lịch sử $activeTitle ${selectedRange.label}, ${plottedPoints.size} điểm"
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = plottedPoints.first().label,
                            style = MaterialTheme.typography.labelSmall.tabularFigures(),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        if (plottedPoints.size > 1) {
                            Text(
                                text = "${plottedPoints.size} điểm dữ liệu",
                                style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                color = scheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = SpacingTokens.xs)
                            )
                            Text(
                                text = plottedPoints.last().label,
                                style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        } else {
                            Text(
                                text = "1 điểm dữ liệu",
                                style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                color = scheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

fun metricLabelForKey(key: String?): String = when (key) {
    "temperature_c" -> "Nhiệt độ"
    "humidity_pct" -> "Độ ẩm"
    "light_lux" -> "Ánh sáng (lux)"
    "light_raw" -> "Mức ánh sáng"
    "servo_angle" -> "Góc cửa"
    "lamp_on" -> "Đèn chiếu sáng"
    "fan_on" -> "Quạt thông gió"
    "motion_detected" -> "Chuyển động"
    "alarm_on" -> "Còi báo động"
    "uptime_ms" -> "Thời gian hoạt động"
    "buffered" -> "Dữ liệu lưu đệm"
    null -> "Chỉ số"
    else -> key.replace('_', ' ')
}

fun metricUnitForKey(key: String?): String = when (key) {
    "temperature_c" -> "°C"
    "humidity_pct" -> "%"
    "light_lux" -> "lux"
    "light_raw" -> "mức sáng"
    "servo_angle" -> "°"
    else -> ""
}
