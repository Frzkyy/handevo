package id.handhygiene.monitor.presentation.monitoring

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.handhygiene.monitor.R
import id.handhygiene.monitor.domain.identity.IdentityResolutionResult
import id.handhygiene.monitor.domain.identity.MatchCandidate
import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.PersonnelIdentity
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.WhoMoment
import id.handhygiene.monitor.domain.validation.MomentEvaluationInput
import id.handhygiene.monitor.domain.validation.ObservationValidator
import id.handhygiene.monitor.domain.validation.ValidationError
import id.handhygiene.monitor.ui.components.SectionCard
import id.handhygiene.monitor.ui.theme.CautionAmber
import id.handhygiene.monitor.ui.theme.CautionAmberContainer
import id.handhygiene.monitor.ui.theme.CompliantGreen
import id.handhygiene.monitor.ui.theme.CompliantGreenContainer
import id.handhygiene.monitor.ui.theme.NonCompliantRed
import id.handhygiene.monitor.ui.theme.NonCompliantRedContainer
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MonitoringScreen(
    viewModel: MonitoringViewModel,
    isDraftEditMode: Boolean = false,
    onNavigateBack: (() -> Unit)? = null,
    onOpenSettings: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()
    var showDiscardDraftDialog by rememberSaveable { mutableStateOf(false) }

    if (isDraftEditMode && onNavigateBack != null) {
        BackHandler(enabled = !state.isSaving && !state.isSavingDraft) {
            showDiscardDraftDialog = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isDraftEditMode) "Edit Simpan Sementara" else stringResource(R.string.monitoring_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (!isDraftEditMode) {
                            Text(
                                text = "${state.todayObservationCount} evaluasi final hari ini",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (isDraftEditMode && onNavigateBack != null) {
                        IconButton(onClick = { showDiscardDraftDialog = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    }
                },
                actions = {
                    if (!isDraftEditMode) {
                        IconButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = stringResource(R.string.nav_settings)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        if (state.isLoadingDraft) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.label_loading))
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isDraftEditMode) {
                Surface(
                    color = CautionAmberContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = CautionAmber)
                        Text(
                            text = "Status: Simpan Sementara (dibuat ${state.originalDateLabel.orEmpty()}). Belum dihitung di Beranda/Laporan sampai difinalisasi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (state.lastSavedSummary != null) {
                Surface(
                    color = CompliantGreenContainer,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CompliantGreen.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = CompliantGreen)
                            Text(
                                text = "Berhasil Difinalisasi (Terkunci)",
                                style = MaterialTheme.typography.titleSmall,
                                color = CompliantGreen
                            )
                        }
                        Text(
                            text = state.lastSavedSummary!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = viewModel::onDismissBanners,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.action_close))
                        }
                    }
                }
            }

            if (state.lastDraftMessage != null) {
                Surface(
                    color = CautionAmberContainer,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = CautionAmber)
                            Text(
                                text = "Tersimpan Sementara",
                                style = MaterialTheme.typography.titleSmall,
                                color = CautionAmber
                            )
                        }
                        Text(
                            text = state.lastDraftMessage!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = viewModel::onDismissBanners,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.action_close))
                        }
                    }
                }
            }

            if (state.errorMessage != null) {
                InlineErrorBanner(message = state.errorMessage!!)
            }

            // Step 1: Profession
            SectionCard(title = stringResource(R.string.monitoring_step_profession)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Profession.activeEntries.forEach { profession ->
                        val isSelected = state.profession == profession
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.onProfessionSelected(profession) },
                            label = {
                                Text(
                                    text = profession.labelId,
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(vertical = 6.dp)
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
                if (state.profession == Profession.OTHER) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.professionDetail,
                        onValueChange = viewModel::onProfessionDetailChanged,
                        label = { Text(stringResource(R.string.profession_detail_label)) },
                        placeholder = { Text(stringResource(R.string.profession_detail_hint)) },
                        isError = state.validationErrors.any { it is ValidationError.ProfessionDetailRequired },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (state.validationErrors.any { it is ValidationError.ProfessionDetailRequired }) {
                        Spacer(modifier = Modifier.height(6.dp))
                        FieldErrorText(stringResource(R.string.profession_detail_error))
                    }
                    val detailQuery = state.professionDetail.trim()
                    // Once a saved value is picked, keep showing all so it can be swapped.
                    val exactMatch = state.availableProfessionDetails.any { it.equals(detailQuery, ignoreCase = true) }
                    val suggestedDetails = if (detailQuery.isEmpty() || exactMatch) {
                        state.availableProfessionDetails
                    } else {
                        state.availableProfessionDetails.filter { it.contains(detailQuery, ignoreCase = true) }
                    }
                    if (suggestedDetails.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.profession_detail_suggestions_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            suggestedDetails.forEach { detail ->
                                FilterChip(
                                    selected = detailQuery.equals(detail, ignoreCase = true),
                                    onClick = { viewModel.onProfessionDetailChanged(detail) },
                                    label = { Text(detail, style = MaterialTheme.typography.labelLarge) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                }
                if (state.validationErrors.any { it is ValidationError.ProfessionRequired }) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FieldErrorText(stringResource(R.string.monitoring_error_profession))
                }
            }

            // Step 2: Room (Ruangan) - optional for Simpan Sementara, mandatory for Finalisasi
            SectionCard(title = stringResource(R.string.monitoring_step_room)) {
                val roomError = state.validationErrors.any { it is ValidationError.RoomRequired }
                OutlinedTextField(
                    value = state.room,
                    onValueChange = viewModel::onRoomChanged,
                    label = { Text(stringResource(R.string.monitoring_room_label)) },
                    placeholder = { Text(stringResource(R.string.monitoring_room_hint)) },
                    isError = roomError,
                    singleLine = true,
                    trailingIcon = {
                        if (state.room.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onRoomChanged("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                if (roomError) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FieldErrorText(stringResource(R.string.monitoring_room_error))
                }
                val roomQuery = state.room.trim()
                val exactRoomMatch = state.availableRooms.any { it.equals(roomQuery, ignoreCase = true) }
                val suggestedRooms = if (roomQuery.isEmpty() || exactRoomMatch) {
                    state.availableRooms
                } else {
                    state.availableRooms.filter { it.contains(roomQuery, ignoreCase = true) }
                }
                if (suggestedRooms.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.monitoring_room_suggestions_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suggestedRooms.forEach { roomName ->
                            val isSelected = roomQuery.equals(roomName, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.onRoomSelectedFromChip(roomName) },
                                label = { Text(roomName, style = MaterialTheme.typography.labelLarge) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            // Step 3: Optional Person Name with live autocomplete & picker
            SectionCard(
                title = stringResource(R.string.monitoring_step_name),
                subtitle = stringResource(R.string.monitoring_name_helper)
            ) {
                when (val sel = state.nameSelection) {
                    is NameSelectionState.Skipped -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PersonOff, contentDescription = null)
                                    Text(stringResource(R.string.monitoring_name_skipped), style = MaterialTheme.typography.bodyMedium)
                                }
                                TextButton(onClick = viewModel::onEnableNameEntry, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(stringResource(R.string.monitoring_change_name))
                                }
                            }
                        }
                    }

                    is NameSelectionState.SelectedExisting -> {
                        Surface(
                            color = CompliantGreenContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = CompliantGreen)
                                    Column {
                                        Text(
                                            text = stringResource(R.string.monitoring_selected_person, sel.identity.displayName),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        val profText = sel.identity.profession.displayLabel(sel.identity.professionDetail)
                                        Text(profText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                TextButton(onClick = viewModel::onClearNameSelection, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(stringResource(R.string.action_edit))
                                }
                            }
                        }
                    }

                    is NameSelectionState.CreateNew -> {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                    Text(
                                        text = stringResource(R.string.monitoring_new_person_badge, sel.displayName),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                TextButton(onClick = viewModel::onClearNameSelection, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(stringResource(R.string.action_edit))
                                }
                            }
                        }
                    }

                    is NameSelectionState.Idle -> {
                        OutlinedTextField(
                            value = state.nameInput,
                            onValueChange = viewModel::onNameInputChanged,
                            label = { Text(stringResource(R.string.monitoring_name_label)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            supportingText = {
                                Text(
                                    if (state.profession == null) {
                                        "Pilih profesi di nomor 1 agar saran nama tersimpan muncul."
                                    } else {
                                        stringResource(R.string.monitoring_name_helper)
                                    }
                                )
                            },
                            singleLine = true,
                            trailingIcon = {
                                if (state.nameInput.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.onNameInputChanged("") }) {
                                        Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.action_clear))
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (state.nameInput.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            AutocompleteSuggestionsDropdown(
                                query = state.nameInput,
                                matchResult = state.matchResult,
                                rejectedIds = state.rejectedCandidateIds,
                                onSelectCandidate = viewModel::onConfirmExistingCandidate,
                                onRejectCandidate = viewModel::onRejectCandidate,
                                onRegisterNew = viewModel::onRegisterAsNewPerson
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = viewModel::onOpenPersonnelPicker,
                            colors = ButtonDefaults.filledTonalButtonColors(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.monitoring_pick_existing), maxLines = 1)
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = viewModel::onSkipName,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.PersonOff, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.monitoring_skip_name))
                        }
                    }
                }

                if (state.validationErrors.any { it is ValidationError.NameConfirmationRequired }) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FieldErrorText(stringResource(R.string.monitoring_error_name_confirmation))
                }
            }

            // Step 4: Per-Moment WHO Hygiene Selection (can be partially filled for Draft!)
            SectionCard(
                title = stringResource(R.string.monitoring_step_moment),
                subtitle = "Bisa diisi sebagian lalu tekan \"Simpan Sementara\" untuk diedit lagi di Riwayat. Semua wajib lengkap saat \"Finalisasi\"."
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    WhoMoment.entries.forEach { moment ->
                        val input = state.momentInputs[moment] ?: MomentEvaluationInput()
                        val missingMethod = state.validationErrors.any {
                            it is ValidationError.MomentSelectionIncomplete && it.moment == moment
                        }
                        val missingGloves = moment.requiresGloves &&
                            state.validationErrors.any { it is ValidationError.Moment3GlovesRequired }

                        MomentPerItemCard(
                            moment = moment,
                            input = input,
                            showMethodError = missingMethod,
                            showGlovesError = missingGloves,
                            onSelectMethod = { viewModel.onMomentMethodSelected(moment, it) },
                            onSelectGloves = { viewModel.onMoment3GlovesSelected(it) },
                            onClear = { viewModel.onMomentCleared(moment) }
                        )
                    }
                }
            }

            // Step 5: Optional Notes
            SectionCard(title = stringResource(R.string.monitoring_step_notes)) {
                OutlinedTextField(
                    value = state.notes,
                    onValueChange = viewModel::onNotesChanged,
                    label = { Text(stringResource(R.string.monitoring_notes_label)) },
                    supportingText = { Text("${state.notes.length}/${ObservationValidator.MAX_NOTES_LENGTH}") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.validationErrors.any { it is ValidationError.NotesTooLong }) {
                    Spacer(modifier = Modifier.height(4.dp))
                    FieldErrorText(stringResource(R.string.monitoring_error_notes_length, ObservationValidator.MAX_NOTES_LENGTH))
                }
            }

            if (state.validationErrors.isNotEmpty()) {
                InlineErrorBanner(
                    message = "Untuk Finalisasi, lengkapi bagian yang ditandai. Atau tekan \"Simpan Sementara\" untuk melanjutkan nanti."
                )
            }

            // PRIMARY & LARGER ACTION: Simpan Sementara (safe default so users don't accidentally lock data)
            Button(
                onClick = { viewModel.onSaveDraft(onDraftSaved = { onNavigateBack?.invoke() }) },
                enabled = !state.isSaving && !state.isSavingDraft,
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                if (state.isSavingDraft) {
                    CircularProgressIndicator(strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp), color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Menyimpan sementara…", style = MaterialTheme.typography.titleMedium)
                } else {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isDraftEditMode) "Perbarui Simpan Sementara" else "Simpan Sementara",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // SMALLER SECONDARY ACTION: Finalisasi (requires warning checkbox inside dialog before locking)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                OutlinedButton(
                    onClick = viewModel::onRequestSubmitRecap,
                    enabled = !state.isSaving && !state.isSavingDraft,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.8f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CautionAmber)
                ) {
                    if (state.isSaving) {
                        CircularProgressIndicator(
                            color = CautionAmber,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Memproses…", style = MaterialTheme.typography.labelLarge)
                    } else {
                        Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Finalisasi", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (state.isPersonnelPickerOpen) {
        PersonnelPickerDialog(
            query = state.personnelPickerQuery,
            selectedProfession = state.profession,
            allPersonnel = state.availablePersonnel,
            onQueryChanged = viewModel::onPersonnelPickerQueryChanged,
            onSelect = viewModel::onSelectFromPicker,
            onDismiss = viewModel::onDismissPersonnelPicker
        )
    }

    val recap = state.recap
    if (state.showRecapDialog && recap != null) {
        RecapitulationConfirmDialog(
            recap = recap,
            acknowledged = state.finalizationAcknowledged,
            onAcknowledgedChanged = viewModel::onFinalizationAcknowledgedChanged,
            onDismiss = viewModel::onDismissRecap,
            onConfirm = { viewModel.onConfirmSubmit(onCommitted = { onNavigateBack?.invoke() }) }
        )
    }

    if (showDiscardDraftDialog && isDraftEditMode && onNavigateBack != null) {
        AlertDialog(
            onDismissRequest = { showDiscardDraftDialog = false },
            title = { Text("Keluar tanpa menyimpan?") },
            text = {
                Text(
                    text = "Perubahan yang belum disimpan pada data sementara ini akan hilang. Simpan dulu atau keluar tanpa menyimpan?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDiscardDraftDialog = false
                        viewModel.onSaveDraft(onDraftSaved = { onNavigateBack() })
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Simpan & Keluar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDiscardDraftDialog = false
                        onNavigateBack()
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Keluar Tanpa Simpan")
                }
            }
        )
    }
}

@Composable
private fun MomentPerItemCard(
    moment: WhoMoment,
    input: MomentEvaluationInput,
    showMethodError: Boolean,
    showGlovesError: Boolean,
    onSelectMethod: (HandHygieneMethod) -> Unit,
    onSelectGloves: (GloveUsage) -> Unit,
    onClear: () -> Unit
) {
    val isComplete = input.method != null &&
        (!moment.requiresGloves || (input.glovesUsed == GloveUsage.YES || input.glovesUsed == GloveUsage.NO))
    val isMomentCompliant = input.method != null &&
        input.method != HandHygieneMethod.NOT_APPLICABLE &&
        (!moment.requiresGloves || input.glovesUsed == GloveUsage.YES)

    val borderColor = when {
        showMethodError || showGlovesError -> NonCompliantRed
        isComplete && isMomentCompliant -> CompliantGreen
        isComplete && !isMomentCompliant -> NonCompliantRed.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    }
    val cardBg = when {
        isComplete && isMomentCompliant -> CompliantGreenContainer.copy(alpha = 0.25f)
        isComplete && !isMomentCompliant -> NonCompliantRedContainer.copy(alpha = 0.25f)
        else -> MaterialTheme.colorScheme.surface
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(if (isComplete || showMethodError || showGlovesError) 1.5.dp else 1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${moment.number}. ${moment.labelId}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (input.method != null || input.glovesUsed != null) {
                    TextButton(onClick = onClear) {
                        Icon(Icons.Rounded.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.monitoring_moment_clear))
                    }
                }
                if (isComplete) {
                    Icon(
                        imageVector = if (isMomentCompliant) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                        contentDescription = null,
                        tint = if (isMomentCompliant) CompliantGreen else NonCompliantRed,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactChoiceChip(
                    label = stringResource(R.string.method_handwash),
                    selected = input.method == HandHygieneMethod.SOAP_AND_WATER,
                    selectedBg = CompliantGreenContainer,
                    selectedFg = CompliantGreen,
                    onClick = { onSelectMethod(HandHygieneMethod.SOAP_AND_WATER) },
                    modifier = Modifier.weight(1f)
                )
                CompactChoiceChip(
                    label = stringResource(R.string.method_handrub),
                    selected = input.method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB,
                    selectedBg = MaterialTheme.colorScheme.primaryContainer,
                    selectedFg = MaterialTheme.colorScheme.primary,
                    onClick = { onSelectMethod(HandHygieneMethod.ALCOHOL_BASED_HANDRUB) },
                    modifier = Modifier.weight(1f)
                )
                CompactChoiceChip(
                    label = stringResource(R.string.method_not_applicable),
                    selected = input.method == HandHygieneMethod.NOT_APPLICABLE,
                    selectedBg = NonCompliantRedContainer,
                    selectedFg = NonCompliantRed,
                    onClick = { onSelectMethod(HandHygieneMethod.NOT_APPLICABLE) },
                    modifier = Modifier.weight(1f)
                )
            }

            if (showMethodError) {
                FieldErrorText("Pilih Handwash, Handrub, atau Tidak.")
            }

            if (moment.requiresGloves) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                Text(
                    text = stringResource(R.string.monitoring_moment_m3_gloves_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = CautionAmber
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactChoiceChip(
                        label = stringResource(R.string.gloves_yes),
                        selected = input.glovesUsed == GloveUsage.YES,
                        selectedBg = CompliantGreenContainer,
                        selectedFg = CompliantGreen,
                        onClick = { onSelectGloves(GloveUsage.YES) },
                        modifier = Modifier.weight(1f)
                    )
                    CompactChoiceChip(
                        label = stringResource(R.string.gloves_no),
                        selected = input.glovesUsed == GloveUsage.NO,
                        selectedBg = NonCompliantRedContainer,
                        selectedFg = NonCompliantRed,
                        onClick = { onSelectGloves(GloveUsage.NO) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (showGlovesError) {
                    FieldErrorText(stringResource(R.string.monitoring_error_m3_gloves))
                }
            }
        }
    }
}

@Composable
private fun CompactChoiceChip(
    label: String,
    selected: Boolean,
    selectedBg: Color,
    selectedFg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) selectedBg else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) selectedFg else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
        ),
        modifier = modifier.heightIn(min = 48.dp).semantics { this.selected = selected }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) selectedFg else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PersonnelPickerDialog(
    query: String,
    selectedProfession: Profession?,
    allPersonnel: List<PersonnelIdentity>,
    onQueryChanged: (String) -> Unit,
    onSelect: (PersonnelIdentity) -> Unit,
    onDismiss: () -> Unit
) {
    val cleanQuery = query.trim().lowercase()
    val filtered = allPersonnel.filter { person ->
        val matchProf = selectedProfession == null || person.profession == selectedProfession
        val matchQuery = cleanQuery.isEmpty() ||
            person.displayName.lowercase().contains(cleanQuery) ||
            person.profession.labelId.lowercase().contains(cleanQuery) ||
            person.professionDetail.orEmpty().lowercase().contains(cleanQuery)
        matchProf && matchQuery
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (selectedProfession != null) {
                    "${stringResource(R.string.monitoring_pick_existing_title)} (${selectedProfession.labelId})"
                } else stringResource(R.string.monitoring_pick_existing_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChanged,
                    placeholder = { Text(stringResource(R.string.personnel_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChanged("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = stringResource(R.string.action_clear))
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.monitoring_pick_existing_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.id.toString() }) { person ->
                            Surface(
                                onClick = { onSelect(person) },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(person.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                                        val profText = person.profession.displayLabel(person.professionDetail)
                                        Text(profText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.action_close))
            }
        }
    )
}

@Composable
private fun AutocompleteSuggestionsDropdown(
    query: String,
    matchResult: IdentityResolutionResult,
    rejectedIds: Set<UUID>,
    onSelectCandidate: (MatchCandidate) -> Unit,
    onRejectCandidate: (MatchCandidate) -> Unit,
    onRegisterNew: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            var hasVisibleSuggestions = false
            when (matchResult) {
                is IdentityResolutionResult.PrefixSuggestions -> {
                    val visible = matchResult.candidates.filterNot { it.identity.id in rejectedIds }
                    hasVisibleSuggestions = visible.isNotEmpty()
                    visible.forEachIndexed { idx, candidate ->
                        SearchStyleSuggestionRow(query, candidate) { onSelectCandidate(candidate) }
                        if (idx < visible.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    }
                }
                is IdentityResolutionResult.ExactMatches -> {
                    val visible = matchResult.candidates.filterNot { it.identity.id in rejectedIds }
                    if (visible.isNotEmpty()) {
                        hasVisibleSuggestions = true
                        Text(
                            text = stringResource(if (visible.size > 1) R.string.monitoring_match_exact_multi_title else R.string.monitoring_match_exact_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                        visible.forEach { candidate ->
                            CandidateConfirmRow(
                                candidate = candidate,
                                highlightColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                onYes = { onSelectCandidate(candidate) },
                                onNo = { onRejectCandidate(candidate) }
                            )
                        }
                    }
                }
                is IdentityResolutionResult.FuzzySuggestions -> {
                    val visible = matchResult.candidates.filterNot { it.identity.id in rejectedIds }
                    if (visible.isNotEmpty()) {
                        hasVisibleSuggestions = true
                        Text(
                            text = stringResource(R.string.monitoring_match_fuzzy_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = CautionAmber,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                        visible.forEach { candidate ->
                            CandidateConfirmRow(
                                candidate = candidate,
                                highlightColor = CautionAmberContainer.copy(alpha = 0.65f),
                                onYes = { onSelectCandidate(candidate) },
                                onNo = { onRejectCandidate(candidate) }
                            )
                        }
                    }
                }
                is IdentityResolutionResult.NoMatch, is IdentityResolutionResult.BlankInput -> Unit
            }

            if (hasVisibleSuggestions) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            }
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onRegisterNew).heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(
                    text = "${stringResource(R.string.monitoring_register_new)}: \"${query.trim()}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun SearchStyleSuggestionRow(query: String, candidate: MatchCandidate, onClick: () -> Unit) {
    val display = candidate.identity.displayName
    val trimmedQuery = query.trim()
    val matchIdx = if (trimmedQuery.isNotEmpty()) {
        display.lowercase(Locale.ROOT).indexOf(trimmedQuery.lowercase(Locale.ROOT))
    } else -1
    val annotated = buildAnnotatedString {
        if (matchIdx in 0 until display.length && trimmedQuery.isNotEmpty()) {
            val endIdx = (matchIdx + trimmedQuery.length).coerceAtMost(display.length)
            append(display.substring(0, matchIdx))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)) {
                append(display.substring(matchIdx, endIdx))
            }
            append(display.substring(endIdx))
        } else append(display)
    }

    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = annotated, style = MaterialTheme.typography.bodyLarge)
            val profText = candidate.identity.profession.displayLabel(candidate.identity.professionDetail)
            Text(profText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("Pilih", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun CandidateConfirmRow(candidate: MatchCandidate, highlightColor: Color, onYes: () -> Unit, onNo: () -> Unit) {
    Surface(
        color = highlightColor,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Person, contentDescription = null)
                Column {
                    Text(candidate.identity.displayName, style = MaterialTheme.typography.titleSmall)
                    Text(candidate.identity.profession.displayLabel(candidate.identity.professionDetail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onYes, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.monitoring_match_yes))
                }
                OutlinedButton(onClick = onNo, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.monitoring_match_no))
                }
            }
        }
    }
}

@Composable
private fun RecapitulationConfirmDialog(
    recap: ObservationRecap,
    acknowledged: Boolean,
    onAcknowledgedChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Konfirmasi Finalisasi", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RecapKeyValue("Profesi", recap.professionLabel)
                RecapKeyValue("Ruangan", recap.room)
                RecapKeyValue("Nama", recap.nameLabel)
                if (recap.notes.isNotBlank()) RecapKeyValue("Catatan", recap.notes)

                HorizontalDivider()
                Surface(
                    color = if (recap.overallCompliant) CompliantGreenContainer else NonCompliantRedContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Hasil evaluasi: ${if (recap.overallCompliant) "PATUH (5/5)" else "TIDAK PATUH (${recap.compliantMomentsCount}/5 momen patuh)"}",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (recap.overallCompliant) CompliantGreen else NonCompliantRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text("Rincian Momen WHO:", style = MaterialTheme.typography.titleSmall)
                recap.entries.forEach { entry ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (entry.isCompliant) Icons.Rounded.CheckCircle else Icons.Rounded.Cancel,
                            contentDescription = null,
                            tint = if (entry.isCompliant) CompliantGreen else NonCompliantRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${entry.moment.number}. ${entry.moment.labelId}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            val detail = buildString {
                                append(entry.methodLabel)
                                if (entry.glovesLabel != null) append("  •  Sarung tangan: ${entry.glovesLabel}")
                                if (entry.reasonIfNonCompliant != null) append(" (${entry.reasonIfNonCompliant})")
                            }
                            Text(detail, style = MaterialTheme.typography.bodySmall, color = if (entry.isCompliant) CompliantGreen else NonCompliantRed)
                        }
                    }
                }

                HorizontalDivider()
                // Mandatory warning acknowledgement checkbox to prevent accidental finalization
                Surface(
                    color = CautionAmberContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAcknowledgedChanged(!acknowledged) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(
                            checked = acknowledged,
                            onCheckedChange = onAcknowledgedChanged
                        )
                        Text(
                            text = "Peringatan: Saya sudah memeriksa data ini dan memahami setelah difinalisasi data TIDAK BISA diubah atau dihapus lagi.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = acknowledged,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Finalisasi & Kunci")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.monitoring_recap_review_again))
            }
        }
    )
}

@Composable
private fun RecapKeyValue(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun FieldErrorText(message: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun InlineErrorBanner(message: String) {
    Surface(color = NonCompliantRedContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = NonCompliantRed)
            Text(message, style = MaterialTheme.typography.bodyMedium, color = NonCompliantRed)
        }
    }
}
