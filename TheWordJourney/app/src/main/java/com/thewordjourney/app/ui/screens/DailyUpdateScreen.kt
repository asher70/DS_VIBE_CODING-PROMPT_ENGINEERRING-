package com.thewordjourney.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thewordjourney.app.data.model.BibleCanon
import com.thewordjourney.app.data.repository.DailyUpdatePreview
import com.thewordjourney.app.ui.components.ParchmentCard
import com.thewordjourney.app.ui.components.StatusPill
import com.thewordjourney.app.ui.theme.*
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun DailyUpdateScreen(
    prefillInput: String,
    onPreview: suspend (String) -> DailyUpdatePreview,
    onCommit: suspend (DailyUpdatePreview, LocalDate, Int?, String?) -> Unit,
    onBack: () -> Unit
) {
    var input by remember { mutableStateOf(prefillInput) }
    var dateText by remember { mutableStateOf(LocalDate.now().toString()) }
    var durationText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<DailyUpdatePreview?>(null) }
    var saving by remember { mutableStateOf(false) }
    var dateError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(prefillInput) {
        if (prefillInput.isNotBlank()) {
            preview = onPreview(prefillInput)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Update Today's Reading") },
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
                    Text("What did you read?", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Supports ranges (Jeremiah 35-37), lists (Jeremiah 45,46,47), multiple books (Jeremiah 35-37; Isaiah 1-3), newlines, and partial verses (Jeremiah 35:1-19).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it; preview = null },
                        placeholder = { Text("Jeremiah 35-37\nJeremiah 45-47") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = dateText,
                            onValueChange = { dateText = it; dateError = null },
                            label = { Text("Date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                        OutlinedTextField(
                            value = durationText,
                            onValueChange = { durationText = it.filter(Char::isDigit) },
                            label = { Text("Minutes") },
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    if (dateError != null) {
                        Text(dateError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Reflection or session note (optional)") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            scope.launch { preview = onPreview(input) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.FactCheck, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Parse & Preview References")
                    }
                }
            }

            preview?.let { pv ->
                if (pv.parseResult.issues.isNotEmpty()) {
                    item {
                        ParchmentCard(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                            borderColor = MaterialTheme.colorScheme.error
                        ) {
                            Text("Please Correct Invalid or Ambiguous References", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(6.dp))
                            pv.parseResult.issues.forEach { iss ->
                                Text("• ${iss.message}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }

                if (pv.parseResult.references.isNotEmpty()) {
                    item {
                        ParchmentCard {
                            Text("Parsed Reading Preview", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(pv.parseResult.compactSummary(), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.height(10.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill("+${pv.newChapterIds.size} New", SageContainer, ForestGreen)
                                StatusPill("${pv.alreadyCompletedChapterIds.size} Already Done", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                                if (pv.partialReferences.isNotEmpty()) {
                                    StatusPill("${pv.partialReferences.size} Partial", GoldContainer, AntiqueGold)
                                }
                            }
                            Spacer(Modifier.height(10.dp))

                            if (pv.newChapterIds.isNotEmpty()) {
                                Text("New chapters to mark completed:", style = MaterialTheme.typography.labelLarge, color = StatusPlannedGreen)
                                Text(formatCanonicalIds(pv.newChapterIds), style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(6.dp))
                            }
                            if (pv.alreadyCompletedChapterIds.isNotEmpty()) {
                                Text("Already completed (logged as re-read, NOT double-counted):", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatCanonicalIds(pv.alreadyCompletedChapterIds), style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(6.dp))
                            }
                            if (pv.partialReferences.isNotEmpty()) {
                                Text("Partial verse reading (will NOT mark full chapter complete):", style = MaterialTheme.typography.labelLarge, color = AntiqueGold)
                                pv.partialReferences.forEach { p ->
                                    Text("• ${p.formatDisplay()}", style = MaterialTheme.typography.bodySmall)
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                            if (pv.newlyCompletedAssignments.isNotEmpty()) {
                                Text("Planned reading(s) now completed:", style = MaterialTheme.typography.labelLarge, color = ForestGreen)
                                pv.newlyCompletedAssignments.forEach { awp ->
                                    Text("• Reading ${awp.assignment.readingNumber}: ${awp.assignment.displayReferences}", style = MaterialTheme.typography.bodySmall)
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                            if (pv.isAdditionalReading) {
                                Text(
                                    "Extra reading outside the active plan counts toward Bible Completion without modifying your schedule.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusAdditionalBlue
                                )
                            }

                            Spacer(Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    val parsedDate = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
                                    if (parsedDate == null) {
                                        dateError = "Use YYYY-MM-DD format."
                                        return@Button
                                    }
                                    scope.launch {
                                        saving = true
                                        onCommit(pv, parsedDate, durationText.toIntOrNull(), notesText.ifBlank { null })
                                        saving = false
                                        onBack()
                                    }
                                },
                                enabled = !saving && pv.parseResult.issues.isEmpty(),
                                modifier = Modifier.fillMaxWidth().height(50.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)
                            ) {
                                Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (saving) "Saving…" else "Confirm & Save Reading Session")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatCanonicalIds(ids: List<String>): String {
    val grouped = linkedMapOf<Int, MutableList<Int>>()
    for (id in ids) {
        val code = id.substringBefore('-')
        val ch = id.substringAfter('-').toIntOrNull() ?: continue
        val book = BibleCanon.findByCode(code) ?: continue
        grouped.getOrPut(book.id) { mutableListOf() }.add(ch)
    }
    return grouped.entries.joinToString("; ") { (bid, chs) ->
        BibleCanon.formatChapterListCompact(BibleCanon.getById(bid).name, chs)
    }
}
