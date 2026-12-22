package id.handhygiene.monitor.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.calculator.TrendPoint

data class PieSlice(
    val label: String,
    val value: Int,
    val color: Color
)

/**
 * Accessible Donut/Pie chart with center KPI text and tabular legend.
 */
@Composable
fun DonutPieChart(
    slices: List<PieSlice>,
    centerValue: String,
    centerLabel: String,
    modifier: Modifier = Modifier
) {
    val total = slices.sumOf { it.value.coerceAtLeast(0) }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val desc = buildString {
        append("$centerLabel $centerValue. ")
        slices.forEach { slice ->
            val pct = if (total == 0) 0.0 else (slice.value.toDouble() / total) * 100.0
            append("${slice.label}: ${slice.value} (${ComplianceCalculator.formatPercent(pct)}). ")
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = desc },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Box(
            modifier = Modifier.size(148.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(148.dp)) {
                val strokeWidth = 26.dp.toPx()
                val diameter = size.minDimension - strokeWidth
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                val arcSize = Size(diameter, diameter)

                if (total <= 0) {
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth)
                    )
                } else {
                    var startAngle = -90f
                    val nonZero = slices.filter { it.value > 0 }
                    nonZero.forEachIndexed { idx, slice ->
                        val rawSweep = (slice.value.toFloat() / total.toFloat()) * 360f
                        val gap = if (nonZero.size > 1) 2f else 0f
                        val sweep = (rawSweep - gap).coerceAtLeast(0.5f)
                        drawArc(
                            color = slice.color,
                            startAngle = startAngle,
                            sweepAngle = if (idx == nonZero.lastIndex) {
                                // Ensure circle closes cleanly without rounding gap.
                                (270f - startAngle - gap).coerceAtLeast(sweep)
                            } else sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                        )
                        startAngle += rawSweep
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = centerValue,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = centerLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            slices.forEach { slice ->
                val pct = if (total == 0) null else (slice.value.toDouble() / total) * 100.0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(slice.color)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = slice.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${slice.value} (${ComplianceCalculator.formatPercent(pct)})",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

/**
 * Accessible Trend Line + Area chart with horizontal guide lines (0%, 50%, 100%),
 * smooth polyline, labeled data dots, and X-axis date/month captions.
 */
@Composable
fun ComplianceTrendLineChart(
    points: List<TrendPoint>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val desc = points.joinToString("; ") { p ->
        "${p.label}: ${ComplianceCalculator.formatPercent(p.complianceRatePercent)} (${p.compliant}/${p.total})"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = "Tren kepatuhan: $desc" }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Y-axis ticks
            Column(
                modifier = Modifier
                    .width(40.dp)
                    .height(150.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("100%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("50%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("0%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Spacer(modifier = Modifier.width(8.dp))

            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(150.dp)
            ) {
                val padTop = 10.dp.toPx()
                val padBottom = 10.dp.toPx()
                val padH = 12.dp.toPx()
                val chartWidth = (size.width - padH * 2).coerceAtLeast(1f)
                val chartHeight = (size.height - padTop - padBottom).coerceAtLeast(1f)

                // Grid lines at 0%, 50%, 100%
                listOf(0f, 0.5f, 1f).forEach { level ->
                    val y = padTop + chartHeight * (1f - level)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                if (points.isEmpty()) return@Canvas

                val stepX = if (points.size == 1) 0f else chartWidth / (points.size - 1)
                val coords = points.mapIndexed { idx, p ->
                    val pct = (p.complianceRatePercent ?: 0.0).toFloat().coerceIn(0f, 100f) / 100f
                    val x = if (points.size == 1) size.width / 2f else padH + stepX * idx
                    val y = padTop + chartHeight * (1f - pct)
                    Offset(x, y)
                }

                if (coords.size >= 2) {
                    val areaPath = Path().apply {
                        moveTo(coords.first().x, padTop + chartHeight)
                        coords.forEach { lineTo(it.x, it.y) }
                        lineTo(coords.last().x, padTop + chartHeight)
                        close()
                    }
                    drawPath(path = areaPath, color = lineColor.copy(alpha = 0.14f))

                    val linePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 1 until coords.size) {
                            lineTo(coords[i].x, coords[i].y)
                        }
                    }
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 3.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                coords.forEach { pt ->
                    drawCircle(color = surfaceColor, radius = 6.dp.toPx(), center = pt)
                    drawCircle(color = lineColor, radius = 4.5.dp.toPx(), center = pt)
                }
            }
        }

        // X-axis labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.width(48.dp))
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = if (points.size == 1) Arrangement.Center else Arrangement.SpaceBetween
            ) {
                if (points.size <= 6) {
                    points.forEach { p ->
                        Text(
                            text = p.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                } else {
                    Text(points.first().label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(points[points.size / 2].label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(points.last().label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        // Compact numeric caption list for senior users who prefer reading exact figures
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val latest = points.last()
            Text(
                text = "Terakhir (${latest.label}): ${ComplianceCalculator.formatPercent(latest.complianceRatePercent)} (${latest.compliant}/${latest.total})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (points.size >= 2) {
                val prev = points[points.size - 2]
                val delta = (latest.complianceRatePercent ?: 0.0) - (prev.complianceRatePercent ?: 0.0)
                val sign = if (delta >= 0) "+" else ""
                Text(
                    text = String.format(java.util.Locale("id", "ID"), "%s%.1f poin", sign, delta),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (delta >= 0) Color(0xFF157347) else Color(0xFFB91C1C)
                )
            }
        }
    }
}
