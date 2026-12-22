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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.calculator.TrendPoint

data class PieSlice(
    val label: String,
    val value: Int,
    val color: Color,
    val detailText: String? = null
)

/**
 * Paired two-column analytics card matching:
 *   Proporsi X    |    Trend
 *   Pie Chart     |    Trend Chart
 *   -------- legend & exact counts --------
 */
@Composable
fun PairedProporsiTrendSection(
    proporsiTitle: String,
    trendTitle: String = "Trend",
    slices: List<PieSlice>,
    centerValue: String,
    centerLabel: String,
    trendPoints: List<TrendPoint>,
    trendLineColor: Color,
    trendCaption: String? = null,
    subtitle: String? = null,
    extraContent: (@Composable () -> Unit)? = null
) {
    val total = slices.sumOf { it.value.coerceAtLeast(0) }
    val dividerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    SectionCard(subtitle = subtitle) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Side-by-side headers: Proporsi X | Trend
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = proporsiTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
                VerticalDivider(
                    modifier = Modifier.height(20.dp),
                    color = dividerColor
                )
                Text(
                    text = trendTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }

            // Side-by-side charts: Pie Chart | Trend Chart
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CompactDonutPieChart(
                        slices = slices,
                        centerValue = centerValue,
                        centerLabel = centerLabel,
                        diameter = 122.dp,
                        strokeWidthDp = 20.dp
                    )
                }

                VerticalDivider(
                    modifier = Modifier.height(132.dp),
                    color = dividerColor
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CompactTrendLineChart(
                        points = trendPoints.takeLast(10),
                        lineColor = trendLineColor,
                        caption = trendCaption
                    )
                }
            }

            HorizontalDivider(color = dividerColor)

            // Crisp shared legend below both charts (never truncated)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    .size(11.dp)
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
                            text = slice.detailText
                                ?: "${slice.value} (${ComplianceCalculator.formatPercent(pct)})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (extraContent != null) {
                HorizontalDivider(color = dividerColor)
                extraContent()
            }
        }
    }
}

@Composable
fun CompactDonutPieChart(
    slices: List<PieSlice>,
    centerValue: String,
    centerLabel: String,
    diameter: Dp = 122.dp,
    strokeWidthDp: Dp = 20.dp
) {
    val total = slices.sumOf { it.value.coerceAtLeast(0) }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val desc = buildString {
        append("$centerLabel $centerValue. ")
        slices.forEach { s ->
            val pct = if (total == 0) 0.0 else (s.value.toDouble() / total) * 100.0
            append("${s.label}: ${s.value} (${ComplianceCalculator.formatPercent(pct)}). ")
        }
    }

    Box(
        modifier = Modifier
            .size(diameter)
            .semantics(mergeDescendants = true) { contentDescription = desc },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(diameter)) {
            val stroke = strokeWidthDp.toPx()
            val d = size.minDimension - stroke
            val topLeft = Offset(stroke / 2f, stroke / 2f)
            val arcSize = Size(d, d)

            if (total <= 0) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = stroke)
                )
            } else {
                var startAngle = -90f
                val nonZero = slices.filter { it.value > 0 }
                nonZero.forEachIndexed { idx, slice ->
                    val rawSweep = (slice.value.toFloat() / total.toFloat()) * 360f
                    val gap = if (nonZero.size > 1) 2.5f else 0f
                    val sweep = (rawSweep - gap).coerceAtLeast(0.8f)
                    drawArc(
                        color = slice.color,
                        startAngle = startAngle,
                        sweepAngle = if (idx == nonZero.lastIndex) {
                            (270f - startAngle - gap).coerceAtLeast(sweep)
                        } else sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Butt)
                    )
                    startAngle += rawSweep
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerValue,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
fun CompactTrendLineChart(
    points: List<TrendPoint>,
    lineColor: Color,
    caption: String? = null
) {
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
    val surfaceColor = MaterialTheme.colorScheme.surface

    if (points.isEmpty()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "Belum ada data tren",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val desc = points.joinToString("; ") { p ->
        "${p.label}: ${ComplianceCalculator.formatPercent(p.complianceRatePercent)}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = "Trend: $desc" },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .width(28.dp)
                    .height(92.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("100", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("50", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("0", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(4.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(92.dp)
            ) {
                val padV = 6.dp.toPx()
                val padH = 6.dp.toPx()
                val w = (size.width - padH * 2).coerceAtLeast(1f)
                val h = (size.height - padV * 2).coerceAtLeast(1f)

                listOf(0f, 0.5f, 1f).forEach { lvl ->
                    val y = padV + h * (1f - lvl)
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                val stepX = if (points.size == 1) 0f else w / (points.size - 1)
                val coords = points.mapIndexed { idx, p ->
                    val pct = (p.complianceRatePercent ?: 0.0).toFloat().coerceIn(0f, 100f) / 100f
                    val x = if (points.size == 1) size.width / 2f else padH + stepX * idx
                    val y = padV + h * (1f - pct)
                    Offset(x, y)
                }

                if (coords.size >= 2) {
                    val areaPath = Path().apply {
                        moveTo(coords.first().x, padV + h)
                        coords.forEach { lineTo(it.x, it.y) }
                        lineTo(coords.last().x, padV + h)
                        close()
                    }
                    drawPath(path = areaPath, color = lineColor.copy(alpha = 0.14f))

                    val linePath = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
                    }
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(
                            width = 2.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                coords.forEach { pt ->
                    drawCircle(color = surfaceColor, radius = 5.dp.toPx(), center = pt)
                    drawCircle(color = lineColor, radius = 3.5.dp.toPx(), center = pt)
                }
            }
        }

        // X-axis label range
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 32.dp),
            horizontalArrangement = if (points.size == 1) Arrangement.Center else Arrangement.SpaceBetween
        ) {
            Text(
                text = points.first().label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            if (points.size > 1) {
                Text(
                    text = points.last().label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        val last = points.last()
        Text(
            text = caption ?: "Akhir: ${ComplianceCalculator.formatPercent(last.complianceRatePercent)} (${last.compliant}/${last.total})",
            style = MaterialTheme.typography.labelMedium,
            color = lineColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
