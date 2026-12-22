package id.handhygiene.monitor.presentation.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.handhygiene.monitor.R
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.calculator.TrendPoint
import id.handhygiene.monitor.ui.components.CustomDateRangeDialog
import id.handhygiene.monitor.ui.components.EmptyStatePanel
import id.handhygiene.monitor.ui.components.HorizontalBarMetricRow
import id.handhygiene.monitor.ui.components.KpiCard
import id.handhygiene.monitor.ui.components.PeriodFilterRow
import id.handhygiene.monitor.ui.components.SectionCard
import id.handhygiene.monitor.ui.theme.CautionAmber
import id.handhygiene.monitor.ui.theme.CompliantGreen
import id.handhygiene.monitor.ui.theme.CompliantGreenContainer
import id.handhygiene.monitor.ui.theme.NonCompliantRed
import id.handhygiene.monitor.ui.theme.NonCompliantRedContainer
import id.handhygiene.monitor.ui.theme.SlateSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onGoMonitoring: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.dashboard_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (state.periodLabel.isNotBlank()) {
                            Text(
                                text = state.periodLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.nav_settings)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PeriodFilterRow(
                selectedPeriod = state.selectedPeriod,
                onPeriodSelected = viewModel::onPeriodSelected
            )

            val report = state.report
            when {
                state.isLoading || report == null -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                    }
                }

                report.overall.total == 0 -> {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Assessment,
                        title = stringResource(R.string.dashboard_empty_title),
                        subtitle = stringResource(R.string.dashboard_empty_subtitle),
                        actionLabel = stringResource(R.string.dashboard_empty_cta),
                        onAction = onGoMonitoring
                    )
                }

                else -> {
                    // KPI grid (2x2)
                    val overall = report.overall
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        KpiCard(
                            label = stringResource(R.string.dashboard_total_opportunities),
                            value = overall.total.toString(),
                            icon = Icons.AutoMirrored.Rounded.FactCheck,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        KpiCard(
                            label = stringResource(R.string.dashboard_compliance_rate),
                            value = ComplianceCalculator.formatPercent(overall.complianceRatePercent),
                            icon = Icons.Rounded.Percent,
                            accentColor = rateColor(overall.complianceRatePercent),
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        KpiCard(
                            label = stringResource(R.string.dashboard_compliant),
                            value = overall.compliant.toString(),
                            icon = Icons.Rounded.CheckCircle,
                            accentColor = CompliantGreen,
                            containerColor = CompliantGreenContainer.copy(alpha = 0.6f),
                            modifier = Modifier.weight(1f)
                        )
                        KpiCard(
                            label = stringResource(R.string.dashboard_non_compliant),
                            value = overall.nonCompliant.toString(),
                            icon = Icons.Rounded.Cancel,
                            accentColor = NonCompliantRed,
                            containerColor = NonCompliantRedContainer.copy(alpha = 0.6f),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // By WHO Moment
                    SectionCard(title = stringResource(R.string.dashboard_by_moment)) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            report.byMoment.forEach { item ->
                                val b = item.breakdown
                                HorizontalBarMetricRow(
                                    label = "${item.moment.number}. ${item.moment.labelId}",
                                    countText = "${b.compliant} patuh dari ${b.total} peluang",
                                    percent = b.complianceRatePercent,
                                    barColor = rateColor(b.complianceRatePercent)
                                )
                            }
                        }
                    }

                    // By Profession
                    SectionCard(title = stringResource(R.string.dashboard_by_profession)) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            report.byProfession.forEach { item ->
                                val b = item.breakdown
                                HorizontalBarMetricRow(
                                    label = item.profession.labelId,
                                    countText = "${b.compliant} patuh dari ${b.total} peluang",
                                    percent = b.complianceRatePercent,
                                    barColor = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Method Distribution
                    val md = report.methodDistribution
                    SectionCard(
                        title = stringResource(R.string.dashboard_methods),
                        subtitle = stringResource(R.string.dashboard_methods_note)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            HorizontalBarMetricRow(
                                label = stringResource(R.string.method_handrub),
                                countText = "${md.handrubCount} dari ${md.performedTotal} tindakan",
                                percent = md.handrubPercent,
                                barColor = MaterialTheme.colorScheme.primary
                            )
                            HorizontalBarMetricRow(
                                label = stringResource(R.string.method_soap_water),
                                countText = "${md.soapAndWaterCount} dari ${md.performedTotal} tindakan",
                                percent = md.soapAndWaterPercent,
                                barColor = SlateSecondary
                            )
                            if (md.notApplicableCount > 0) {
                                Text(
                                    text = "Tidak berlaku (tidak dilakukan): ${md.notApplicableCount} observasi",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Glove Distribution
                    val gd = report.gloveDistribution
                    SectionCard(
                        title = stringResource(R.string.dashboard_gloves),
                        subtitle = stringResource(R.string.dashboard_gloves_note)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            HorizontalBarMetricRow(
                                label = stringResource(R.string.label_yes),
                                countText = "${gd.yesCount} dari ${gd.applicableTotal} observasi (Ya + Tidak)",
                                percent = gd.yesPercent,
                                barColor = CautionAmber
                            )
                            HorizontalBarMetricRow(
                                label = stringResource(R.string.label_no),
                                countText = "${gd.noCount} dari ${gd.applicableTotal} observasi (Ya + Tidak)",
                                percent = gd.noPercent,
                                barColor = SlateSecondary
                            )
                            Text(
                                text = "Tidak Berlaku (dikecualikan dari persentase): ${gd.notApplicableCount} observasi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Trend chart (simple accessible vertical columns)
                    if (report.trends.size > 1) {
                        SectionCard(title = stringResource(R.string.dashboard_trends)) {
                            ComplianceTrendBars(points = report.trends.takeLast(12))
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (state.showCustomDialog) {
        CustomDateRangeDialog(
            initialStart = state.customStart,
            initialEnd = state.customEnd,
            onDismiss = viewModel::onDismissCustomDialog,
            onApply = viewModel::onApplyCustomRange
        )
    }
}

@Composable
private fun ComplianceTrendBars(points: List<TrendPoint>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        points.forEach { point ->
            val pct = point.complianceRatePercent ?: 0.0
            val fraction = (pct / 100.0).toFloat().coerceIn(0.04f, 1f)
            val color = rateColor(point.complianceRatePercent)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${point.label}: ${ComplianceCalculator.formatPercent(point.complianceRatePercent)} (${point.compliant}/${point.total})"
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = if (point.complianceRatePercent != null) "${pct.toInt()}%" else "-",
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height((100f * fraction).dp)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(color)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = point.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun rateColor(percent: Double?): androidx.compose.ui.graphics.Color = when {
    percent == null -> SlateSecondary
    percent >= 85.0 -> CompliantGreen
    percent >= 60.0 -> CautionAmber
    else -> NonCompliantRed
}
