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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.unit.dp
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.calculator.TrendPoint

data class BarChartItem(
    val shortLabel: String,
    val value: Int,
    val maxValue: Int? = null,
    val color: Color,
    val valueLabel: String? = null
)

/**
 * Paired two-column analytics card:
 *   Diagram Batang  |  Trend
 *   (labeled bars)  |  (line chart)
 *   --------- optional extra detail rows ---------
 */
@Composable
fun PairedBarTrendSection(
    barTitle: String,
    trendTitle: String = "Trend",
    items: List<BarChartItem>,
    trendPoints: List<TrendPoint>,
    trendLineColor: Color,
    trendCaption: String? = null,
    subtitle: String? = null,
    extraContent: (@Composable () -> Unit)? = null
) {
    val dividerColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

    SectionCard(subtitle = subtitle) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = barTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1.1f)
                )
                VerticalDivider(modifier = Modifier.height(20.dp), color = dividerColor)
                Text(
                    text = trendTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(0.9f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(166.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.1f)
                        .padding(end = 8.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    VerticalLabeledBarChart(items = items)
                }

                VerticalDivider(modifier = Modifier.height(150.dp), color = dividerColor)

                Box(
                    modifier = Modifier
                        .weight(0.9f)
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

            if (extraContent != null) {
                HorizontalDivider(color = dividerColor)
                extraContent()
            }
        }
    }
}

/**
 * Vertical Bar Chart (Diagram Batang) with variable name directly beneath each bar
 * and numeric value directly above each bar.
 */
@Composable
fun VerticalLabeledBarChart(
    items: List<BarChartItem>,
    modifier: Modifier = Modifier
) {
    val computedMax = items.maxOfOrNull { maxOf(it.maxValue ?: 0, it.value) }?.coerceAtLeast(1) ?: 1
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val desc = items.joinToString("; ") { "${it.shortLabel}: ${it.valueLabel ?: it.value}" }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { contentDescription = "Diagram batang: $desc" },
        verticalArrangement = Arrangement.Bottom
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(146.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            items.forEach { item ->
                val denom = (item.maxValue ?: computedMax).coerceAtLeast(1)
                val fraction = (item.value.toFloat() / denom.toFloat()).coerceIn(0f, 1f)
                val barHeightDp = (92f * fraction).dp

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = item.valueLabel ?: item.value.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = item.color,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.76f)
                            .height(92.dp)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(trackColor),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        if (item.value > 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(barHeightDp.coerceAtLeast(6.dp))
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(item.color)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = item.shortLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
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
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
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
                .height(106.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .width(30.dp)
                    .height(94.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("100", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
                Text("50", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
                Text("0", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
            }
            Spacer(modifier = Modifier.width(4.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(94.dp)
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 30.dp),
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
