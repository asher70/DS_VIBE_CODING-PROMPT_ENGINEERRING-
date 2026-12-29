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
import androidx.compose.ui.unit.dp
import com.thewordjourney.app.data.importer.AndroidPdfBoxExtractor
import com.thewordjourney.app.data.importer.DetectedCompletionStatus
import com.thewordjourney.app.data.importer.ImportedPlanPreview
import com.thewordjourney.app.data.repository.ImportSaveOptions
import com.thewordjourney.app.ui.components.ParchmentCard
import com.thewordjourney.app.ui.components.StatusPill
import com.thewordjourney.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream

@Composable
fun ImportPlanScreen(
    onParseStream: suspend (String, InputStream, String?, AndroidPdfBoxExtractor) -> ImportedPlanPreview,
    onSavePlan: suspend (ImportedPlanPreview, ImportSaveOptions) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var preview by remember { mutableStateOf<ImportedPlanPreview?>(null) }
    var planName by remember { mutableStateOf("") }
    var cutoffText by remember { mutableStateOf("") }
    var recordDatedHistory by remember { mutableStateOf(false) }
    var updateExistingPlan by remember { mutableStateOf(true) }
    var preserveExistingProgress by remember { mutableStateOf(true) }
    var loading by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showOnlyUncertain by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            loading = true
            errorMsg = null
            try {
                val fileName = queryFileName(context, uri) ?: "reading_plan.docx"
                val mime = context.contentResolver.getType(uri)
                val parsed = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        onParseStream(fileName, stream, mime, AndroidPdfBoxExtractor(context))
                    } ?: error("Could not open selected document.")
                }
                preview = parsed
                planName = parsed.suggestedPlanName
                if (parsed.highestExplicitlyCompletedNumber > 0) {
                    cutoffText = parsed.highestExplicitlyCompletedNumber.toString()
                } else {
                    cutoffText = ""
                }
                updateExistingPlan = parsed.planDiff != null
                recordDatedHistory = false // Never assume; require explicit user opt-in!
            } catch (e: Exception) {
                errorMsg = "Failed to import file: ${e.message ?: "Unknown error"}"
            } finally {
                loading = false
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Import Reading Plan") },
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
                    Text("Select Your Reading-Plan Document", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Reads .docx, .doc, .pdf, and .txt completely offline via Android Storage Access Framework. Your original file is never modified.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            picker.launch(
                                arrayOf(
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "application/msword",
                                    "application/pdf",
                                    "text/plain",
                                    "*/*"
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (loading) "Reading Document…" else "Choose Document File")
                    }
                    if (errorMsg != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            preview?.let { pv ->
                item {
                    ParchmentCard {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(pv.sourceFileName, style = MaterialTheme.typography.titleMedium)
                                Text(pv.sourceFormat.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill("${pv.assignments.size} Readings", SageContainer, ForestGreen)
                        }
                        if (pv.headerNotes.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text(pv.headerNotes.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = planName,
                            onValueChange = { planName = it },
                            label = { Text("Plan Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill("${pv.completedCount} Done", SageContainer, ForestGreen)
                            StatusPill("${pv.pendingCount} Pending", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                            if (pv.uncertainCount > 0) {
                                StatusPill("${pv.uncertainCount} Uncertain", GoldContainer, AntiqueGold)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Preview Progress: OT ${pv.uniqueCompletedOtCount}/929 • NT ${pv.uniqueCompletedNtCount}/260 • Next Pending: ${pv.nextPendingReadingNumber?.let { "Reading $it" } ?: "None"}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Warnings & Uncertain Status Banner
                if (pv.warnings.isNotEmpty()) {
                    item {
                        ParchmentCard(
                            containerColor = GoldContainer.copy(alpha = 0.5f),
                            borderColor = AntiqueGold
                        ) {
                            Text("Review Notices", style = MaterialTheme.typography.titleSmall, color = AntiqueGold)
                            Spacer(Modifier.height(4.dp))
                            pv.warnings.forEach { w ->
                                Text("• $w", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                // Scenario D Diff Preview (when updating an existing plan)
                pv.planDiff?.let { diff ->
                    item {
                        ParchmentCard(borderColor = StatusAdditionalBlue) {
                            Text("Compare With Existing Plan (${diff.existingPlanName} v${diff.existingVersionNumber})", style = MaterialTheme.typography.titleSmall, color = StatusAdditionalBlue)
                            Spacer(Modifier.height(6.dp))
                            Text("• Newly completed in document: ${diff.newlyCompletedReadingNumbers.size}", style = MaterialTheme.typography.bodySmall)
                            Text("• Already completed in app: ${diff.alreadyCompletedReadingNumbers.size}", style = MaterialTheme.typography.bodySmall)
                            Text("• Newly added readings: ${diff.newlyAddedReadingNumbers.size}", style = MaterialTheme.typography.bodySmall)
                            if (diff.conflictingReadingNumbers.isNotEmpty()) {
                                Text(
                                    "• Conflicts (done in app, unmarked in doc): ${diff.conflictingReadingNumbers.take(10).joinToString(", ")}${if (diff.conflictingReadingNumbers.size > 10) "…" else ""}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = updateExistingPlan, onCheckedChange = { updateExistingPlan = it })
                                Text("Save as new version of '${diff.existingPlanName}' (keeps notes & dates)", style = MaterialTheme.typography.bodySmall)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = preserveExistingProgress, onCheckedChange = { preserveExistingProgress = it })
                                Text("Preserve previously completed readings unmarked in this file", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                // Setup Option: "I have completed readings up to:"
                item {
                    ParchmentCard {
                        Text("I have completed readings up to:", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "For example, enter 15 to mark Readings 1–15 completed and make Reading 16 next. You can also toggle individual readings below for non-sequential progress.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = cutoffText,
                                onValueChange = { cutoffText = it.filter(Char::isDigit) },
                                label = { Text("Reading #") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val num = cutoffText.toIntOrNull() ?: 0
                                    preview = pv.withCompletedCutoff(num)
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Apply")
                            }
                            OutlinedButton(
                                onClick = { preview = pv.withCompletedCutoff(0); cutoffText = "0" },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Clear")
                            }
                        }
                        if (pv.hasDatesOnEntries) {
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = recordDatedHistory, onCheckedChange = { recordDatedHistory = it })
                                Text(
                                    "Also record dated completed readings into History & Consistency Calendar",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Verified Schedule Preview", style = MaterialTheme.typography.titleMedium)
                        if (pv.uncertainCount > 0) {
                            FilterChip(
                                selected = showOnlyUncertain,
                                onClick = { showOnlyUncertain = !showOnlyUncertain },
                                label = { Text("Uncertain (${pv.uncertainCount})") }
                            )
                        }
                    }
                }

                val listToShow = if (showOnlyUncertain) {
                    pv.assignments.filter { it.detectedStatus == DetectedCompletionStatus.UNCERTAIN }
                } else {
                    pv.assignments.take(250)
                }

                items(listToShow, key = { it.readingNumber }) { item ->
                    ParchmentCard(
                        borderColor = if (item.detectedStatus == DetectedCompletionStatus.UNCERTAIN) AntiqueGold else MaterialTheme.colorScheme.outline
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = item.confirmedCompleted,
                                onCheckedChange = { checked ->
                                    preview = pv.withAssignmentToggle(item.readingNumber, checked)
                                }
                            )
                            Column(Modifier.weight(1f)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        buildString {
                                            append("Reading ${item.readingNumber}")
                                            if (!item.dateLabel.isNullOrBlank()) append(" • ${item.dateLabel}")
                                        },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    val badge = when (item.detectedStatus) {
                                        DetectedCompletionStatus.COMPLETED -> Triple("Detected Done", SageContainer, ForestGreen)
                                        DetectedCompletionStatus.UNCERTAIN -> Triple("Confirm?", GoldContainer, AntiqueGold)
                                        DetectedCompletionStatus.PENDING -> Triple("Unmarked", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    StatusPill(badge.first, badge.second, badge.third)
                                }
                                Text(item.displayReferences.ifBlank { item.rawSourceText.take(80) }, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "${item.chapterCount} chapter(s)" + (item.detectedIndicator?.let { " • signal: $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (item.parseIssues.isNotEmpty()) {
                                    item.parseIssues.forEach { iss ->
                                        Text("⚠ ${iss.message}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                saving = true
                                try {
                                    onSavePlan(
                                        pv,
                                        ImportSaveOptions(
                                            planName = planName.ifBlank { pv.suggestedPlanName },
                                            updateExistingPlanId = if (updateExistingPlan) pv.planDiff?.existingPlanId else null,
                                            recordDatedEntriesInHistory = recordDatedHistory,
                                            preserveUnmarkedExistingProgress = preserveExistingProgress,
                                            replaceExistingConflicts = !preserveExistingProgress
                                        )
                                    )
                                    onBack()
                                } catch (e: Exception) {
                                    errorMsg = "Failed to save plan: ${e.message}"
                                } finally {
                                    saving = false
                                }
                            }
                        },
                        enabled = !saving && pv.assignments.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)
                    ) {
                        Icon(Icons.Outlined.Save, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (saving) "Saving Verified Plan…" else "Confirm & Save Reading Plan")
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

private fun queryFileName(context: android.content.Context, uri: Uri): String? {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) {
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) return c.getString(idx)
        }
    }
    return uri.lastPathSegment
}
