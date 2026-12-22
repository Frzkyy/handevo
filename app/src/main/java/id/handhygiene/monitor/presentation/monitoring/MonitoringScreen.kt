package id.handhygiene.monitor.presentation.monitoring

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
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.handhygiene.monitor.R
import id.handhygiene.monitor.domain.identity.IdentityResolutionResult
import id.handhygiene.monitor.domain.identity.MatchCandidate
import id.handhygiene.monitor.domain.model.GloveUsage
import id.handhygiene.monitor.domain.model.HandHygieneMethod
import id.handhygiene.monitor.domain.model.Profession
import id.handhygiene.monitor.domain.model.WhoMoment
import id.handhygiene.monitor.domain.validation.ObservationValidator
import id.handhygiene.monitor.domain.validation.ValidationError
import id.handhygiene.monitor.ui.components.SectionCard
import id.handhygiene.monitor.ui.theme.CautionAmber
import id.handhygiene.monitor.ui.theme.CautionAmberContainer
import id.handhygiene.monitor.ui.theme.CompliantGreen
import id.handhygiene.monitor.ui.theme.CompliantGreenContainer
import id.handhygiene.monitor.ui.theme.NonCompliantRed
import id.handhygiene.monitor.ui.theme.NonCompliantRedContainer
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MonitoringScreen(
    viewModel: MonitoringViewModel,
    isEditMode: Boolean = false,
    onNavigateBack: (() -> Unit)? = null,
    onOpenSettings: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(
                                if (isEditMode) R.string.monitoring_edit_title else R.string.monitoring_title
                            ),
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (!isEditMode) {
                            Text(
                                text = stringResource(R.string.monitoring_today_count, state.todayObservationCount),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    if (isEditMode && onNavigateBack != null) {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.action_back)
                            )
                        }
                    }
                },
                actions = {
                    if (!isEditMode) {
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
        if (state.isLoadingEdit) {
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
            // Success confirmation banner (only shown after DB transaction commits)
            if (state.lastSavedSummary != null && !isEditMode) {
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
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = CompliantGreen)
                            Text(
                                text = stringResource(R.string.monitoring_saved_title),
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
                            onClick = viewModel::onDismissSuccessBanner,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(stringResource(R.string.action_close))
                        }
                    }
                }
            }

            if (isEditMode && state.originalDateLabel != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.monitoring_edit_date_label, state.originalDateLabel!!),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (state.errorMessage != null) {
                InlineErrorBanner(message = state.errorMessage!!)
            }

            // Step 1: Mandatory Profession
            SectionCard(title = stringResource(R.string.monitoring_step_profession)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Profession.entries.forEach { profession ->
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
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (state.validationErrors.any { it is ValidationError.ProfessionRequired }) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FieldErrorText(stringResource(R.string.monitoring_error_profession))
                }
            }

            // Step 2: Optional Person Name with Google-style live autocomplete dropdown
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.PersonOff, contentDescription = null)
                                    Text(
                                        text = stringResource(R.string.monitoring_name_skipped),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                TextButton(
                                    onClick = viewModel::onEnableNameEntry,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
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
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = sel.identity.profession.labelId,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = viewModel::onClearNameSelection,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Rounded.PersonAdd,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = stringResource(R.string.monitoring_new_person_badge, sel.displayName),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                TextButton(
                                    onClick = viewModel::onClearNameSelection,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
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
                                        Icon(
                                            Icons.Rounded.Clear,
                                            contentDescription = stringResource(R.string.action_clear)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        // Google-search-style live autocomplete dropdown right below the input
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.monitoring_pick_existing),
                                maxLines = 1
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = viewModel::onSkipName,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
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

            // Step 3: WHO Five Moments (multi-select checklist for new observation, single for edit)
            SectionCard(
                title = stringResource(R.string.monitoring_step_moment),
                subtitle = if (!isEditMode) stringResource(R.string.monitoring_moment_multi_hint) else null
            ) {
                if (!isEditMode) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(R.string.monitoring_moments_checked_count, state.checkedMoments.size),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = viewModel::onSelectAllMoments,
                                colors = ButtonDefaults.filledTonalButtonColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.monitoring_select_all_moments),
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = viewModel::onClearAllMoments,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.monitoring_clear_all_moments),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        WhoMoment.entries.forEach { moment ->
                            MomentCheckboxCard(
                                moment = moment,
                                checked = moment in state.checkedMoments,
                                onToggle = { viewModel.onToggleMoment(moment) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.onEvaluateAllFiveMomentsChanged(!state.evaluateAllFiveMoments) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = state.evaluateAllFiveMoments,
                            onCheckedChange = viewModel::onEvaluateAllFiveMomentsChanged
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.monitoring_evaluate_all_label),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        WhoMoment.entries.forEach { moment ->
                            MomentOptionCard(
                                moment = moment,
                                selected = state.moment == moment,
                                onClick = { viewModel.onMomentSelected(moment) }
                            )
                        }
                    }
                }
                if (state.validationErrors.any { it is ValidationError.MomentRequired }) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FieldErrorText(stringResource(R.string.monitoring_error_moment))
                }
            }

            // Edit-only Step 4: explicit Performed toggle for a single historical record.
            // Removed in New Observation mode because it is determined directly by Step 3 checkboxes.
            if (isEditMode) {
                SectionCard(title = stringResource(R.string.monitoring_step_performed)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ChoiceButton(
                            text = stringResource(R.string.monitoring_performed_yes),
                            selected = state.performed == true,
                            selectedContainerColor = CompliantGreenContainer,
                            selectedContentColor = CompliantGreen,
                            onClick = { viewModel.onPerformedSelected(true) },
                            modifier = Modifier.weight(1f)
                        )
                        ChoiceButton(
                            text = stringResource(R.string.monitoring_performed_no),
                            selected = state.performed == false,
                            selectedContainerColor = NonCompliantRedContainer,
                            selectedContentColor = NonCompliantRed,
                            onClick = { viewModel.onPerformedSelected(false) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (state.validationErrors.any { it is ValidationError.PerformedRequired }) {
                        Spacer(modifier = Modifier.height(8.dp))
                        FieldErrorText(stringResource(R.string.monitoring_error_performed))
                    }
                }
            }

            // Step 4 (new) / Step 5 (edit): Method — includes [Tidak ada]
            val hasCheckedMoments = if (isEditMode) state.performed == true else state.checkedMoments.isNotEmpty()
            SectionCard(
                title = stringResource(
                    if (isEditMode) R.string.monitoring_step_method_edit else R.string.monitoring_step_method
                ),
                subtitle = stringResource(
                    if (hasCheckedMoments) {
                        R.string.monitoring_method_required_hint
                    } else {
                        R.string.monitoring_method_optional_hint
                    }
                )
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ChoiceButton(
                            text = stringResource(R.string.method_handrub),
                            selected = state.method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedContentColor = MaterialTheme.colorScheme.primary,
                            onClick = { viewModel.onMethodSelected(HandHygieneMethod.ALCOHOL_BASED_HANDRUB) },
                            enabled = hasCheckedMoments,
                            modifier = Modifier.weight(1f)
                        )
                        ChoiceButton(
                            text = stringResource(R.string.method_soap_water),
                            selected = state.method == HandHygieneMethod.SOAP_AND_WATER,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedContentColor = MaterialTheme.colorScheme.primary,
                            onClick = { viewModel.onMethodSelected(HandHygieneMethod.SOAP_AND_WATER) },
                            enabled = hasCheckedMoments,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    // Explicit [Tidak ada] option
                    ChoiceButton(
                        text = "[${stringResource(R.string.method_not_applicable)}]",
                        selected = state.method == HandHygieneMethod.NOT_APPLICABLE || (!hasCheckedMoments && state.method == null),
                        selectedContainerColor = NonCompliantRedContainer,
                        selectedContentColor = NonCompliantRed,
                        onClick = { viewModel.onMethodSelected(HandHygieneMethod.NOT_APPLICABLE) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (state.validationErrors.any {
                        it is ValidationError.MethodRequired || it is ValidationError.MethodMustBeNotApplicable
                    }
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FieldErrorText(stringResource(R.string.monitoring_error_method))
                }
            }

            // Step 5 (new) / Step 6 (edit): Glove Usage
            SectionCard(
                title = stringResource(
                    if (isEditMode) R.string.monitoring_step_gloves_edit else R.string.monitoring_step_gloves
                ),
                subtitle = stringResource(R.string.monitoring_gloves_reminder)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GloveUsage.entries.forEach { usage ->
                        val isSelected = state.glovesUsed == usage
                        FilterChip(
                            selected = isSelected,
                            onClick = { viewModel.onGlovesSelected(usage) },
                            label = {
                                Text(
                                    text = usage.labelId,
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
                if (state.validationErrors.any { it is ValidationError.GlovesRequired }) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FieldErrorText(stringResource(R.string.monitoring_error_gloves))
                }
            }

            // Step 6 (new) / Step 7 (edit): Optional Notes
            SectionCard(
                title = stringResource(
                    if (isEditMode) R.string.monitoring_step_notes_edit else R.string.monitoring_step_notes
                )
            ) {
                OutlinedTextField(
                    value = state.notes,
                    onValueChange = viewModel::onNotesChanged,
                    label = { Text(stringResource(R.string.monitoring_notes_label)) },
                    supportingText = {
                        Text("${state.notes.length}/${ObservationValidator.MAX_NOTES_LENGTH}")
                    },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                if (state.validationErrors.any { it is ValidationError.NotesTooLong }) {
                    Spacer(modifier = Modifier.height(4.dp))
                    FieldErrorText(
                        stringResource(
                            R.string.monitoring_error_notes_length,
                            ObservationValidator.MAX_NOTES_LENGTH
                        )
                    )
                }
            }

            if (state.validationErrors.isNotEmpty()) {
                InlineErrorBanner(
                    message = "Lengkapi bagian yang ditandai sebelum melanjutkan ke ringkasan."
                )
            }

            // Primary action opens the Recapitulation Confirmation Dialog before saving.
            Button(
                onClick = viewModel::onRequestSaveRecap,
                enabled = !state.isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(stringResource(R.string.monitoring_saving))
                } else {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(
                            if (isEditMode) R.string.monitoring_update_button else R.string.monitoring_save_button
                        ),
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    // Searchable "Pilih dari orang yang sudah ada" dialog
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

    // Recapitulation / Verification Confirmation Dialog
    val recap = state.recap
    if (state.showRecapDialog && recap != null) {
        RecapitulationConfirmDialog(
            recap = recap,
            onDismiss = viewModel::onDismissRecap,
            onConfirm = { viewModel.onConfirmSave(onEditFinished = { onNavigateBack?.invoke() }) }
        )
    }
}

@Composable
private fun PersonnelPickerDialog(
    query: String,
    selectedProfession: Profession?,
    allPersonnel: List<id.handhygiene.monitor.domain.model.PersonnelIdentity>,
    onQueryChanged: (String) -> Unit,
    onSelect: (id.handhygiene.monitor.domain.model.PersonnelIdentity) -> Unit,
    onDismiss: () -> Unit
) {
    val cleanQuery = query.trim().lowercase()
    val filtered = allPersonnel
        .filter { person ->
            val matchProf = selectedProfession == null || person.profession == selectedProfession
            val matchQuery = cleanQuery.isEmpty() ||
                person.displayName.lowercase().contains(cleanQuery) ||
                person.profession.labelId.lowercase().contains(cleanQuery)
            matchProf && matchQuery
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (selectedProfession != null) {
                    "${stringResource(R.string.monitoring_pick_existing_title)} (${selectedProfession.labelId})"
                } else {
                    stringResource(R.string.monitoring_pick_existing_title)
                },
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { it.id.toString() }) { person ->
                            Surface(
                                onClick = { onSelect(person) },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = person.displayName,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = person.profession.labelId,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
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
            when (matchResult) {
                is IdentityResolutionResult.PrefixSuggestions -> {
                    val visible = matchResult.candidates.filterNot { it.identity.id in rejectedIds }
                    if (visible.isNotEmpty()) {
                        visible.forEachIndexed { idx, candidate ->
                            SearchStyleSuggestionRow(
                                query = query,
                                candidate = candidate,
                                onClick = { onSelectCandidate(candidate) }
                            )
                            if (idx < visible.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                            }
                        }
                    }
                }

                is IdentityResolutionResult.ExactMatches -> {
                    val visible = matchResult.candidates.filterNot { it.identity.id in rejectedIds }
                    if (visible.isNotEmpty()) {
                        val headerRes = if (visible.size > 1) {
                            R.string.monitoring_match_exact_multi_title
                        } else {
                            R.string.monitoring_match_exact_title
                        }
                        Text(
                            text = stringResource(headerRes),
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

                is IdentityResolutionResult.NoMatch,
                is IdentityResolutionResult.BlankInput -> Unit
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onRegisterNew)
                    .heightIn(min = 50.dp)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PersonAdd,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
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
private fun SearchStyleSuggestionRow(
    query: String,
    candidate: MatchCandidate,
    onClick: () -> Unit
) {
    val display = candidate.identity.displayName
    val matchIdx = display.lowercase().indexOf(query.trim().lowercase())
    val annotated = buildAnnotatedString {
        if (matchIdx >= 0 && query.trim().isNotEmpty()) {
            val endIdx = (matchIdx + query.trim().length).coerceAtMost(display.length)
            append(display.substring(0, matchIdx))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)) {
                append(display.substring(matchIdx, endIdx))
            }
            append(display.substring(endIdx))
        } else {
            append(display)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Person,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = annotated, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = candidate.identity.profession.labelId,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = "Pilih",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun CandidateConfirmRow(
    candidate: MatchCandidate,
    highlightColor: androidx.compose.ui.graphics.Color,
    onYes: () -> Unit,
    onNo: () -> Unit
) {
    Surface(
        color = highlightColor,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null)
                Column {
                    Text(candidate.identity.displayName, style = MaterialTheme.typography.titleSmall)
                    Text(
                        candidate.identity.profession.labelId,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onYes,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.monitoring_match_yes))
                }
                OutlinedButton(
                    onClick = onNo,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.monitoring_match_no))
                }
            }
        }
    }
}

@Composable
private fun MomentCheckboxCard(
    moment: WhoMoment,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val descRes = when (moment) {
        WhoMoment.BEFORE_PATIENT_CONTACT -> R.string.moment_1_desc
        WhoMoment.BEFORE_CLEAN_ASEPTIC_PROCEDURE -> R.string.moment_2_desc
        WhoMoment.AFTER_BODY_FLUID_EXPOSURE_RISK -> R.string.moment_3_desc
        WhoMoment.AFTER_PATIENT_CONTACT -> R.string.moment_4_desc
        WhoMoment.AFTER_PATIENT_SURROUNDINGS -> R.string.moment_5_desc
    }
    Card(
        onClick = onToggle,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (checked) {
                CompliantGreenContainer.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (checked) 2.dp else 1.dp,
            color = if (checked) CompliantGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .semantics { this.selected = checked }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = { onToggle() }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${moment.number}. ${moment.labelId}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun MomentOptionCard(
    moment: WhoMoment,
    selected: Boolean,
    onClick: () -> Unit
) {
    val descRes = when (moment) {
        WhoMoment.BEFORE_PATIENT_CONTACT -> R.string.moment_1_desc
        WhoMoment.BEFORE_CLEAN_ASEPTIC_PROCEDURE -> R.string.moment_2_desc
        WhoMoment.AFTER_BODY_FLUID_EXPOSURE_RISK -> R.string.moment_3_desc
        WhoMoment.AFTER_PATIENT_CONTACT -> R.string.moment_4_desc
        WhoMoment.AFTER_PATIENT_SURROUNDINGS -> R.string.moment_5_desc
    }
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .semantics { this.selected = selected }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.size(34.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = moment.number.toString(),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(moment.labelId, style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun RecapitulationConfirmDialog(
    recap: ObservationRecap,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.monitoring_recap_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.monitoring_recap_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (recap.zeroMomentsWarning) {
                    Surface(
                        color = NonCompliantRedContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.monitoring_recap_zero_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = NonCompliantRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                RecapKeyValue("Profesi", recap.professionLabel)
                RecapKeyValue("Nama", recap.nameLabel)
                RecapKeyValue("Metode", recap.methodLabel)
                RecapKeyValue("Sarung tangan", recap.glovesLabel)
                if (recap.notes.isNotBlank()) {
                    RecapKeyValue("Catatan", recap.notes)
                }

                HorizontalDivider()
                val checkedInRecap = recap.entries.count { it.isCompliant }
                val isStrictCompliant = recap.compliantCount == 1
                Surface(
                    color = if (isStrictCompliant) CompliantGreenContainer else NonCompliantRedContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (recap.isEditMode) {
                            "Status: ${if (isStrictCompliant) "PATUH" else "TIDAK PATUH"}"
                        } else {
                            "Hasil evaluasi: ${if (isStrictCompliant) "PATUH (5/5)" else "TIDAK PATUH ($checkedInRecap/${recap.entries.size} momen — wajib 5/5)"}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isStrictCompliant) CompliantGreen else NonCompliantRed,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Text(
                    text = "Rincian Momen WHO:",
                    style = MaterialTheme.typography.titleSmall
                )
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
                            Text(
                                text = "${entry.moment.number}. ${entry.moment.labelId}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${entry.statusLabel} • Metode: ${entry.methodLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (entry.isCompliant) CompliantGreen else NonCompliantRed
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.monitoring_recap_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(stringResource(R.string.monitoring_recap_review_again))
            }
        }
    )
}

@Composable
private fun RecapKeyValue(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ChoiceButton(
    text: String,
    selected: Boolean,
    selectedContainerColor: androidx.compose.ui.graphics.Color,
    selectedContentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val bg = when {
        !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        selected -> selectedContainerColor
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        selected -> selectedContentColor
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(
            width = if (selected && enabled) 2.dp else 1.dp,
            color = if (selected && enabled) selectedContentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        ),
        modifier = modifier
            .heightIn(min = 52.dp)
            .semantics { this.selected = selected }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (selected && enabled) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = fg,
                fontWeight = if (selected && enabled) FontWeight.Bold else FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun FieldErrorText(message: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }
}

@Composable
private fun InlineErrorBanner(message: String) {
    Surface(
        color = NonCompliantRedContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = NonCompliantRed)
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = NonCompliantRed
            )
        }
    }
}
