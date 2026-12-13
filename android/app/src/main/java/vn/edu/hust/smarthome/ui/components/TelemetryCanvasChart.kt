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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import vn.edu.hust.smarthome.domain.model.TelemetrySamplePoint
import vn.edu.hust.smarthome.ui.theme.CornerTokens
import vn.edu.hust.smarthome.ui.theme.SmartHomeThemeTokens
import vn.edu.hust.smarthome.ui.theme.SpacingTokens
import vn.edu.hust.smarthome.ui.theme.tabularFigures

enum class TelemetryMetricSeries(
    val title: String,
    val unitSuffix: String
) {
    TEMPERATURE("Nhiệt độ", "°C"),
    HUMIDITY("Độ ẩm", "%"),
    LIGHT("Ánh sáng", "")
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Biểu đồ xu hướng phiên hiện tại (Live Session)",
                        style = MaterialTheme.typography.titleSmall,
                        color = scheme.onSurface
                    )
                    Text(
                        text = "Đã ghi nhận ${samples.size} mẫu trong phiên làm việc",
                        style = MaterialTheme.typography.bodySmall.tabularFigures(),
                        color = scheme.onSurfaceVariant
                    )
                }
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
                        .height(140.dp),
                    shape = CornerTokens.Input,
                    color = scheme.surfaceContainerLow
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(SpacingTokens.md)
                    ) {
                        Text(
                            text = "Chưa có mẫu hợp lệ cho ${selectedSeries.title} (cảm biến đang báo null/fault hoặc chưa tải mẫu).",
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
                        Column {
                            Text(
                                text = "Mẫu chọn (${latestPoint.label})",
                                style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                color = scheme.onSurfaceVariant
                            )
                            Text(
                                text = formatMetricValue(latestPoint.value, activeUnit),
                                style = MaterialTheme.typography.titleMedium.tabularFigures(),
                                fontWeight = FontWeight.Bold,
                                color = seriesColor
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Min: ${formatMetricValue(minVal, activeUnit)}",
                                style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                color = scheme.onSurfaceVariant
                            )
                            Text(
                                text = "Max: ${formatMetricValue(maxVal, activeUnit)}",
                                style = MaterialTheme.typography.labelSmall.tabularFigures(),
                                color = scheme.onSurfaceVariant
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
                    accessibilitySummary = "Biểu đồ ${selectedSeries.title}, ${plottedPoints.size} điểm, giá trị mới nhất ${formatMetricValue(latestPoint.value, activeUnit)}"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = plottedPoints.first().label,
                        style = MaterialTheme.typography.labelSmall.tabularFigures(),
                        color = scheme.onSurfaceVariant
                    )
                    if (plottedPoints.size > 1) {
                        Text(
                            text = "Chạm hoặc kéo trên biểu đồ để tra cứu từng thời điểm",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = plottedPoints.last().label,
                        style = MaterialTheme.typography.labelSmall.tabularFigures(),
                        color = scheme.onSurfaceVariant
                    )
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
    val minRaw = points.minOf { it.value }
    val maxRaw = points.maxOf { it.value }
    val spread = max(abs(maxRaw - minRaw), 1.0)
    val paddedMin = minRaw - spread * 0.12
    val paddedMax = maxRaw + spread * 0.12
    val range = max(paddedMax - paddedMin, 1.0)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .semantics { contentDescription = accessibilitySummary }
            .pointerInput(points.size) {
                if (points.size > 1) {
                    detectTapGestures { offset ->
                        val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val idx = (fraction * (points.size - 1)).roundToInt()
                        onSelectIndex(idx)
                    }
                }
            }
            .pointerInput(points.size) {
                if (points.size > 1) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val fraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val idx = (fraction * (points.size - 1)).roundToInt()
                        onSelectIndex(idx)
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

private fun formatMetricValue(value: Double, unit: String): String {
    val formatted = if (unit == "ADC" || unit == "lux") {
        String.format(Locale.US, "%.0f", value)
    } else {
        String.format(Locale.US, "%.1f", value)
    }
    return if (unit.isBlank()) formatted else "$formatted $unit"
}
