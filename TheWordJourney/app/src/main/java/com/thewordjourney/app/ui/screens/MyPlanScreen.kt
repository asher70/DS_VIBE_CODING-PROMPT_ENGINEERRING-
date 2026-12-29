package com.thewordjourney.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thewordjourney.app.data.db.ReadingNote
import com.thewordjourney.app.data.db.ReadingPlan
import com.thewordjourney.app.data.db.ReadingPlanVersion
import com.thewordjourney.app.data.parser.ParseResult
import com.thewordjourney.app.data.repository.AssignmentCompletionState
import com.thewordjourney.app.data.repository.AssignmentWithProgress
import com.thewordjourney.app.data.repository.ProgressSnapshot
import com.thewordjourney.app.ui.components.EmptyStateCard
import com.thewordjourney.app.ui.components.ParchmentCard
import com.thewordjourney.app.ui.components.StatusPill
import com.thewordjourney.app.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun MyPlanScreen(
    allPlans: List<ReadingPlan>,
    activePlan: ReadingPlan?,
    versions: List<ReadingPlanVersion>,
    assignments: List<AssignmentWithProgress>,
    notes: List<ReadingNote>,
    progress: ProgressSnapshot,
    onSelectPlan: (String) -> Unit,
    onSwitchVersion: (String, String) -> Unit,
    onOpenImport: () -> Unit,
    onReadAssignment: (AssignmentWithProgress) -> Unit,
    onMarkAssignmentComplete: (AssignmentWithProgress) -> Unit,
    onEditAssignmentRefs: suspend (String, String) -> ParseResult,
    onSaveAssignmentNote: (String, String, String) -> Unit,
    onCreateNtPlan: () -> Unit
) {
    var filter by remember { mutableStateOf("ALL") } // ALL, COMPLETED, PENDING, PARTIAL
    var search by remember { mutableStateOf("") }
    var showVersionsDialog by remember { mutableStateOf(false) }
    var showPlanSwitcher by remember { mutableStateOf(false) }
    var editingAssignment by remember { mutableStateOf<AssignmentWithProgress?>(null) }
    var editRefsInput by remember { mutableStateOf("") }
    var editRefsError by remember { mutableStateOf<String?>(null) }
    var noteAssignment by remember { mutableStateOf<AssignmentWithProgress?>(null) }
    var noteDraft by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    val filtered = remember(assignments, filter, search) {
        assignments.filter { awp ->
            val matchFilter = when (filter) {
                "COMPLETED" -> awp.state == AssignmentCompletionState.COMPLETED
                "PENDING" -> awp.state == AssignmentCompletionState.PENDING
                "PARTIAL" -> awp.state == AssignmentCompletionState.PARTIAL
                else -> true
            }
            val q = search.trim().lowercase()
            val matchSearch = q.isEmpty() ||
                awp.assignment.displayReferences.lowercase().contains(q) ||
                awp.assignment.readingNumber.toString() == q ||
                (awp.assignment.dateLabel?.lowercase()?.contains(q) == true)
            matchFilter && matchSearch
        }
    }

    val completedCount = assignments.count { it.state == AssignmentCompletionState.COMPLETED }
    val nextPending = assignments.firstOrNull { it.state != AssignmentCompletionState.COMPLETED }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("My Plan", style = MaterialTheme.typography.headlineMedium)
                Text(
                    activePlan?.let { "${it.name} • $completedCount/${assignments.size} complete" } ?: "No reading plan imported yet",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row {
                if (versions.size > 1 || allPlans.size > 1) {
                    IconButton(onClick = { showVersionsDialog = true }) {
                        Icon(Icons.Outlined.History, "Plan Versions")
                    }
                }
                IconButton(onClick = onOpenImport) {
                    Icon(Icons.Outlined.UploadFile, "Import Reading Plan", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        if (activePlan == null || assignments.isEmpty()) {
            Spacer(Modifier.height(24.dp))
            EmptyStateCard(
                icon = Icons.Outlined.Description,
                title = "Import Your Reading Plan",
                body = "Load a .docx, .doc, .pdf, or .txt reading schedule. The exact sequence is always preserved without marking skipped chapters complete.",
                primaryLabel = "Import Reading Plan",
                onPrimaryClick = onOpenImport,
                secondaryLabel = if (progress.otCompleted >= 929) "Start New Testament Plan" else null,
                onSecondaryClick = if (progress.otCompleted >= 929) onCreateNtPlan else null
            )
            return@Column
        }

        Spacer(Modifier.height(8.dp))

        // Catch-up summary & plan switcher
        ParchmentCard(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        nextPending?.let { "Next Up: Reading ${it.assignment.readingNumber}" } ?: "All Scheduled Readings Complete",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        nextPending?.assignment?.displayReferences ?: "Great consistency — consider a New Testament plan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
                if (allPlans.size > 1) {
                    TextButton(onClick = { showPlanSwitcher = true }) { Text("Switch") }
                } else {
                    TextButton(onClick = onOpenImport) { Text("Update Doc") }
                }
            }
        }

        if (progress.otCompleted >= 929) {
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "OT Complete (929/929)! Ready for a New Testament plan?",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onCreateNtPlan) { Text("Setup NT Plan") }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search by book, chapter, or reading #") },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            trailingIcon = {
                if (search.isNotBlank()) IconButton(onClick = { search = "" }) { Icon(Icons.Outlined.Close, null) }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "ALL" to "All (${assignments.size})",
                "COMPLETED" to "Completed ($completedCount)",
                "PENDING" to "Pending (${assignments.count { it.state == AssignmentCompletionState.PENDING }})",
                "PARTIAL" to "Partial (${assignments.count { it.state == AssignmentCompletionState.PARTIAL }})"
            ).forEach { (key, label) ->
                FilterChip(
                    selected = filter == key,
                    onClick = { filter = key },
                    label = { Text(label) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.assignment.id }) { awp ->
                val a = awp.assignment
                val (pillLabel, pillBg, pillFg) = when (awp.state) {
                    AssignmentCompletionState.COMPLETED -> Triple("Completed", SageContainer, ForestGreen)
                    AssignmentCompletionState.PARTIAL -> Triple("Partial ${awp.completedChapters}/${awp.totalChapters}", GoldContainer, AntiqueGold)
                    AssignmentCompletionState.PENDING -> Triple(
                        if (awp.assignment.readingNumber == nextPending?.assignment?.readingNumber) "Next Up" else "Pending",
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val linkedNotes = notes.filter { it.assignmentId == a.id }
                ParchmentCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                buildString {
                                    append("Reading ${a.readingNumber}")
                                    if (!a.dateLabel.isNullOrBlank()) append("  •  ${a.dateLabel}")
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        StatusPill(pillLabel, pillBg, pillFg)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        a.displayReferences,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        buildString {
                            append("${awp.totalChapters} chapter${if (awp.totalChapters == 1) "" else "s"}")
                            if (!a.completedDate.isNullOrBlank()) append(" • Completed ${a.completedDate}")
                            if (a.isManuallyEdited) append(" • Edited")
                            if (!a.milestoneNote.isNullOrBlank()) append(" • ★ ${a.milestoneNote}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (linkedNotes.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Notes: ${linkedNotes.joinToString(" | ") { it.content.take(60) }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { onReadAssignment(awp) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.MenuBook, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Read")
                        }
                        if (awp.state != AssignmentCompletionState.COMPLETED) {
                            TextButton(onClick = { onMarkAssignmentComplete(awp) }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                                Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Complete")
                            }
                        }
                        TextButton(
                            onClick = {
                                noteAssignment = awp
                                noteDraft = linkedNotes.firstOrNull()?.content.orEmpty()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("Note")
                        }
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = {
                            editingAssignment = awp
                            editRefsInput = a.displayReferences
                            editRefsError = null
                        }) {
                            Icon(Icons.Outlined.Edit, "Correct reading references", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }

    // Manual Assignment Reference Edit Dialog
    editingAssignment?.let { awp ->
        AlertDialog(
            onDismissRequest = { editingAssignment = null },
            title = { Text("Edit Reading ${awp.assignment.readingNumber}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Original document file is never modified. Corrections are logged in the audit trail.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = editRefsInput,
                        onValueChange = { editRefsInput = it; editRefsError = null },
                        label = { Text("Bible References") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    if (editRefsError != null) {
                        Text(editRefsError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val res = onEditAssignmentRefs(awp.assignment.id, editRefsInput)
                        if (res.isSuccess) editingAssignment = null
                        else editRefsError = res.issues.joinToString("\n") { it.message }.ifBlank { "Invalid reference" }
                    }
                }) { Text("Save Correction") }
            },
            dismissButton = { TextButton(onClick = { editingAssignment = null }) { Text("Cancel") } }
        )
    }

    // Assignment Note Dialog
    noteAssignment?.let { awp ->
        AlertDialog(
            onDismissRequest = { noteAssignment = null },
            title = { Text("Note — Reading ${awp.assignment.readingNumber}") },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    label = { Text("Reflection or reading note") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (noteDraft.isNotBlank()) {
                        onSaveAssignmentNote(awp.assignment.id, "Reading ${awp.assignment.readingNumber} — ${awp.assignment.displayReferences.take(40)}", noteDraft)
                    }
                    noteAssignment = null
                }) { Text("Save Note") }
            },
            dismissButton = { TextButton(onClick = { noteAssignment = null }) { Text("Cancel") } }
        )
    }

    // Version History Dialog (switch back to earlier imported version without losing history!)
    if (showVersionsDialog) {
        AlertDialog(
            onDismissRequest = { showVersionsDialog = false },
            title = { Text("Plan Version History") },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(versions, key = { it.id }) { v ->
                        ParchmentCard(
                            onClick = {
                                onSwitchVersion(v.planId, v.id)
                                showVersionsDialog = false
                            },
                            borderColor = if (v.isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Version ${v.versionNumber}", style = MaterialTheme.typography.titleSmall)
                                if (v.isCurrent) StatusPill("Active", SageContainer, ForestGreen)
                            }
                            Text(v.sourceFileName, style = MaterialTheme.typography.bodySmall)
                            Text("${v.assignmentCount} readings • ${v.summaryNote}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showVersionsDialog = false }) { Text("Close") } }
        )
    }

    if (showPlanSwitcher) {
        AlertDialog(
            onDismissRequest = { showPlanSwitcher = false },
            title = { Text("Switch Reading Plan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    allPlans.forEach { p ->
                        ParchmentCard(onClick = { onSelectPlan(p.id); showPlanSwitcher = false }) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall)
                                if (p.isActive) StatusPill("Active", SageContainer, ForestGreen)
                            }
                            Text("Source: ${p.sourceFileName}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPlanSwitcher = false }) { Text("Close") } }
        )
    }
}
