package id.handhygiene.monitor.presentation.reports

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.handhygiene.monitor.R
import id.handhygiene.monitor.data.exporter.ReportExporter
import id.handhygiene.monitor.domain.calculator.ComplianceCalculator
import id.handhygiene.monitor.presentation.dashboard.MomentsBarTrendCard
import id.handhygiene.monitor.presentation.dashboard.rateColor
import id.handhygiene.monitor.ui.components.BarChartItem
import id.handhygiene.monitor.ui.components.CustomDateRangeDialog
import id.handhygiene.monitor.ui.components.HorizontalBarMetricRow
import id.handhygiene.monitor.ui.components.PairedBarTrendSection
import id.handhygiene.monitor.ui.components.PeriodFilterRow
import id.handhygiene.monitor.ui.components.SectionCard
import id.handhygiene.monitor.ui.theme.CautionAmber
import id.handhygiene.monitor.ui.theme.CautionAmberContainer
import id.handhygiene.monitor.ui.theme.CompliantGreen
import id.handhygiene.monitor.ui.theme.CompliantGreenContainer
import id.handhygiene.monitor.ui.theme.NonCompliantRed
import id.handhygiene.monitor.ui.theme.NonCompliantRedContainer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    viewModel: ReportsViewModel,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ReportExporter.XLSX_MIME_TYPE),
        onResult = { uri -> viewModel.onSaveDestinationSelected(uri) }
    )

    val noAppMsg = stringResource(R.string.reports_error_no_app)
    LaunchedEffect(state.exportStatus) {
        val status = state.exportStatus
        if (status is ExportStatus.ReadyToShare) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = ReportExporter.XLSX_MIME_TYPE
                putExtra(Intent.EXTRA_STREAM, status.shareUri)
                putExtra(Intent.EXTRA_SUBJECT, status.fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, "Bagikan Laporan Excel")
            runCatching { context.startActivity(chooser) }
                .onSuccess { viewModel.onShareLaunched(status.fileName) }
                .onFailure { viewModel.onExportError(noAppMsg) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.reports_title),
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
            Text(
                text = stringResource(R.string.reports_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            PeriodFilterRow(
                selectedPeriod = state.selectedPeriod,
                onPeriodSelected = viewModel::onPeriodSelected
            )

            // Status banners
            when (val status = state.exportStatus) {
                is ExportStatus.Exporting -> {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text(
                                text = stringResource(R.string.reports_exporting),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                is ExportStatus.Saved -> {
                    Surface(
                        color = CompliantGreenContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CompliantGreen.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = CompliantGreen)
                            Text(
                                text = stringResource(R.string.reports_success_saved, status.fileName),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                is ExportStatus.Cancelled -> {
                    Surface(
                        color = CautionAmberContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = CautionAmber)
                            Text(
                                text = stringResource(R.string.reports_cancelled),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                is ExportStatus.Error -> {
                    Surface(
                        color = NonCompliantRedContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = NonCompliantRed)
                            Text(
                                text = status.message.ifBlank { noAppMsg },
                                style = MaterialTheme.typography.bodyMedium,
                                color = NonCompliantRed
                            )
                        }
                    }
                }

                else -> Unit
            }

            // Live report summary preview (same domain calculations as Dashboard and XLSX)
            val report = state.report
            SectionCard(title = stringResource(R.string.reports_preview_title)) {
                if (state.isLoading || report == null) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                } else {
                    val o = report.overall
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PreviewMetricRow("Periode", state.periodLabel)
                        PreviewMetricRow("Total tenkes", o.total.toString())
                        PreviewMetricRow("Patuh (5/5)", o.compliant.toString())
                        PreviewMetricRow("Tidak patuh", o.nonCompliant.toString())
                        PreviewMetricRow("Tingkat kepatuhan", ComplianceCalculator.formatPercent(o.complianceRatePercent))
                        if (o.total == 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.reports_empty_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = CautionAmber
                            )
                        }
                    }
                }
            }

            // Same Bar & Trend charts as Dashboard directly inside Reports
            if (!state.isLoading && report != null && report.overall.total > 0) {
                val o = report.overall
                PairedBarTrendSection(
                    barTitle = "Batang Kepatuhan Total",
                    trendTitle = "Trend Total",
                    subtitle = "Ringkasan laporan periode terpilih",
                    items = listOf(
                        BarChartItem(
                            shortLabel = "Patuh",
                            value = o.compliant,
                            maxValue = o.total,
                            color = CompliantGreen,
                            valueLabel = "${o.compliant}/${o.total}"
                        ),
                        BarChartItem(
                            shortLabel = "Tidak",
                            value = o.nonCompliant,
                            maxValue = o.total,
                            color = NonCompliantRed,
                            valueLabel = "${o.nonCompliant}/${o.total}"
                        )
                    ),
                    trendPoints = report.trends,
                    trendLineColor = rateColor(o.complianceRatePercent)
                )

                MomentsBarTrendCard(
                    titlePrefix = "5 Momen WHO",
                    report = report
                )

                SectionCard(
                    title = "Rekap per Profesi & Rincian Profesi Lainnya",
                    subtitle = "Profesi Lainnya dirinci berdasarkan jenis profesi yang diisi (mis. Apoteker, CS, Labor)."
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        report.byProfession.forEach { prof ->
                            val b = prof.breakdown
                            HorizontalBarMetricRow(
                                label = prof.profession.labelId,
                                countText = "${b.compliant}/${b.total} patuh",
                                percent = b.complianceRatePercent,
                                barColor = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (report.otherProfessionDetails.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Rincian Profesi Lainnya:",
                                style = MaterialTheme.typography.titleSmall
                            )
                            report.otherProfessionDetails.forEach { detail ->
                                val b = detail.breakdown
                                HorizontalBarMetricRow(
                                    label = "• ${detail.detailLabel}",
                                    countText = "${b.compliant}/${b.total} patuh",
                                    percent = b.complianceRatePercent,
                                    barColor = rateColor(b.complianceRatePercent)
                                )
                            }
                        }
                    }
                }
            }

            SectionCard(
                title = stringResource(R.string.reports_sheets_title),
                subtitle = stringResource(R.string.reports_identity_hint)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.reports_sheet_1), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.reports_sheet_2), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.reports_sheet_3), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.reports_sheet_4), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(R.string.reports_sheet_5), style = MaterialTheme.typography.bodyMedium)
                }
            }

            val isExporting = state.exportStatus is ExportStatus.Exporting
            Button(
                onClick = { createDocumentLauncher.launch(viewModel.suggestedFileName()) },
                enabled = !isExporting && !state.isLoading,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.reports_save_button),
                    style = MaterialTheme.typography.titleSmall
                )
            }

            OutlinedButton(
                onClick = viewModel::onGenerateForShare,
                enabled = !isExporting && !state.isLoading,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.reports_share_button),
                    style = MaterialTheme.typography.titleSmall
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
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
private fun PreviewMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
