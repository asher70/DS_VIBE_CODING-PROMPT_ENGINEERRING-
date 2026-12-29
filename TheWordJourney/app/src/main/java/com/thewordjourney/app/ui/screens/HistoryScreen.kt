package com.thewordjourney.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thewordjourney.app.data.analytics.ConsistencyStats
import com.thewordjourney.app.data.db.AuditLog
import com.thewordjourney.app.data.db.DailyConsistency
import com.thewordjourney.app.data.db.ReadingSession
import com.thewordjourney.app.data.repository.ProgressSnapshot
import com.thewordjourney.app.ui.components.ParchmentCard
import com.thewordjourney.app.ui.components.StatusPill
import com.thewordjourney.app.ui.theme.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
fun HistoryScreen(
    sessions: List<ReadingSession>,
    consistencyRecords: List<DailyConsistency>,
    consistencyStats: ConsistencyStats,
    progress: ProgressSnapshot,
    auditLogs: List<AuditLog>,
    onEditSession: (String, LocalDate, Int?, String?) -> Unit,
    onDeleteSession: (String, Boolean) -> Unit
) {
    var viewMode by remember { mutableIntStateOf(0) } // 0=Calendar, 1=Weekly, 2=Monthly
    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var showAuditLogs by remember { mutableStateOf(false) }
    var editingSession by remember { mutableStateOf<ReadingSession?>(null) }
    var editDateText by remember { mutableStateOf("") }
    var editDurationText by remember { mutableStateOf("") }
    var editNotesText by remember { mutableStateOf("") }
    var deletingSession by remember { mutableStateOf<ReadingSession?>(null) }
    var revertChaptersOnDelete by remember { mutableStateOf(false) }

    val consistencyByDate = remember(consistencyRecords) {
        consistencyRecords.associateBy { it.date }
    }
    val firstEverDate = remember(consistencyRecords) {
        consistencyRecords.filter { it.hasReading }
            .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
            .minOrNull()
    }
    val sessionsForSelected = remember(sessions, selectedDate) {
        sessions.filter { it.sessionDate == selectedDate.toString() }
    }
    val today = remember { LocalDate.now() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("History & Consistency", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Streaks, habit heatmap, and reading logs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { showAuditLogs = true }) {
                Icon(Icons.AutoMirrored.Outlined.ReceiptLong, "Audit Log")
            }
        }
        Spacer(Modifier.height(10.dp))

        TabRow(selectedTabIndex = viewMode, containerColor = MaterialTheme.colorScheme.surface) {
            listOf("Calendar", "Weekly", "Stats").forEachIndexed { idx, label ->
                Tab(selected = viewMode == idx, onClick = { viewMode = idx }, text = { Text(label) })
            }
        }
        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (viewMode) {
                0 -> {
                    item {
                        ParchmentCard {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { displayedMonth = displayedMonth.minusMonths(1) }) {
                                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous Month")
                                }
                                Text(
                                    displayedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                IconButton(onClick = { displayedMonth = displayedMonth.plusMonths(1) }) {
                                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next Month")
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(Modifier.fillMaxWidth()) {
                                listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                                    Text(
                                        d,
                                        modifier = Modifier.weight(1f),
                                        textAlign = TextAlign.Center,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            val firstDay = displayedMonth.atDay(1)
                            val leadingBlanks = (firstDay.dayOfWeek.value - 1) // Mon=0..Sun=6
                            val totalCells = leadingBlanks + displayedMonth.lengthOfMonth()
                            val rows = (totalCells + 6) / 7
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                for (r in 0 until rows) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        for (c in 0 until 7) {
                                            val cellIndex = r * 7 + c
                                            val dayNum = cellIndex - leadingBlanks + 1
                                            if (dayNum < 1 || dayNum > displayedMonth.lengthOfMonth()) {
                                                Spacer(Modifier.weight(1f).height(38.dp))
                                            } else {
                                                val date = displayedMonth.atDay(dayNum)
                                                val rec = consistencyByDate[date.toString()]
                                                val dotColor = when {
                                                    rec?.plannedCompleted == true -> StatusPlannedGreen
                                                    rec?.partialOnly == true -> StatusPartialAmber
                                                    rec?.additionalReading == true -> StatusAdditionalBlue
                                                    firstEverDate != null && !date.isBefore(firstEverDate) && date.isBefore(today) -> StatusMissedRed.copy(alpha = 0.72f)
                                                    else -> StatusEmptyGrey
                                                }
                                                val isSelected = date == selectedDate
                                                val textCol = if (dotColor == StatusEmptyGrey) MaterialTheme.colorScheme.onSurface else Color.White
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(38.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(dotColor)
                                                        .clickable { selectedDate = date },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        dayNum.toString(),
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium
                                                        ),
                                                        color = textCol
                                                    )
                                                    if (isSelected) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.BottomCenter)
                                                                .padding(bottom = 3.dp)
                                                                .size(5.dp)
                                                                .background(Color.White, CircleShape)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            // Exact Legend per Phase 4
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                LegendDot("Planned", StatusPlannedGreen)
                                LegendDot("Extra", StatusAdditionalBlue)
                                LegendDot("Partial", StatusPartialAmber)
                                LegendDot("Missed", StatusMissedRed)
                                LegendDot("None", StatusEmptyGrey)
                            }
                        }
                    }

                    item {
                        Text(
                            selectedDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault())),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    if (sessionsForSelected.isEmpty()) {
                        item {
                            ParchmentCard {
                                Text(
                                    "No reading recorded on this date.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        items(sessionsForSelected, key = { it.id }) { s ->
                            SessionCard(
                                session = s,
                                onEdit = {
                                    editingSession = s
                                    editDateText = s.sessionDate
                                    editDurationText = s.durationMinutes?.toString().orEmpty()
                                    editNotesText = s.notes.orEmpty()
                                },
                                onDelete = {
                                    deletingSession = s
                                    revertChaptersOnDelete = false
                                }
                            )
                        }
                    }
                }
                1 -> {
                    val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    item {
                        ParchmentCard {
                            Text("This Week's Rhythm", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${consistencyStats.readingDaysThisWeek} of ${consistencyStats.weeklyGoalDays} target days (${consistencyStats.weeklyConsistencyPercent.toInt()}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                (0..6).forEach { offset ->
                                    val d = weekStart.plusDays(offset.toLong())
                                    val rec = consistencyByDate[d.toString()]
                                    val bg = when {
                                        rec?.plannedCompleted == true -> StatusPlannedGreen
                                        rec?.partialOnly == true -> StatusPartialAmber
                                        rec?.additionalReading == true -> StatusAdditionalBlue
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            modifier = Modifier.size(34.dp).clip(CircleShape).background(bg),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                d.dayOfWeek.name.take(1),
                                                color = if (rec != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                        Spacer(Modifier.height(3.dp))
                                        Text("${rec?.totalChaptersRead ?: 0}ch", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                    items(sessions.take(40), key = { it.id }) { s ->
                        SessionCard(
                            session = s,
                            onEdit = {
                                editingSession = s
                                editDateText = s.sessionDate
                                editDurationText = s.durationMinutes?.toString().orEmpty()
                                editNotesText = s.notes.orEmpty()
                            },
                            onDelete = {
                                deletingSession = s
                                revertChaptersOnDelete = false
                            }
                        )
                    }
                }
                2 -> {
                    item {
                        val fmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
                        ParchmentCard {
                            Text("All 12 Reading Statistics", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(8.dp))
                            StatLine("1. Total unique completed chapters", "${progress.bibleCompleted} / 1,189")
                            StatLine("2. Total reading sessions logged", "${sessions.size}")
                            StatLine("3. Total distinct reading days", "${consistencyStats.totalReadingDays}")
                            StatLine("4. Weekly reading frequency", "${consistencyStats.readingDaysThisWeek} / ${consistencyStats.weeklyGoalDays} days (${consistencyStats.weeklyConsistencyPercent.toInt()}%)")
                            StatLine("5. Monthly reading days (current month)", "${consistencyStats.readingDaysThisMonth} days")
                            StatLine("6. Missed days (since start, this month)", "${consistencyStats.missedDaysInCurrentMonth} days")
                            StatLine("7. Avg unique chapters / reading day", String.format(Locale.US, "%.2f", consistencyStats.averageChaptersPerReadingDay))
                            StatLine("8. Current reading streak", "${consistencyStats.currentStreakDays} day(s)")
                            StatLine("9. Longest reading streak", "${consistencyStats.longestStreakDays} day(s)")
                            StatLine("10. Old Testament progress", "${progress.otCompleted}/929 (${String.format(Locale.US, "%.1f", progress.otPercent)}%)")
                            StatLine("11. New Testament progress", "${progress.ntCompleted}/260 (${String.format(Locale.US, "%.1f", progress.ntPercent)}%)")
                            StatLine("12. Entire Bible progress", "${progress.bibleCompleted}/1,189 (${String.format(Locale.US, "%.1f", progress.biblePercent)}%)")
                            StatLine(
                                "Estimated OT completion",
                                consistencyStats.estimatedOtCompletionDate?.format(fmt) ?: "Need 3+ reading days"
                            )
                            StatLine(
                                "Estimated Bible completion",
                                consistencyStats.estimatedBibleCompletionDate?.format(fmt) ?: "Need 3+ reading days"
                            )
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }
    }

    editingSession?.let { s ->
        AlertDialog(
            onDismissRequest = { editingSession = null },
            title = { Text("Edit Reading Session") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.parsedSummary, style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = editDateText,
                        onValueChange = { editDateText = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editDurationText,
                        onValueChange = { editDurationText = it.filter(Char::isDigit) },
                        label = { Text("Duration (minutes, optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editNotesText,
                        onValueChange = { editNotesText = it },
                        label = { Text("Notes") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val parsedDate = runCatching { LocalDate.parse(editDateText.trim()) }.getOrNull() ?: LocalDate.parse(s.sessionDate)
                    onEditSession(s.id, parsedDate, editDurationText.toIntOrNull(), editNotesText)
                    editingSession = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingSession = null }) { Text("Cancel") } }
        )
    }

    deletingSession?.let { s ->
        AlertDialog(
            onDismissRequest = { deletingSession = null },
            title = { Text("Delete Historical Session?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Remove “${s.parsedSummary}” on ${s.sessionDate}? This correction is saved to the Audit Log.")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = revertChaptersOnDelete, onCheckedChange = { revertChaptersOnDelete = it })
                        Text("Also revert unique chapters only read in this session", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSession(s.id, revertChaptersOnDelete)
                        deletingSession = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deletingSession = null }) { Text("Cancel") } }
        )
    }

    if (showAuditLogs) {
        AlertDialog(
            onDismissRequest = { showAuditLogs = false },
            title = { Text("Correction & Import Audit Log") },
            text = {
                if (auditLogs.isEmpty()) {
                    Text("No audit entries recorded yet.")
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(auditLogs, key = { it.id }) { log ->
                            ParchmentCard {
                                Text(log.action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                                Text(log.details, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAuditLogs = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun SessionCard(
    session: ReadingSession,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    ParchmentCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(session.parsedSummary, style = MaterialTheme.typography.titleSmall)
                Text(
                    buildString {
                        append(session.sessionDate)
                        append(" • +${session.uniqueNewChaptersCount} new")
                        if (session.repeatedChaptersCount > 0) append(", ${session.repeatedChaptersCount} re-read")
                        if (session.partialReferencesCount > 0) append(", ${session.partialReferencesCount} partial")
                        if (session.durationMinutes != null) append(" • ${session.durationMinutes} min")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row {
                IconButton(onClick = onEdit) { Icon(Icons.Outlined.Edit, "Edit session", modifier = Modifier.size(18.dp)) }
                IconButton(onClick = onDelete) { Icon(Icons.Outlined.DeleteOutline, "Delete session", modifier = Modifier.size(18.dp)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (session.isPlannedReading) StatusPill("Planned", SageContainer, ForestGreen)
            if (session.isAdditionalReading) StatusPill("Additional", Color(0xFFDCEBF4), StatusAdditionalBlue)
            if (session.partialReferencesCount > 0) StatusPill("Partial", GoldContainer, AntiqueGold)
        }
        if (!session.notes.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text("Note: ${session.notes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(10.dp).background(color, CircleShape))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
