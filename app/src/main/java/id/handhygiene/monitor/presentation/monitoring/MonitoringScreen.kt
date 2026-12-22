package id.handhygiene.monitor.presentation.monitoring

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.font.FontWeight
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
            // Success confirmation banner (only shown after DB commit succeeds)
            if (state.saveSuccessMessage && !isEditMode) {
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
                            text = stringResource(R.string.monitoring_record_another),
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

            // Step 2: Optional Person Name with safe matching workflow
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
                            supportingText = { Text(stringResource(R.string.monitoring_name_helper)) },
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

                        Spacer(modifier = Modifier.height(10.dp))

                        // Match candidates (plain Indonesian language, zero scores or algorithm jargon)
                        if (state.nameInput.isNotBlank()) {
                            IdentityMatchSuggestionsPanel(
                                matchResult = state.matchResult,
                                rejectedIds = state.rejectedCandidateIds,
                                onConfirmCandidate = viewModel::onConfirmExistingCandidate,
                                onRejectCandidate = viewModel::onRejectCandidate,
                                onRegisterNew = viewModel::onRegisterAsNewPerson
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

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

            // Step 3: WHO Five Moments
            SectionCard(title = stringResource(R.string.monitoring_step_moment)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WhoMoment.entries.forEach { moment ->
                        val isSelected = state.moment == moment
                        MomentOptionCard(
                            moment = moment,
                            selected = isSelected,
                            onClick = { viewModel.onMomentSelected(moment) }
                        )
                    }
                }
                if (state.validationErrors.any { it is ValidationError.MomentRequired }) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FieldErrorText(stringResource(R.string.monitoring_error_moment))
                }
            }

            // Step 4: Hand Hygiene Performed?
            SectionCard(title = stringResource(R.string.monitoring_step_performed)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val yesSelected = state.performed == true
                    val noSelected = state.performed == false
                    ChoiceButton(
                        text = stringResource(R.string.monitoring_performed_yes),
                        selected = yesSelected,
                        selectedContainerColor = CompliantGreenContainer,
                        selectedContentColor = CompliantGreen,
                        onClick = { viewModel.onPerformedSelected(true) },
                        modifier = Modifier.weight(1f)
                    )
                    ChoiceButton(
                        text = stringResource(R.string.monitoring_performed_no),
                        selected = noSelected,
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

            // Step 5: Method
            SectionCard(title = stringResource(R.string.monitoring_step_method)) {
                if (state.performed == false) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null)
                            Text(
                                text = stringResource(R.string.monitoring_method_na_info),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ChoiceButton(
                            text = stringResource(R.string.method_handrub),
                            selected = state.method == HandHygieneMethod.ALCOHOL_BASED_HANDRUB,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedContentColor = MaterialTheme.colorScheme.primary,
                            onClick = { viewModel.onMethodSelected(HandHygieneMethod.ALCOHOL_BASED_HANDRUB) },
                            modifier = Modifier.weight(1f)
                        )
                        ChoiceButton(
                            text = stringResource(R.string.method_soap_water),
                            selected = state.method == HandHygieneMethod.SOAP_AND_WATER,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedContentColor = MaterialTheme.colorScheme.primary,
                            onClick = { viewModel.onMethodSelected(HandHygieneMethod.SOAP_AND_WATER) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (state.validationErrors.any {
                        it is ValidationError.MethodRequired || it is ValidationError.MethodMustBeNotApplicable
                    }
                ) {
                    Spacer(modifier = Modifier.height(8.dp))
                    FieldErrorText(stringResource(R.string.monitoring_error_method))
                }
            }

            // Step 6: Glove Usage
            SectionCard(
                title = stringResource(R.string.monitoring_step_gloves),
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

            // Step 7: Optional Notes
            SectionCard(title = stringResource(R.string.monitoring_step_notes)) {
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
                    message = "Lengkapi bagian yang ditandai sebelum menyimpan."
                )
            }

            // Primary Save Action
            Button(
                onClick = { viewModel.onSave(onEditFinished = { onNavigateBack?.invoke() }) },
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
}

@Composable
private fun IdentityMatchSuggestionsPanel(
    matchResult: IdentityResolutionResult,
    rejectedIds: Set<java.util.UUID>,
    onConfirmCandidate: (MatchCandidate) -> Unit,
    onRejectCandidate: (MatchCandidate) -> Unit,
    onRegisterNew: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (matchResult) {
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
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    visible.forEach { candidate ->
                        CandidateCard(
                            candidate = candidate,
                            highlightColor = MaterialTheme.colorScheme.primaryContainer,
                            onYes = { onConfirmCandidate(candidate) },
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
                        style = MaterialTheme.typography.titleSmall,
                        color = CautionAmber
                    )
                    visible.forEach { candidate ->
                        CandidateCard(
                            candidate = candidate,
                            highlightColor = CautionAmberContainer,
                            onYes = { onConfirmCandidate(candidate) },
                            onNo = { onRejectCandidate(candidate) }
                        )
                    }
                }
            }

            is IdentityResolutionResult.NoMatch,
            is IdentityResolutionResult.BlankInput -> Unit
        }

        Button(
            onClick = onRegisterNew,
            colors = ButtonDefaults.filledTonalButtonColors(),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
        ) {
            Icon(Icons.Rounded.PersonAdd, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.monitoring_register_new))
        }
    }
}

@Composable
private fun CandidateCard(
    candidate: MatchCandidate,
    highlightColor: androidx.compose.ui.graphics.Color,
    onYes: () -> Unit,
    onNo: () -> Unit
) {
    Surface(
        color = highlightColor,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Person, contentDescription = null)
                Column {
                    Text(
                        text = candidate.identity.displayName,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = candidate.identity.profession.labelId,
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
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
            }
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
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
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
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = moment.labelId,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ChoiceButton(
    text: String,
    selected: Boolean,
    selectedContainerColor: androidx.compose.ui.graphics.Color,
    selectedContentColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) selectedContainerColor else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) selectedContentColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .heightIn(min = 56.dp)
            .semantics { this.selected = selected }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = selectedContentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) selectedContentColor else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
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
