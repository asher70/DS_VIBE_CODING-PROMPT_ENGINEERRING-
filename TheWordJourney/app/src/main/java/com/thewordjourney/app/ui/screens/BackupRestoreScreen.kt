package com.thewordjourney.app.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.thewordjourney.app.data.backup.BackupManifest
import com.thewordjourney.app.data.backup.BackupPreviewResult
import com.thewordjourney.app.data.backup.BackupValidationResult
import com.thewordjourney.app.data.db.BackupMetadata
import com.thewordjourney.app.data.db.UserSettings
import com.thewordjourney.app.ui.components.ParchmentCard
import com.thewordjourney.app.ui.components.StatusPill
import com.thewordjourney.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale

@Composable
fun BackupRestoreScreen(
    settings: UserSettings,
    backupHistory: List<BackupMetadata>,
    onExportBackup: suspend (OutputStream, String, String?) -> BackupManifest,
    onValidateBackup: suspend (InputStream, String?) -> BackupValidationResult,
    onRestoreBackup: suspend (BackupPreviewResult, String, Boolean) -> Unit,
    onUpdateReminderInterval: (Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var encryptEnabled by remember { mutableStateOf(false) }
    var exportPassword by remember { mutableStateOf("") }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var importFileName by remember { mutableStateOf("") }
    var importPassword by remember { mutableStateOf("") }
    var needsPassword by remember { mutableStateOf(false) }
    var validatedPreview by remember { mutableStateOf<BackupPreviewResult?>(null) }
    var replaceExisting by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            errorMessage = null
            statusMessage = null
            try {
                val fname = resolveDisplayName(context, uri) ?: "word_journey_backup_${LocalDate.now()}.zip"
                val pw = if (encryptEnabled && exportPassword.isNotBlank()) exportPassword else null
                val manifest = withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        onExportBackup(out, fname, pw)
                    } ?: error("Could not open destination file.")
                }
                statusMessage = "Exported '$fname' (${if (manifest.isEncrypted) "AES-256 encrypted" else "standard ZIP"}, SHA-256: ${manifest.payloadSha256.take(12)}…)."
            } catch (e: Exception) {
                errorMessage = "Export failed: ${e.message}"
            } finally {
                busy = false
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        importUri = uri
        importFileName = resolveDisplayName(context, uri) ?: "backup.zip"
        importPassword = ""
        validatedPreview = null
        needsPassword = false
        errorMessage = null
        statusMessage = null
        scope.launch {
            busy = true
            try {
                val res = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        onValidateBackup(stream, null)
                    } ?: BackupValidationResult.Invalid("Could not open selected backup file.")
                }
                when (res) {
                    is BackupValidationResult.Valid -> validatedPreview = res.preview
                    is BackupValidationResult.PasswordRequired -> needsPassword = true
                    is BackupValidationResult.Invalid -> errorMessage = res.reason
                }
            } finally {
                busy = false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Backup & New-Phone Restore") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ParchmentCard {
                    Text("Local-Only ZIP Backup", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Exports your reading plan, versions, completed chapters, partial verse records, sessions, notes, bookmarks, consistency history, settings, and reminders as a checksummed JSON-in-ZIP archive. Nothing is ever uploaded.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = encryptEnabled, onCheckedChange = { encryptEnabled = it })
                        Spacer(Modifier.width(10.dp))
                        Text("Encrypt backup with password (AES-256-GCM)", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (encryptEnabled) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = exportPassword,
                            onValueChange = { exportPassword = it },
                            label = { Text("Backup password (remember this to restore)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (encryptEnabled && exportPassword.length < 4) {
                                errorMessage = "Choose a password of at least 4 characters (or turn off encryption)."
                                return@Button
                            }
                            exportLauncher.launch("TheWordJourney_Backup_${LocalDate.now()}.zip")
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Download, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Export Local Backup (.zip)")
                    }
                }
            }

            item {
                ParchmentCard {
                    Text("Restore Backup", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Select a previously exported .zip backup. Checksum, version compatibility, and duplicate detection run before anything is modified.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/zip", "*/*")) },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Select Backup File (.zip)")
                    }

                    if (needsPassword && importUri != null) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = importPassword,
                            onValueChange = { importPassword = it },
                            label = { Text("Enter password for $importFileName") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    errorMessage = null
                                    val res = withContext(Dispatchers.IO) {
                                        context.contentResolver.openInputStream(importUri!!)?.use { s ->
                                            onValidateBackup(s, importPassword)
                                        } ?: BackupValidationResult.Invalid("Could not reopen file.")
                                    }
                                    when (res) {
                                        is BackupValidationResult.Valid -> {
                                            validatedPreview = res.preview
                                            needsPassword = false
                                        }
                                        is BackupValidationResult.Invalid -> errorMessage = res.reason
                                        is BackupValidationResult.PasswordRequired -> errorMessage = "Password is required."
                                    }
                                    busy = false
                                }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("Unlock & Verify Checksum") }
                    }
                }
            }

            if (statusMessage != null) {
                item {
                    ParchmentCard(containerColor = SageContainer, borderColor = ForestGreen) {
                        Text(statusMessage!!, style = MaterialTheme.typography.bodyMedium, color = ForestGreen)
                    }
                }
            }

            if (errorMessage != null) {
                item {
                    ParchmentCard(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f), borderColor = MaterialTheme.colorScheme.error) {
                        Text(errorMessage!!, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            validatedPreview?.let { pv ->
                item {
                    ParchmentCard(borderColor = StatusPlannedGreen) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Backup Validated ✓", style = MaterialTheme.typography.titleMedium, color = StatusPlannedGreen)
                            StatusPill("v${pv.manifest.formatVersion}", SageContainer, ForestGreen)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Checksum (SHA-256): ${pv.manifest.payloadSha256.take(20)}…", style = MaterialTheme.typography.bodySmall)
                        Text("Plans: ${pv.manifest.planCount} • Assignments: ${pv.manifest.assignmentCount}", style = MaterialTheme.typography.bodySmall)
                        Text("Completed chapters: ${pv.manifest.completedChapterCount} • Sessions: ${pv.manifest.sessionCount}", style = MaterialTheme.typography.bodySmall)
                        Text("Notes: ${pv.manifest.noteCount} • Bookmarks: ${pv.manifest.bookmarkCount}", style = MaterialTheme.typography.bodySmall)
                        Text(
                            "Next pending reading after restore: ${pv.nextPendingReadingNumber?.let { "Reading $it" } ?: "None / Complete"}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (pv.duplicateCompletedChapterIds.isNotEmpty() || pv.duplicateSessionIds.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Duplicates detected (will be safely deduplicated): ${pv.duplicateCompletedChapterIds.size} chapter(s), ${pv.duplicateSessionIds.size} session(s).",
                                style = MaterialTheme.typography.bodySmall,
                                color = AntiqueGold
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = replaceExisting, onCheckedChange = { replaceExisting = it })
                            Text("Clean restore (replace current local app data)", style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    busy = true
                                    try {
                                        onRestoreBackup(pv, importFileName, replaceExisting)
                                        statusMessage = "Backup restored cleanly! All progress, notes, and consistency history are verified."
                                        validatedPreview = null
                                    } catch (e: Exception) {
                                        errorMessage = "Restore failed: ${e.message}"
                                    } finally {
                                        busy = false
                                    }
                                }
                            },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)
                        ) {
                            Text("Confirm & Restore Backup")
                        }
                    }
                }
            }

            item {
                ParchmentCard {
                    Text("Automatic Local Backup Reminder", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0 to "Off", 3 to "3d", 7 to "7d", 14 to "14d", 30 to "30d").forEach { (days, label) ->
                            FilterChip(
                                selected = settings.backupReminderDays == days,
                                onClick = { onUpdateReminderInterval(days) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            if (backupHistory.isNotEmpty()) {
                item {
                    Text("Backup Activity Log", style = MaterialTheme.typography.titleMedium)
                }
                items(backupHistory, key = { it.id }) { m ->
                    val dt = SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault()).format(Date(m.createdAtEpochMs))
                    ParchmentCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(m.fileName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            StatusPill(m.backupType, if (m.backupType == "EXPORT") SageContainer else GoldContainer, if (m.backupType == "EXPORT") ForestGreen else AntiqueGold)
                        }
                        Text("$dt • ${if (m.isEncrypted) "Encrypted" else "Unencrypted"}", style = MaterialTheme.typography.bodySmall)
                        Text(m.recordSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return c.getString(idx)
        }
    }
    return uri.lastPathSegment
}
