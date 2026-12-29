package com.thewordjourney.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thewordjourney.app.data.analytics.ConsistencyStats
import com.thewordjourney.app.data.db.BookProgressRow
import com.thewordjourney.app.data.db.ChapterStatusRow
import com.thewordjourney.app.data.repository.ProgressSnapshot
import com.thewordjourney.app.ui.components.CircularProgressGauge
import com.thewordjourney.app.ui.components.ParchmentCard
import com.thewordjourney.app.ui.components.SanctuaryHeroCard
import com.thewordjourney.app.ui.components.StatusPill
import com.thewordjourney.app.ui.theme.*
import kotlinx.coroutines.flow.Flow
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ProgressScreen(
    progress: ProgressSnapshot,
    consistency: ConsistencyStats,
    bookProgress: List<BookProgressRow>,
    observeChaptersForBook: (Int) -> Flow<List<ChapterStatusRow>>,
    onToggleChapterComplete: (String, Boolean) -> Unit,
    onOpenChapterInReader: (Int, Int) -> Unit,
    onCreateNtPlan: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=OT (929), 1=Bible (1,189), 2=NT (260)
    var bookFilter by remember { mutableStateOf("ALL") } // ALL, DONE, READING, UNSTARTED
    var inspectedBook by remember { mutableStateOf<BookProgressRow?>(null) }

    val nextUnfinishedOtBook = remember(bookProgress) {
        bookProgress.firstOrNull { it.testament == "OT" && it.completedChapters < it.chapterCount }
    }
    val booksCompletedCount = bookProgress.count { it.completedChapters == it.chapterCount }
    val booksInProgressCount = bookProgress.count { it.completedChapters in 1 until it.chapterCount || (it.completedChapters == 0 && it.partialChapters > 0) }
    val booksUnstartedCount = bookProgress.count { it.completedChapters == 0 && it.partialChapters == 0 }

    val visibleBooks = remember(bookProgress, selectedTab, bookFilter) {
        val base = when (selectedTab) {
            0 -> bookProgress.filter { it.testament == "OT" }
            2 -> bookProgress.filter { it.testament == "NT" }
            else -> bookProgress
        }
        base.filter { b ->
            when (bookFilter) {
                "DONE" -> b.completedChapters == b.chapterCount
                "READING" -> (b.completedChapters in 1 until b.chapterCount) || (b.completedChapters == 0 && b.partialChapters > 0)
                "UNSTARTED" -> b.completedChapters == 0 && b.partialChapters == 0
                else -> true
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text("Progress", style = MaterialTheme.typography.headlineMedium)
        Text(
            "66 canonical books • 929 OT + 260 NT = 1,189 chapters",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        TabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.surface) {
            listOf("Old Testament", "Entire Bible", "New Testament").forEachIndexed { i, title ->
                Tab(
                    selected = selectedTab == i,
                    onClick = { selectedTab = i },
                    text = { Text(title, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Celebratory Old Testament Complete Screen / Card
            if (progress.otCompleted >= 929 && selectedTab != 2) {
                item {
                    SanctuaryHeroCard {
                        StatusPill("MILESTONE ACHIEVED", CandleGold.copy(alpha = 0.25f), CandleGold)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Old Testament Complete — 929 / 929 Chapters",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color(0xFFFBF8F1)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Every book from Genesis through Malachi is completed. Your original reading plan remains untouched. Would you like to start a separate New Testament plan?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFD9E3DC)
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onCreateNtPlan,
                            colors = ButtonDefaults.buttonColors(containerColor = CandleGold, contentColor = Color(0xFF1F180A)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Create New Testament Plan")
                        }
                    }
                }
            }

            // Summary Header Gauge Card
            item {
                ParchmentCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressGauge(
                            progress = progress.otPercent / 100f,
                            label = "OT (39 BOOKS)",
                            valueText = "${progress.otCompleted}/929",
                            subText = "${progress.otRemaining} left",
                            accentColor = StatusPlannedGreen,
                            size = 78.dp
                        )
                        CircularProgressGauge(
                            progress = progress.ntPercent / 100f,
                            label = "NT (27 BOOKS)",
                            valueText = "${progress.ntCompleted}/260",
                            subText = "${progress.ntRemaining} left",
                            accentColor = StatusAdditionalBlue,
                            size = 78.dp
                        )
                        CircularProgressGauge(
                            progress = progress.biblePercent / 100f,
                            label = "ENTIRE BIBLE",
                            valueText = "${progress.bibleCompleted}/1189",
                            subText = "${progress.bibleRemaining} left",
                            accentColor = AntiqueGold,
                            size = 78.dp
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Completed: $booksCompletedCount books", style = MaterialTheme.typography.labelMedium, color = StatusPlannedGreen)
                        Text("Reading: $booksInProgressCount", style = MaterialTheme.typography.labelMedium, color = AntiqueGold)
                        Text("Unstarted: $booksUnstartedCount", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (selectedTab == 0 && nextUnfinishedOtBook != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Next unfinished OT book: ${nextUnfinishedOtBook.name} (${nextUnfinishedOtBook.chapterCount - nextUnfinishedOtBook.completedChapters} chapters remaining)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (consistency.estimatedOtCompletionDate != null || consistency.estimatedBibleCompletionDate != null) {
                        Spacer(Modifier.height(6.dp))
                        val fmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
                        Text(
                            buildString {
                                append("Pace estimate: ")
                                consistency.estimatedOtCompletionDate?.let { append("OT by ${it.format(fmt)}") }
                                if (consistency.estimatedOtCompletionDate != null && consistency.estimatedBibleCompletionDate != null) append("  •  ")
                                consistency.estimatedBibleCompletionDate?.let { append("Full Bible by ${it.format(fmt)}") }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Estimated completion dates appear once at least 3 reading days are recorded.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Book Status Filters
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("ALL" to "All", "DONE" to "Done", "READING" to "In Progress", "UNSTARTED" to "Unstarted").forEach { (k, l) ->
                        FilterChip(
                            selected = bookFilter == k,
                            onClick = { bookFilter = k },
                            label = { Text(l, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            // Canonical Book Progress Cards
            items(visibleBooks, key = { it.id }) { book ->
                val remaining = (book.chapterCount - book.completedChapters).coerceAtLeast(0)
                val pct = if (book.chapterCount > 0) (book.completedChapters * 100f) / book.chapterCount else 0f
                val statusLabel = when {
                    book.completedChapters == book.chapterCount -> "Completed"
                    book.completedChapters > 0 -> "In Progress"
                    book.partialChapters > 0 -> "Partial"
                    else -> "Not Started"
                }
                val (pillBg, pillFg) = when (statusLabel) {
                    "Completed" -> SageContainer to ForestGreen
                    "In Progress", "Partial" -> GoldContainer to AntiqueGold
                    else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                }
                ParchmentCard(onClick = { inspectedBook = book }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${book.name}  •  ${book.testament}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                "${book.completedChapters} / ${book.chapterCount} chapters • $remaining remaining (${String.format(Locale.US, "%.1f", pct)}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(statusLabel, pillBg, pillFg)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (pct / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                        color = if (book.testament == "OT") StatusPlannedGreen else StatusAdditionalBlue,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        strokeCap = StrokeCap.Round
                    )
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
        }
    }

    // Chapter-by-Chapter Inspector Dialog for any tapped book
    inspectedBook?.let { book ->
        val chapterRows by observeChaptersForBook(book.id).collectAsState(initial = emptyList())
        AlertDialog(
            onDismissRequest = { inspectedBook = null },
            title = {
                Column {
                    Text(book.name, style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${chapterRows.count { it.isCompleted }} / ${book.chapterCount} complete • Tap to open or long-toggle",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill("Done", StatusPlannedGreen, Color.White)
                        StatusPill("Partial", StatusPartialAmber, Color.White)
                        StatusPill("Unread", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(chapterRows.chunked(5)) { chunk ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                chunk.forEach { ch ->
                                    val bg = when {
                                        ch.isCompleted -> StatusPlannedGreen
                                        ch.hasPartialProgress -> StatusPartialAmber
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    }
                                    val fg = if (ch.isCompleted || ch.hasPartialProgress) Color.White else MaterialTheme.colorScheme.onSurface
                                    Surface(
                                        onClick = { onToggleChapterComplete(ch.canonicalId, !ch.isCompleted) },
                                        shape = RoundedCornerShape(8.dp),
                                        color = bg,
                                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.weight(1f).height(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(ch.chapterNumber.toString(), style = MaterialTheme.typography.labelLarge, color = fg)
                                        }
                                    }
                                }
                                repeat(5 - chunk.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                    Text(
                        "Tip: Tap a chapter tile to toggle completion status. Use ‘Read Book’ below to open KJV Scripture.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val nextCh = chapterRows.firstOrNull { !it.isCompleted }?.chapterNumber ?: 1
                    onOpenChapterInReader(book.id, nextCh)
                    inspectedBook = null
                }) { Text("Read Book") }
            },
            dismissButton = { TextButton(onClick = { inspectedBook = null }) { Text("Close") } }
        )
    }
}
