package id.handhygiene.monitor.presentation.dashboard

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.handhygiene.monitor.BuildConfig
import id.handhygiene.monitor.R
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.domain.calculator.ComplianceReport
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.ui.components.CustomDateRangeDialog
import id.handhygiene.monitor.ui.components.EmptyStatePanel
import id.handhygiene.monitor.ui.components.HorizontalBarMetricRow
import id.handhygiene.monitor.ui.components.KpiCard
import id.handhygiene.monitor.ui.components.PairedProporsiTrendSection
import id.handhygiene.monitor.ui.components.PeriodFilterRow
import id.handhygiene.monitor.ui.components.PieSlice
import id.handhygiene.monitor.ui.components.SectionCard
import id.handhygiene.monitor.ui.theme.CautionAmber
import id.handhygiene.monitor.ui.theme.CompliantGreen
import id.handhygiene.monitor.ui.theme.CompliantGreenContainer
import id.handhygiene.monitor.ui.theme.NonCompliantRed
import id.handhygiene.monitor.ui.theme.NonCompliantRedContainer
import id.handhygiene.monitor.ui.theme.SlateSecondary

private val MomentColors = listOf(
    Color(0xFF0F6B6E), // M1 teal
    Color(0xFF2563EB), // M2 blue
    Color(0xFFD97706), // M3 amber
    Color(0xFF157347), // M4 green
    Color(0xFF7C3AED)  // M5 violet
)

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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.handevo_mark),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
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

                    // 1. Proporsi Total Patuh / Tidak Patuh | Trend (semua profesi)
                    PairedProporsiTrendSection(
                        proporsiTitle = "Proporsi Total",
                        trendTitle = "Trend Total",
                        slices = listOf(
                            PieSlice(
                                label = "Patuh",
                                value = overall.compliant,
                                color = CompliantGreen,
                                detailText = "${overall.compliant}/${overall.total} patuh (${ComplianceCalculator.formatPercent(overall.complianceRatePercent)})"
                            ),
                            PieSlice(
                                label = "Tidak Patuh",
                                value = overall.nonCompliant,
                                color = NonCompliantRed,
                                detailText = "${overall.nonCompliant}/${overall.total} (${ComplianceCalculator.formatPercent(if (overall.total == 0) null else overall.nonCompliant * 100.0 / overall.total)})"
                            )
                        ),
                        centerValue = ComplianceCalculator.formatPercent(overall.complianceRatePercent),
                        centerLabel = "${overall.compliant}/${overall.total} patuh",
                        trendPoints = report.trends,
                        trendLineColor = rateColor(overall.complianceRatePercent),
                        subtitle = "1. Semua profesi • Patuh wajib 5/5 momen WHO"
                    )

                    // 2. Proporsi 5 Momen Cuci Tangan | Trend
                    MomentsProporsiTrendCard(
                        titlePrefix = "2. 5 Momen WHO",
                        report = report
                    )

                    // 3. Proporsi Metode | Trend
                    MethodsProporsiTrendCard(
                        titlePrefix = "3. Metode Kebersihan",
                        report = report
                    )

                    // 4. Proporsi Sarung Tangan | Trend
                    GlovesProporsiTrendCard(
                        titlePrefix = "4. Sarung Tangan",
                        report = report
                    )

                    // 5. Kepatuhan Profesi (pilihan Dokter / Perawat / Mahasiswa / Lainnya) -> isi poin 2/3/4
                    SectionCard(
                        title = "5. Kepatuhan per Profesi",
                        subtitle = "Pilih profesi untuk melihat poin 2, 3, dan 4 khusus profesi tersebut."
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Profession.entries.forEach { prof ->
                                    val isSelected = state.selectedProfession == prof
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { viewModel.onProfessionTabSelected(prof) },
                                        label = {
                                            Text(
                                                text = prof.labelId,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }

                            val profReport = state.professionReports[state.selectedProfession]
                            if (profReport == null || profReport.overall.total == 0) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Belum ada observasi untuk ${state.selectedProfession.labelId} pada periode ini.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            } else {
                                val pOverall = profReport.overall
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${state.selectedProfession.labelId}: ${pOverall.compliant}/${pOverall.total} patuh",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = ComplianceCalculator.formatPercent(pOverall.complianceRatePercent),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = rateColor(pOverall.complianceRatePercent),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Render Poin 2, 3, and 4 scoped to selected profession when data exists
                    val scoped = state.professionReports[state.selectedProfession]
                    if (scoped != null && scoped.overall.total > 0) {
                        val pLabel = state.selectedProfession.labelId
                        MomentsProporsiTrendCard(
                            titlePrefix = "$pLabel • 5 Momen WHO",
                            report = scoped
                        )
                        MethodsProporsiTrendCard(
                            titlePrefix = "$pLabel • Metode",
                            report = scoped
                        )
                        GlovesProporsiTrendCard(
                            titlePrefix = "$pLabel • Sarung Tangan",
                            report = scoped
                        )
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
            title = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.handevo_logo),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(156.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    Text(
                        text = stringResource(R.string.about_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                }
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
private fun MomentsProporsiTrendCard(
    titlePrefix: String,
    report: ComplianceReport
) {
    val totalMomentsDone = report.byMoment.sumOf { it.breakdown.compliant }
    val totalMomentsPossible = report.byMoment.sumOf { it.breakdown.total }
    val slices = report.byMoment.mapIndexed { idx, item ->
        val b = item.breakdown
        PieSlice(
            label = "${item.moment.number}. ${item.moment.labelId}",
            value = b.compliant,
            color = MomentColors[idx % MomentColors.size],
            detailText = "${b.compliant}/${b.total} patuh"
        )
    }

    PairedProporsiTrendSection(
        proporsiTitle = "Proporsi 5 Momen",
        trendTitle = "Trend Patuh 5/5",
        subtitle = "$titlePrefix • ${report.overall.compliant}/${report.overall.total} evaluasi patuh (wajib 5/5)",
        slices = slices,
        centerValue = "$totalMomentsDone/$totalMomentsPossible",
        centerLabel = "momen",
        trendPoints = report.trends,
        trendLineColor = MaterialTheme.colorScheme.primary,
        extraContent = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                report.byMoment.forEachIndexed { idx, item ->
                    val b = item.breakdown
                    HorizontalBarMetricRow(
                        label = "${item.moment.number}. ${item.moment.labelId}",
                        countText = "${b.compliant}/${b.total} patuh",
                        percent = b.complianceRatePercent,
                        barColor = MomentColors[idx % MomentColors.size]
                    )
                }
            }
        }
    )
}

@Composable
private fun MethodsProporsiTrendCard(
    titlePrefix: String,
    report: ComplianceReport
) {
    val md = report.methodDistribution
    val totalObs = report.overall.total
    PairedProporsiTrendSection(
        proporsiTitle = "Proporsi Metode",
        trendTitle = "Trend Handrub",
        subtitle = "$titlePrefix • Trend = % Handrub dari tindakan dilakukan",
        slices = listOf(
            PieSlice(
                label = stringResource(R.string.method_handrub),
                value = md.handrubCount,
                color = MaterialTheme.colorScheme.primary,
                detailText = "${md.handrubCount}/${md.performedTotal} (${ComplianceCalculator.formatPercent(md.handrubPercent)})"
            ),
            PieSlice(
                label = stringResource(R.string.method_soap_water),
                value = md.soapAndWaterCount,
                color = SlateSecondary,
                detailText = "${md.soapAndWaterCount}/${md.performedTotal} (${ComplianceCalculator.formatPercent(md.soapAndWaterPercent)})"
            ),
            PieSlice(
                label = stringResource(R.string.method_not_applicable),
                value = md.notApplicableCount,
                color = NonCompliantRed.copy(alpha = 0.8f),
                detailText = "${md.notApplicableCount}/$totalObs"
            )
        ),
        centerValue = totalObs.toString(),
        centerLabel = "total",
        trendPoints = report.handrubTrends,
        trendLineColor = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun GlovesProporsiTrendCard(
    titlePrefix: String,
    report: ComplianceReport
) {
    val gd = report.gloveDistribution
    PairedProporsiTrendSection(
        proporsiTitle = "Proporsi Sarung Tangan",
        trendTitle = "Trend Pemakaian",
        subtitle = "$titlePrefix • Persentase Ya/Tidak tanpa \"Tidak Berlaku\"",
        slices = listOf(
            PieSlice(
                label = "Pakai sarung tangan (Ya)",
                value = gd.yesCount,
                color = CautionAmber,
                detailText = "${gd.yesCount}/${gd.applicableTotal} (${ComplianceCalculator.formatPercent(gd.yesPercent)})"
            ),
            PieSlice(
                label = "Tidak pakai sarung tangan",
                value = gd.noCount,
                color = SlateSecondary,
                detailText = "${gd.noCount}/${gd.applicableTotal} (${ComplianceCalculator.formatPercent(gd.noPercent)})"
            ),
            PieSlice(
                label = "Tidak Berlaku",
                value = gd.notApplicableCount,
                color = MaterialTheme.colorScheme.outline,
                detailText = "${gd.notApplicableCount} observasi"
            )
        ),
        centerValue = gd.applicableTotal.toString(),
        centerLabel = "Ya+Tidak",
        trendPoints = report.gloveTrends,
        trendLineColor = CautionAmber
    )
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

private fun rateColor(percent: Double?): Color = when {
    percent == null -> SlateSecondary
    percent >= 85.0 -> CompliantGreen
    percent >= 60.0 -> CautionAmber
    else -> NonCompliantRed
}
