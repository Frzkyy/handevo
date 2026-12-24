package id.handhygiene.monitor.presentation.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.handhygiene.monitor.BuildConfig
import id.handhygiene.monitor.R
import id.handhygiene.monitor.data.backup.BackupManager
import id.handhygiene.monitor.ui.components.SectionCard
import id.handhygiene.monitor.ui.theme.CompliantGreen
import id.handhygiene.monitor.ui.theme.CompliantGreenContainer
import id.handhygiene.monitor.ui.theme.NonCompliantRed
import id.handhygiene.monitor.ui.theme.NonCompliantRedContainer

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(BackupManager.BACKUP_MIME_TYPE),
        onResult = viewModel::onExportBackup
    )
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = viewModel::onRestoreBackup
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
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
            if (state.savedMessage) {
                StatusBanner(message = stringResource(R.string.settings_saved), isError = false)
            }
            if (state.backupMessage != null) {
                StatusBanner(message = state.backupMessage!!, isError = false)
            }
            if (state.errorMessage != null) {
                StatusBanner(message = state.errorMessage!!, isError = true)
            }

            SectionCard(title = stringResource(R.string.settings_report_identity_title)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = state.hospitalName,
                        onValueChange = viewModel::onHospitalNameChanged,
                        label = { Text(stringResource(R.string.settings_hospital_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.unitName,
                        onValueChange = viewModel::onUnitNameChanged,
                        label = { Text(stringResource(R.string.settings_unit_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = state.observerName,
                        onValueChange = viewModel::onObserverNameChanged,
                        label = { Text(stringResource(R.string.settings_observer_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            SectionCard(
                title = stringResource(R.string.settings_timezone_title),
                subtitle = stringResource(R.string.settings_timezone_helper)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    viewModel.availableTimeZones.forEach { (id, label) ->
                        FilterChip(
                            selected = state.timeZoneId == id,
                            onClick = { viewModel.onTimeZoneChanged(id) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            Button(
                onClick = viewModel::onSave,
                enabled = !state.isSaving,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_save), style = MaterialTheme.typography.titleSmall)
            }

            SectionCard(
                title = stringResource(R.string.settings_backup_title),
                subtitle = stringResource(R.string.settings_backup_body)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    state.dbHealth?.let { h ->
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.settings_db_health,
                                    h.personnelCount,
                                    h.activeObservationCount,
                                    h.draftCount
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { exportBackupLauncher.launch(viewModel.suggestedBackupFileName()) },
                        enabled = !state.isBackingUp && !state.isResetting,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    ) {
                        if (state.isBackingUp) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        } else {
                            Icon(Icons.Rounded.Backup, contentDescription = null)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_backup_export))
                    }

                    OutlinedButton(
                        onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                        enabled = !state.isBackingUp && !state.isResetting,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    ) {
                        Icon(Icons.Rounded.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.settings_backup_restore))
                    }
                }
            }

            SectionCard(title = stringResource(R.string.settings_privacy_title)) {
                Text(
                    text = stringResource(R.string.settings_privacy_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SectionCard(title = stringResource(R.string.settings_clinical_note_title)) {
                Text(
                    text = stringResource(R.string.settings_clinical_note_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // Discreet, small password-protected debug reset trigger
                TextButton(
                    onClick = viewModel::onOpenDebugMode,
                    enabled = !state.isResetting
                ) {
                    Text(
                        text = "Debug mode",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (state.showDebugPasswordDialog) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissDebugPassword,
            title = { Text("Debug mode") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Masukkan password debug untuk mengakses fitur reset seluruh data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = state.debugPasswordInput,
                        onValueChange = viewModel::onDebugPasswordChanged,
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = state.debugPasswordError != null,
                        supportingText = state.debugPasswordError?.let { msg -> { Text(msg) } },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = viewModel::onVerifyDebugPassword) {
                    Text("Lanjut")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissDebugPassword) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    if (state.showDebugConfirmResetDialog) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissDebugConfirmReset,
            title = { Text("Reset SEMUA Data?") },
            text = {
                Text(
                    text = "Tindakan ini akan MENGHAPUS PERMANEN seluruh riwayat observasi final, draft belum disubmit, daftar tenaga kesehatan, dan alias nama. Data tidak dapat dikembalikan kecuali Anda memiliki file backup.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::onConfirmDebugResetAllData,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Hapus Semua Data")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissDebugConfirmReset) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun StatusBanner(message: String, isError: Boolean) {
    Surface(
        color = if (isError) NonCompliantRedContainer else CompliantGreenContainer,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (isError) NonCompliantRed else CompliantGreen
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) NonCompliantRed else CompliantGreen
            )
        }
    }
}
