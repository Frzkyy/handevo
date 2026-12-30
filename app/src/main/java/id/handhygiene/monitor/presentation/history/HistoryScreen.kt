package id.handhygiene.monitor.presentation.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.handhygiene.monitor.R
import id.handhygiene.monitor.domain.calculator.EvaluationSession
import id.handhygiene.monitor.domain.model.DraftEvaluation
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.time.PeriodBoundaryCalculator
import id.handhygiene.monitor.ui.components.ComplianceStatusBadge
import id.handhygiene.monitor.ui.components.EmptyStatePanel
import id.handhygiene.monitor.ui.components.SingleDatePickerDialog
import id.handhygiene.monitor.ui.theme.CautionAmber
import id.handhygiene.monitor.ui.theme.CautionAmberContainer
import id.handhygiene.monitor.ui.theme.NonCompliantRed
import id.handhygiene.monitor.ui.theme.NonCompliantRedContainer
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onContinueDraft: (String) -> Unit,
    onGoMonitoring: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDatePicker by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.history_title), style = MaterialTheme.typography.titleLarge)
                },
                actions = {
                    if (state.selectedDate != state.todayDate) {
                        TextButton(onClick = viewModel::onGoToday, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Today, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.history_go_today))
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.nav_settings))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = viewModel::onPreviousDay, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = stringResource(R.string.history_prev_day))
                        }
                        OutlinedButton(onClick = { showDatePicker = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(state.selectedDate.format(PeriodBoundaryCalculator.DATE_FORMATTER), style = MaterialTheme.typography.titleSmall)
                        }
                        val canGoNext = state.selectedDate.isBefore(state.todayDate)
                        IconButton(
                            onClick = viewModel::onNextDay,
                            enabled = canGoNext,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = stringResource(R.string.history_next_day))
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val draftSuffix = if (state.draftCount > 0) "  •  ${state.draftCount} simpan sementara" else ""
                        Text(
                            text = "${state.totalCount} final • ${state.compliantCount} patuh • ${state.nonCompliantCount} tidak patuh$draftSuffix",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    if (state.draftCount > 0) {
                        Surface(
                            color = CautionAmberContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = CautionAmber, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Ada ${state.draftCount} data SIMPAN SEMENTARA. Belum dihitung di Beranda/Laporan sampai difinalisasi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    state.errorMessage?.let { err ->
                        Surface(
                            color = NonCompliantRedContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = NonCompliantRed, modifier = Modifier.size(18.dp))
                                Text(err, style = MaterialTheme.typography.bodySmall, color = NonCompliantRed)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = viewModel::onSearchQueryChanged,
                        placeholder = { Text(stringResource(R.string.history_search_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        trailingIcon = {
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                                    Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.action_clear))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            when {
                state.isLoading -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                    }
                }

                state.drafts.isEmpty() && state.committedSessions.isEmpty() -> {
                    val isSearching = state.searchQuery.isNotBlank()
                    EmptyStatePanel(
                        icon = Icons.Rounded.History,
                        title = if (isSearching) {
                            "Tidak ada riwayat yang cocok dengan pencarian"
                        } else {
                            stringResource(R.string.history_empty_title)
                        },
                        subtitle = if (isSearching) {
                            "Coba ubah kata kunci pencarian atau hapus filter untuk melihat semua data pada tanggal ini."
                        } else {
                            stringResource(R.string.history_empty_subtitle)
                        },
                        actionLabel = if (!isSearching) stringResource(R.string.history_empty_cta) else null,
                        onAction = if (!isSearching) onGoMonitoring else null
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (state.drafts.isNotEmpty()) {
                            item(key = "header_drafts") {
                                Text(
                                    text = "Simpan Sementara (Dapat Diedit)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = CautionAmber
                                )
                            }
                            items(state.drafts, key = { "draft_${it.id}" }) { draft ->
                                DraftHistoryCard(
                                    draft = draft,
                                    zoneId = state.zoneId,
                                    onContinue = { onContinueDraft(draft.id.toString()) },
                                    onDelete = { viewModel.onRequestDeleteDraft(draft) }
                                )
                            }
                        }

                        if (state.committedSessions.isNotEmpty()) {
                            item(key = "header_final") {
                                Text(
                                    text = "Sudah Difinalisasi (Terkunci)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = if (state.drafts.isNotEmpty()) 8.dp else 0.dp)
                                )
                            }
                            items(state.committedSessions, key = { "final_${it.sessionKey}" }) { session ->
                                CommittedSessionCard(session = session, zoneId = state.zoneId)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        SingleDatePickerDialog(
            initialDate = state.selectedDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = {
                viewModel.onDatePicked(it)
                showDatePicker = false
            }
        )
    }

    state.deleteDraftTarget?.let {
        AlertDialog(
            onDismissRequest = viewModel::onDismissDeleteDraft,
            title = { Text("Hapus simpan sementara ini?") },
            text = { Text("Data sementara yang belum difinalisasi akan dihapus permanen. Data yang sudah difinalisasi tidak terpengaruh.") },
            confirmButton = {
                Button(
                    onClick = viewModel::onConfirmDeleteDraft,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissDeleteDraft, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun DraftHistoryCard(
    draft: DraftEvaluation,
    zoneId: ZoneId,
    onContinue: () -> Unit,
    onDelete: () -> Unit
) {
    val displayName = draft.observedNameInput?.takeIf { it.isNotBlank() } ?: stringResource(R.string.label_anonymous)
    val profLabel = when (val p = draft.profession) {
        null -> "Profesi belum dipilih"
        else -> p.displayLabel(draft.professionDetail)
    }
    val roomLabel = draft.room?.takeIf { it.isNotBlank() } ?: "Ruangan belum diisi"
    val updatedText = PeriodBoundaryCalculator.formatLocalTime(draft.updatedAt, zoneId)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CautionAmberContainer.copy(alpha = 0.35f)),
        border = BorderStroke(1.5.dp, CautionAmber.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(displayName, style = MaterialTheme.typography.titleMedium)
                    Text("$profLabel • $updatedText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Ruangan: $roomLabel", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Surface(color = CautionAmberContainer, shape = RoundedCornerShape(999.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = CautionAmber, modifier = Modifier.size(15.dp))
                        Text(
                            text = "SEMENTARA • ${draft.filledMomentsCount}/5",
                            style = MaterialTheme.typography.labelMedium,
                            color = CautionAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (!draft.notes.isNullOrBlank()) {
                Text("Catatan: ${draft.notes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onContinue,
                    modifier = Modifier.weight(1.4f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit / Finalisasi", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier.weight(0.6f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun CommittedSessionCard(session: EvaluationSession, zoneId: ZoneId) {
    val timeText = PeriodBoundaryCalculator.formatLocalTime(session.observedAt, zoneId)
    val profText = session.profession.displayLabel(session.professionDetail)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(session.displayName, style = MaterialTheme.typography.titleMedium)
                    Text("$profText • $timeText", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Ruangan: ${session.room}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                ComplianceStatusBadge(isCompliant = session.isCompliant)
            }

            Text(
                text = "Skor momen: ${session.compliantMomentsCount}/${session.totalMomentsInSession} patuh",
                style = MaterialTheme.typography.bodyMedium
            )

            // Compact immutable moment breakdown
            session.rows.forEach { row ->
                val obs = row.observation
                val glovePart = if (obs.moment.requiresGloves) " • Sarung tangan: ${obs.glovesUsed.labelId}" else ""
                Text(
                    text = "${obs.moment.shortLabel}: ${obs.method.labelId}$glovePart",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val note = session.rows.firstNotNullOfOrNull { it.observation.notes?.takeIf(String::isNotBlank) }
            if (note != null) {
                Text("Catatan: $note", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "Final • Terkunci (tidak dapat diubah)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
