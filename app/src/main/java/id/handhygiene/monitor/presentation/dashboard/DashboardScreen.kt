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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.handhygiene.monitor.BuildConfig
import id.handhygiene.monitor.R
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.calculator.TrendPoint
import id.handhygiene.monitor.ui.components.ComplianceTrendLineChart
import id.handhygiene.monitor.ui.components.CustomDateRangeDialog
import id.handhygiene.monitor.ui.components.DonutPieChart
import id.handhygiene.monitor.ui.components.EmptyStatePanel
import id.handhygiene.monitor.ui.components.HorizontalBarMetricRow
import id.handhygiene.monitor.ui.components.KpiCard
import id.handhygiene.monitor.ui.components.PeriodFilterRow
import id.handhygiene.monitor.ui.components.PieSlice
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
    var showAboutDialog by remember { mutableStateOf(false) }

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
                    IconButton(onClick = { showAboutDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.about_title)
                        )
                    }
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

                    // Pie Chart: Compliance Overview
                    SectionCard(title = stringResource(R.string.dashboard_pie_compliance)) {
                        DonutPieChart(
                            slices = listOf(
                                PieSlice(
                                    label = stringResource(R.string.dashboard_compliant),
                                    value = overall.compliant,
                                    color = CompliantGreen
                                ),
                                PieSlice(
                                    label = stringResource(R.string.dashboard_non_compliant),
                                    value = overall.nonCompliant,
                                    color = NonCompliantRed
                                )
                            ),
                            centerValue = ComplianceCalculator.formatPercent(overall.complianceRatePercent),
                            centerLabel = "Kepatuhan"
                        )
                    }

                    // Trend Line Chart
                    SectionCard(
                        title = stringResource(R.string.dashboard_trends),
                        subtitle = stringResource(R.string.dashboard_trend_subtitle)
                    ) {
                        if (report.trends.isNotEmpty()) {
                            ComplianceTrendLineChart(
                                points = report.trends.takeLast(12),
                                lineColor = MaterialTheme.colorScheme.primary
                            )
                            if (report.trends.size == 1) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.dashboard_trend_single_point),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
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

                    // Method Distribution (Pie + Bars)
                    val md = report.methodDistribution
                    SectionCard(
                        title = stringResource(R.string.dashboard_pie_methods),
                        subtitle = stringResource(R.string.dashboard_methods_note)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            DonutPieChart(
                                slices = listOf(
                                    PieSlice(
                                        label = stringResource(R.string.method_handrub),
                                        value = md.handrubCount,
                                        color = MaterialTheme.colorScheme.primary
                                    ),
                                    PieSlice(
                                        label = stringResource(R.string.method_soap_water),
                                        value = md.soapAndWaterCount,
                                        color = SlateSecondary
                                    ),
                                    PieSlice(
                                        label = stringResource(R.string.method_not_applicable),
                                        value = md.notApplicableCount,
                                        color = NonCompliantRed.copy(alpha = 0.78f)
                                    )
                                ),
                                centerValue = overall.total.toString(),
                                centerLabel = "Total"
                            )
                            HorizontalBarMetricRow(
                                label = stringResource(R.string.method_handrub),
                                countText = "${md.handrubCount} dari ${md.performedTotal} tindakan dilakukan",
                                percent = md.handrubPercent,
                                barColor = MaterialTheme.colorScheme.primary
                            )
                            HorizontalBarMetricRow(
                                label = stringResource(R.string.method_soap_water),
                                countText = "${md.soapAndWaterCount} dari ${md.performedTotal} tindakan dilakukan",
                                percent = md.soapAndWaterPercent,
                                barColor = SlateSecondary
                            )
                        }
                    }

                    // Glove Distribution (Pie + Bars)
                    val gd = report.gloveDistribution
                    SectionCard(
                        title = stringResource(R.string.dashboard_pie_gloves),
                        subtitle = stringResource(R.string.dashboard_gloves_note)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            DonutPieChart(
                                slices = listOf(
                                    PieSlice(
                                        label = stringResource(R.string.label_yes),
                                        value = gd.yesCount,
                                        color = CautionAmber
                                    ),
                                    PieSlice(
                                        label = stringResource(R.string.label_no),
                                        value = gd.noCount,
                                        color = SlateSecondary
                                    ),
                                    PieSlice(
                                        label = stringResource(R.string.label_not_applicable),
                                        value = gd.notApplicableCount,
                                        color = MaterialTheme.colorScheme.outline
                                    )
                                ),
                                centerValue = gd.applicableTotal.toString(),
                                centerLabel = "Ya + Tidak"
                            )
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

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            icon = {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            },
            title = {
                Text(
                    text = stringResource(R.string.about_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AboutInfoRow(
                        label = stringResource(R.string.about_app_label),
                        value = stringResource(R.string.app_name)
                    )
                    AboutInfoRow(
                        label = stringResource(R.string.about_version_label),
                        value = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"
                    )
                    AboutInfoRow(
                        label = stringResource(R.string.about_author_label),
                        value = stringResource(R.string.about_author_name)
                    )
                    HorizontalDivider()
                    Text(
                        text = stringResource(R.string.about_tagline),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            }
        )
    }
}

@Composable
private fun AboutInfoRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun rateColor(percent: Double?): androidx.compose.ui.graphics.Color = when {
    percent == null -> SlateSecondary
    percent >= 85.0 -> CompliantGreen
    percent >= 60.0 -> CautionAmber
    else -> NonCompliantRed
}
