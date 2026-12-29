package com.thewordjourney.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.*
import com.thewordjourney.app.audio.rememberKjvTtsController
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thewordjourney.app.data.analytics.ConsistencyStats
import com.thewordjourney.app.data.db.BookProgressRow
import com.thewordjourney.app.data.db.ReadingPlan
import com.thewordjourney.app.data.db.UserSettings
import com.thewordjourney.app.data.model.BibleCanon
import com.thewordjourney.app.data.repository.AssignmentCompletionState
import com.thewordjourney.app.data.repository.AssignmentWithProgress
import com.thewordjourney.app.data.repository.ProgressSnapshot
import com.thewordjourney.app.data.repository.VerseOfDay
import com.thewordjourney.app.ui.components.*
import com.thewordjourney.app.ui.theme.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    activePlan: ReadingPlan?,
    assignments: List<AssignmentWithProgress>,
    progress: ProgressSnapshot,
    consistency: ConsistencyStats,
    bookProgress: List<BookProgressRow>,
    settings: UserSettings,
    verseOfDay: VerseOfDay?,
    onReadAssignment: (AssignmentWithProgress) -> Unit,
    onMarkAssignmentComplete: (AssignmentWithProgress) -> Unit,
    onUpdateTodayClick: (String) -> Unit,
    onOpenImport: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenPlan: () -> Unit,
    onOpenVerseInReader: (Int, Int) -> Unit
) {
    val today = remember { LocalDate.now() }
    val votdTts = rememberKjvTtsController()
    val votdTtsState = votdTts.uiState
    val greeting = remember {
        when (LocalTime.now().hour) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val dateLine = remember(today) {
        today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault()))
    }

    val nextAssignment = assignments.firstOrNull { it.state != AssignmentCompletionState.COMPLETED }
    val followingAssignment = assignments.filter { it.state != AssignmentCompletionState.COMPLETED }.getOrNull(1)
    val lastCompleted = assignments.lastOrNull { it.state == AssignmentCompletionState.COMPLETED }
    val pendingCount = assignments.count { it.state != AssignmentCompletionState.COMPLETED }
    val recentlyCompletedBooks = remember(bookProgress) {
        bookProgress.filter { it.completedChapters == it.chapterCount && it.chapterCount > 0 }.takeLast(4).reversed()
    }
    val backupDue = remember(settings, progress) {
        progress.bibleCompleted > 0 && (settings.lastBackupAtEpochMs == null ||
            (System.currentTimeMillis() - settings.lastBackupAtEpochMs) >= settings.backupReminderDays * 86_400_000L)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand Header + Quick Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                WordJourneyBrandTitle()
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onOpenImport) {
                        Icon(
                            imageVector = Icons.Outlined.FileOpen,
                            contentDescription = "Import Reading Plan",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onOpenBackup) {
                        Icon(
                            imageVector = Icons.Outlined.Save,
                            contentDescription = "Backup and Restore",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "$greeting — may your reading be steady and unhurried.",
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 18.sp),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = dateLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Local Backup Reminder Banner (when due)
        if (backupDue) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenBackup() }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Shield, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Local Backup Recommended",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Save an encrypted or standard ZIP backup to protect your history.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        TextButton(onClick = onOpenBackup) {
                            Text("Backup", color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }
            }
        }

        // Primary Hero Card: Today's Reading OR Clean First-Run Import Card
        item {
            if (activePlan == null || assignments.isEmpty()) {
                SanctuaryHeroCard {
                    StatusPill(
                        text = "OFFLINE • PRIVATE • PORTABLE",
                        backgroundColor = CandleGold.copy(alpha = 0.22f),
                        contentColor = CandleGold
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Begin Your Reading Journey",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFFBF8F1)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Import your Word reading-plan document (.docx, .doc, .pdf, or .txt) to reconstruct your exact progress, or restore a previous ZIP backup on a new phone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFD9E3DC)
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onOpenImport,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CandleGold,
                                contentColor = Color(0xFF1F180A)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.UploadFile, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import Plan")
                        }
                        OutlinedButton(
                            onClick = onOpenBackup,
                            border = BorderStroke(1.dp, Color(0xFF9EC0AB)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFBF8F1)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Restore, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore Backup")
                        }
                    }
                }
            } else if (nextAssignment != null) {
                SanctuaryHeroCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = "READING ${nextAssignment.assignment.readingNumber}",
                            backgroundColor = CandleGold.copy(alpha = 0.25f),
                            contentColor = CandleGold
                        )
                        if (nextAssignment.assignment.dateLabel != null) {
                            Text(
                                text = nextAssignment.assignment.dateLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFC9D8CE)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = nextAssignment.assignment.displayReferences,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFFBF8F1),
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${nextAssignment.completedChapters} of ${nextAssignment.totalChapters} chapters completed • ${activePlan.name}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFD0DDD4)
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onReadAssignment(nextAssignment) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CandleGold,
                                contentColor = Color(0xFF1E1708)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.MenuBook, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Read Now", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onMarkAssignmentComplete(nextAssignment) },
                            border = BorderStroke(1.dp, Color(0xFF9AC2AA)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFBF8F1)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.CheckCircle, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Mark Done", maxLines = 1)
                        }
                    }
                }
            } else {
                SanctuaryHeroCard {
                    StatusPill(
                        text = "PLAN COMPLETE",
                        backgroundColor = CandleGold.copy(alpha = 0.28f),
                        contentColor = CandleGold
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Well Done — All ${assignments.size} Readings Completed",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFFBF8F1)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Your schedule '${activePlan.name}' is complete. Import a new version, start a New Testament plan, or log additional reading anytime.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFD9E3DC)
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onOpenImport,
                        colors = ButtonDefaults.buttonColors(containerColor = CandleGold, contentColor = Color(0xFF1E1708)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Import Updated Plan")
                    }
                }
            }
        }

        // Prominent Primary Daily Workflow CTA: UPDATE TODAY'S READING
        item {
            Button(
                onClick = { onUpdateTodayClick(nextAssignment?.assignment?.displayReferences.orEmpty()) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Icon(Icons.Outlined.EditNote, null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "UPDATE TODAY'S READING",
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.0.sp)
                )
            }
        }

        // Catch-up Mode Banner (never skips or resets schedule!)
        if (pendingCount > 1 && activePlan != null && nextAssignment != null) {
            item {
                ParchmentCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Original Sequence Preserved",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = buildString {
                                    if (lastCompleted != null) append("Last completed: Reading ${lastCompleted.assignment.readingNumber} • ")
                                    append("Next: Reading ${nextAssignment.assignment.readingNumber} • $pendingCount pending")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        TextButton(onClick = { onReadAssignment(nextAssignment) }) {
                            Text("Resume Plan")
                        }
                    }
                }
            }
        }

        // Progress Overview: 3 Circular Progress Cards (OT 929, NT 260, Entire Bible 1,189)
        item {
            SectionHeader(
                title = "Bible Completion",
                subtitle = "Exact unique chapter counts — never double-counted",
                actionLabel = "All 66 Books",
                onAction = onOpenProgress
            )
            Spacer(Modifier.height(10.dp))
            ParchmentCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    CircularProgressGauge(
                        progress = progress.otPercent / 100f,
                        label = "OLD TESTAMENT",
                        valueText = "${progress.otCompleted} / ${progress.otTotal}",
                        subText = "${progress.otRemaining} left",
                        accentColor = StatusPlannedGreen,
                        modifier = Modifier.weight(1f)
                    )
                    CircularProgressGauge(
                        progress = progress.ntPercent / 100f,
                        label = "NEW TESTAMENT",
                        valueText = "${progress.ntCompleted} / ${progress.ntTotal}",
                        subText = "${progress.ntRemaining} left",
                        accentColor = StatusAdditionalBlue,
                        modifier = Modifier.weight(1f)
                    )
                    CircularProgressGauge(
                        progress = progress.biblePercent / 100f,
                        label = "ENTIRE BIBLE",
                        valueText = "${progress.bibleCompleted} / ${progress.bibleTotal}",
                        subText = "${progress.bibleRemaining} left",
                        accentColor = AntiqueGold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Consistency Summary Card
        item {
            SectionHeader(
                title = "My Reading Consistency",
                subtitle = "Flexible ${consistency.weeklyGoalDays}-day weekly rhythm",
                actionLabel = "Calendar",
                onAction = onOpenHistory
            )
            Spacer(Modifier.height(10.dp))
            ParchmentCard(onClick = onOpenHistory) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MiniStatBlock("Current Streak", "${consistency.currentStreakDays}d", Icons.Outlined.LocalFireDepartment)
                    MiniStatBlock("Weekly Goal", "${consistency.readingDaysThisWeek}/${consistency.weeklyGoalDays}", Icons.Outlined.TrackChanges)
                    MiniStatBlock("This Month", "${consistency.readingDaysThisMonth}d", Icons.Outlined.CalendarMonth)
                    MiniStatBlock("Weekly %", "${consistency.weeklyConsistencyPercent.toInt()}%", Icons.Outlined.Insights)
                }
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { (consistency.weeklyConsistencyPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp),
                    color = StatusPlannedGreen,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        }

        // Today's KJV Verse Card (never fabricated)
        if (verseOfDay != null) {
            item {
                ParchmentCard(
                    onClick = {
                        votdTts.stop()
                        onOpenVerseInReader(verseOfDay.bookId, verseOfDay.chapterNumber)
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (verseOfDay.fromTodaysReading) "TODAY'S KJV VERSE • FROM YOUR READING" else "TODAY'S KJV VERSE",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.0.sp),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Outlined.AutoStories, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "“${verseOfDay.text}”",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = FontFamily.Serif,
                            fontStyle = FontStyle.Italic,
                            fontSize = 16.sp,
                            lineHeight = 24.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "— ${verseOfDay.bookName} ${verseOfDay.chapterNumber}:${verseOfDay.verseNumber} (KJV)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        val isPlayingVotd = votdTtsState.isBarVisible
                        TextButton(
                            onClick = {
                                if (isPlayingVotd) {
                                    votdTts.stop()
                                } else {
                                    votdTts.speakTextSnippet(
                                        bookId = verseOfDay.bookId,
                                        chapterNumber = verseOfDay.chapterNumber,
                                        verseNumber = verseOfDay.verseNumber,
                                        text = verseOfDay.text
                                    )
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlayingVotd) Icons.Outlined.StopCircle else Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = if (isPlayingVotd) "Stop Reading Verse" else "Read Verse Aloud",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                if (isPlayingVotd) "Stop" else "Listen",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (votdTtsState.errorMessage != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            votdTtsState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Secondary Snapshot Row: Next Reading, Total Chapters Read, OT Remaining
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ParchmentCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenPlan
                ) {
                    Text("NEXT READING", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = followingAssignment?.let { "Reading ${it.assignment.readingNumber}" } ?: "—",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = followingAssignment?.assignment?.displayReferences ?: "None queued",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ParchmentCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenProgress
                ) {
                    Text("CHAPTERS SUMMARY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${progress.bibleCompleted} read",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${progress.otRemaining} OT chapters left",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Recently Completed Books
        if (recentlyCompletedBooks.isNotEmpty()) {
            item {
                ParchmentCard {
                    Text(
                        text = "Recently Completed Books",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        recentlyCompletedBooks.take(3).forEach { b ->
                            StatusPill(
                                text = "${b.name} (${b.chapterCount})",
                                backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        // Continue Reading footer action
        item {
            OutlinedButton(
                onClick = {
                    if (nextAssignment != null) onReadAssignment(nextAssignment)
                    else {
                        val nextBook = bookProgress.firstOrNull { it.completedChapters < it.chapterCount }
                        onOpenVerseInReader(nextBook?.id ?: 1, (nextBook?.completedChapters ?: 0) + 1)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.PlayArrow, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (nextAssignment != null) "Continue Reading ${nextAssignment.assignment.displayReferences.take(36)}"
                    else "Continue Reading KJV Bible"
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun MiniStatBlock(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
