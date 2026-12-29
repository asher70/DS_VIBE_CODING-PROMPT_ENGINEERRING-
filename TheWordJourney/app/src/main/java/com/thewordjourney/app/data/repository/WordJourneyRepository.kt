package com.thewordjourney.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.withTransaction
import com.thewordjourney.app.data.analytics.ConsistencyCalculator
import com.thewordjourney.app.data.analytics.ConsistencyStats
import com.thewordjourney.app.data.analytics.IntegrityReport
import com.thewordjourney.app.data.analytics.IntegrityValidator
import com.thewordjourney.app.data.backup.*
import com.thewordjourney.app.data.db.*
import com.thewordjourney.app.data.importer.*
import com.thewordjourney.app.data.model.BibleCanon
import com.thewordjourney.app.data.parser.BibleReferenceParser
import com.thewordjourney.app.data.parser.ParseResult
import com.thewordjourney.app.data.parser.ParsedReference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.UUID

private val Context.userPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "word_journey_prefs")

enum class AssignmentCompletionState {
    COMPLETED,
    PARTIAL,
    PENDING
}

data class AssignmentWithProgress(
    val assignment: ReadingAssignment,
    val segments: List<ReadingReferenceSegment>,
    val requiredChapterIds: List<String>,
    val completedChapterIds: Set<String>,
    val state: AssignmentCompletionState,
    val noteCount: Int
) {
    val totalChapters: Int get() = requiredChapterIds.size
    val completedChapters: Int get() = completedChapterIds.size
}

data class DailyUpdatePreview(
    val rawInput: String,
    val parseResult: ParseResult,
    val newChapterIds: List<String>,
    val alreadyCompletedChapterIds: List<String>,
    val partialReferences: List<ParsedReference>,
    val newlyCompletedAssignments: List<AssignmentWithProgress>,
    val isPlannedReading: Boolean,
    val isAdditionalReading: Boolean
)

data class ProgressSnapshot(
    val otCompleted: Int,
    val otTotal: Int = BibleCanon.OT_TOTAL_CHAPTERS,
    val ntCompleted: Int,
    val ntTotal: Int = BibleCanon.NT_TOTAL_CHAPTERS,
    val bibleCompleted: Int,
    val bibleTotal: Int = BibleCanon.BIBLE_TOTAL_CHAPTERS
) {
    val otRemaining: Int get() = (otTotal - otCompleted).coerceAtLeast(0)
    val ntRemaining: Int get() = (ntTotal - ntCompleted).coerceAtLeast(0)
    val bibleRemaining: Int get() = (bibleTotal - bibleCompleted).coerceAtLeast(0)
    val otPercent: Float get() = if (otTotal > 0) (otCompleted * 100f) / otTotal else 0f
    val ntPercent: Float get() = if (ntTotal > 0) (ntCompleted * 100f) / ntTotal else 0f
    val biblePercent: Float get() = if (bibleTotal > 0) (bibleCompleted * 100f) / bibleTotal else 0f
}

data class VerseOfDay(
    val bookName: String,
    val bookId: Int,
    val chapterNumber: Int,
    val verseNumber: Int,
    val text: String,
    val fromTodaysReading: Boolean
)

data class ImportSaveOptions(
    val planName: String,
    val updateExistingPlanId: String? = null,
    val recordDatedEntriesInHistory: Boolean = false,
    val preserveUnmarkedExistingProgress: Boolean = true,
    val replaceExistingConflicts: Boolean = false
)

class WordJourneyRepository(
    val db: WordJourneyDatabase,
    private val context: Context? = null
) {
    private val bibleDao = db.bibleDao()
    private val planDao = db.planDao()
    private val progressDao = db.progressDao()
    private val sessionDao = db.sessionDao()
    private val annotationDao = db.annotationDao()
    private val systemDao = db.systemDao()

    private val keyActivePlan = stringPreferencesKey("active_plan_id")

    // Well-known authentic fallback verse anchors when no plan reading is active (always loaded from local KJV DB!)
    private val fallbackVerseRefs = listOf(
        Triple(19, 119, 105), // Psalm 119:105
        Triple(19, 23, 1),    // Psalm 23:1
        Triple(20, 3, 5),     // Proverbs 3:5
        Triple(23, 40, 31),   // Isaiah 40:31
        Triple(24, 29, 11),   // Jeremiah 29:11
        Triple(25, 3, 22),    // Lamentations 3:22
        Triple(6, 1, 8),      // Joshua 1:8
        Triple(19, 46, 10),   // Psalm 46:10
        Triple(43, 3, 16),    // John 3:16
        Triple(45, 8, 28),    // Romans 8:28
        Triple(50, 4, 13),    // Philippians 4:13
        Triple(58, 11, 1)     // Hebrews 11:1
    )

    suspend fun ensureSeedMetadata() {
        // Ensure singleton settings exist
        if (systemDao.getSettings() == null) {
            systemDao.upsertSettings(UserSettings(id = 1, updatedAtEpochMs = System.currentTimeMillis()))
        }
        // Only insert canonical book/chapter stubs if running without prepackaged seed asset (e.g., in-memory tests)
        if (bibleDao.countBooks() == 0) {
            bibleDao.insertBooks(BibleCanon.toBibleBookEntities())
            bibleDao.insertChapters(BibleCanon.toBibleChapterEntities())
        }
    }

    fun observeProgress(): Flow<ProgressSnapshot> = combine(
        progressDao.observeOtCompletedCount(),
        progressDao.observeNtCompletedCount(),
        progressDao.observeTotalCompletedCount()
    ) { ot, nt, total ->
        ProgressSnapshot(otCompleted = ot, ntCompleted = nt, bibleCompleted = total)
    }

    fun observeSettings(): Flow<UserSettings> = systemDao.observeSettings().map {
        it ?: UserSettings(id = 1)
    }

    fun observeAllBooks(): Flow<List<BibleBook>> = bibleDao.observeAllBooks()
    fun observeAllBookProgress(): Flow<List<BookProgressRow>> = bibleDao.observeAllBookProgress()
    fun observeChapterStatusesForBook(bookId: Int): Flow<List<ChapterStatusRow>> =
        bibleDao.observeChapterStatusesForBook(bookId)
    fun observeVerses(bookId: Int, chapterNumber: Int): Flow<List<BibleVerse>> =
        bibleDao.observeVerses(bookId, chapterNumber)
    fun observeAllPlans(): Flow<List<ReadingPlan>> = planDao.observeAllPlans()
    fun observeActivePlan(): Flow<ReadingPlan?> = planDao.observeActivePlan()
    fun observeAllSessions(): Flow<List<ReadingSession>> = sessionDao.observeAllSessions()
    fun observeAllDailyConsistency(): Flow<List<DailyConsistency>> = sessionDao.observeAllDailyConsistency()
    fun observeAllNotes(): Flow<List<ReadingNote>> = annotationDao.observeAllNotes()
    fun observeNotesForChapter(canonicalId: String): Flow<List<ReadingNote>> =
        annotationDao.observeNotesForChapter(canonicalId)
    fun observeAllBookmarks(): Flow<List<VerseBookmark>> = annotationDao.observeAllBookmarks()
    fun observeBookmarksForChapter(canonicalId: String): Flow<List<VerseBookmark>> =
        annotationDao.observeBookmarksForChapter(canonicalId)
    fun observeAllPartialProgress(): Flow<List<PartialVerseProgress>> = progressDao.observeAllPartialProgress()
    fun observeBackupMetadata(): Flow<List<BackupMetadata>> = systemDao.observeBackupMetadata()
    fun observeAuditLogs(): Flow<List<AuditLog>> = systemDao.observeAuditLogs()
    fun observeVersionsForPlan(planId: String): Flow<List<ReadingPlanVersion>> =
        planDao.observeVersionsForPlan(planId)

    /**
     * Observes assignments for the active plan's current version with completion status
     * dynamically computed from [completed_chapters] (NEVER from stale flags!).
     */
    fun observeActiveAssignmentsWithProgress(): Flow<List<AssignmentWithProgress>> = combine(
        planDao.observeAllPlans(),
        progressDao.observeCompletedChapters(),
        annotationDao.observeAllNotes()
    ) { plans, completed, notes ->
        Triple(plans, completed, notes)
    }.map { (plans, completed, notes) ->
        val activePlan = plans.firstOrNull { it.isActive } ?: return@map emptyList()
        val version = planDao.getCurrentVersion(activePlan.id) ?: return@map emptyList()
        buildAssignmentsWithProgress(version.id, completed, notes)
    }

    suspend fun getActiveAssignmentsWithProgress(): List<AssignmentWithProgress> {
        val activePlan = planDao.getActivePlan() ?: return emptyList()
        val version = planDao.getCurrentVersion(activePlan.id) ?: return emptyList()
        return buildAssignmentsWithProgress(
            version.id,
            progressDao.getAllCompletedChapters(),
            annotationDao.getAllNotes()
        )
    }

    private suspend fun buildAssignmentsWithProgress(
        versionId: String,
        completed: List<CompletedChapter>,
        notes: List<ReadingNote>
    ): List<AssignmentWithProgress> {
        val assignments = planDao.getAssignmentsForVersion(versionId)
        val segments = planDao.observeSegmentsForVersion(versionId).first().groupBy { it.assignmentId }
        val completedIds = completed.map { it.chapterCanonicalId }.toSet()
        val noteCounts = notes.mapNotNull { it.assignmentId }.groupingBy { it }.eachCount()

        return assignments.map { a ->
            val segs = segments[a.id].orEmpty()
            val req = segs.filter { it.startVerse == null }
                .flatMap { seg ->
                    (seg.startChapter..seg.endChapter).map { ch ->
                        BibleCanon.chapterCanonicalId(seg.bookId, ch)
                    }
                }.distinct()
            val doneSet = req.filter { it in completedIds }.toSet()
            val state = when {
                req.isNotEmpty() && doneSet.size == req.size -> AssignmentCompletionState.COMPLETED
                req.isEmpty() && a.confirmedCompleted -> AssignmentCompletionState.COMPLETED
                doneSet.isNotEmpty() -> AssignmentCompletionState.PARTIAL
                else -> AssignmentCompletionState.PENDING
            }
            AssignmentWithProgress(
                assignment = a,
                segments = segs,
                requiredChapterIds = req,
                completedChapterIds = doneSet,
                state = state,
                noteCount = noteCounts[a.id] ?: 0
            )
        }
    }

    fun observeConsistencyStats(today: LocalDate = LocalDate.now()): Flow<ConsistencyStats> = combine(
        sessionDao.observeAllDailyConsistency(),
        observeSettings(),
        observeProgress()
    ) { records, settings, progress ->
        ConsistencyCalculator.calculate(
            records = records,
            weeklyGoalDays = settings.weeklyGoalDays,
            otCompletedChapters = progress.otCompleted,
            totalCompletedChapters = progress.bibleCompleted,
            today = today
        )
    }

    /**
     * Loads Verse of the Day directly from the local KJV SQLite database.
     * Prioritizes today's pending reading assignment. Never invents or paraphrases Scripture.
     */
    suspend fun getVerseOfTheDay(today: LocalDate = LocalDate.now()): VerseOfDay? {
        val assignments = getActiveAssignmentsWithProgress()
        val nextPending = assignments.firstOrNull { it.state != AssignmentCompletionState.COMPLETED }
        if (nextPending != null && nextPending.requiredChapterIds.isNotEmpty()) {
            val chapterId = nextPending.requiredChapterIds[today.dayOfYear % nextPending.requiredChapterIds.size]
            val ch = bibleDao.getChapterById(chapterId)
            if (ch != null) {
                val verses = bibleDao.getVerses(ch.bookId, ch.chapterNumber)
                if (verses.isNotEmpty()) {
                    val chosen = verses[(today.dayOfYear - 1).mod(verses.size)]
                    val book = BibleCanon.getById(ch.bookId)
                    return VerseOfDay(
                        bookName = book.name,
                        bookId = book.id,
                        chapterNumber = ch.chapterNumber,
                        verseNumber = chosen.verseNumber,
                        text = chosen.text,
                        fromTodaysReading = true
                    )
                }
            }
        }
        val (bookId, chNum, vNum) = fallbackVerseRefs[today.dayOfYear.mod(fallbackVerseRefs.size)]
        val cid = BibleCanon.chapterCanonicalId(bookId, chNum)
        val verse = bibleDao.getVerse(cid, vNum)
        return if (verse != null) {
            VerseOfDay(
                bookName = BibleCanon.getById(bookId).name,
                bookId = bookId,
                chapterNumber = chNum,
                verseNumber = vNum,
                text = verse.text,
                fromTodaysReading = false
            )
        } else null
    }

    suspend fun getVerseCountLookup(): (Int, Int) -> Int? {
        val counts = bibleDao.getAllChapters()
            .filter { it.verseCount > 0 }
            .associate { (it.bookId to it.chapterNumber) to it.verseCount }
        return { bookId, ch -> counts[bookId to ch] }
    }

    suspend fun searchVerses(query: String): List<BibleVerse> =
        if (query.trim().length < 2) emptyList() else bibleDao.searchVerses(query.trim())

    // --- Document Import & Plan Management ---

    suspend fun prepareImportPreview(
        fileName: String,
        inputStream: InputStream,
        mimeType: String? = null,
        pdfExtractor: PdfTextExtractor? = null
    ): ImportedPlanPreview {
        val extracted = DocumentExtractor.extract(fileName, inputStream, mimeType, pdfExtractor)
        val verseLookup = getVerseCountLookup()
        val basePreview = ReadingPlanImporter.parseDocument(extracted, verseLookup)

        val activePlan = planDao.getActivePlan()
        val currentVersion = activePlan?.let { planDao.getCurrentVersion(it.id) }
        val diff = if (activePlan != null && currentVersion != null) {
            val existingAssignments = planDao.getAssignmentsForVersion(currentVersion.id)
            val completedIds = buildAssignmentsWithProgress(
                currentVersion.id,
                progressDao.getAllCompletedChapters(),
                emptyList()
            ).filter { it.state == AssignmentCompletionState.COMPLETED }.map { it.assignment.id }.toSet()
            ReadingPlanImporter.computeDiff(
                existingPlanId = activePlan.id,
                existingPlanName = activePlan.name,
                existingVersionNumber = currentVersion.versionNumber,
                existingAssignments = existingAssignments,
                existingCompletedAssignmentIds = completedIds,
                newPreview = basePreview
            )
        } else null

        return basePreview.copy(planDiff = diff)
    }

    /**
     * Atomically saves an imported reading plan (new or new version of existing plan),
     * marks confirmed chapters complete WITHOUT inferring skipped chapters between references,
     * preserves existing dates/notes/additional chapters, and logs an audit entry.
     */
    suspend fun saveImportedPlan(
        preview: ImportedPlanPreview,
        options: ImportSaveOptions,
        nowEpochMs: Long = System.currentTimeMillis()
    ): ReadingPlan = db.withTransaction {
        val existingPlan = options.updateExistingPlanId?.let { planDao.getPlanById(it) }
        val planId = existingPlan?.id ?: UUID.randomUUID().toString()
        val previousVersion = existingPlan?.let { planDao.getCurrentVersion(it.id) }
        val previousVersionNumber = previousVersion?.let {
            planDao.getVersionsForPlan(planId).maxOfOrNull { v -> v.versionNumber } ?: it.versionNumber
        } ?: 0

        val plan = ReadingPlan(
            id = planId,
            name = options.planName.ifBlank { preview.suggestedPlanName },
            sourceFileName = preview.sourceFileName,
            sourceFormat = preview.sourceFormat.name,
            headerNote = preview.headerNotes.joinToString("\n"),
            isActive = true,
            createdAtEpochMs = existingPlan?.createdAtEpochMs ?: nowEpochMs,
            updatedAtEpochMs = nowEpochMs
        )
        if (existingPlan == null) {
            planDao.insertPlan(plan)
        } else {
            planDao.updatePlan(plan)
        }
        planDao.setActivePlan(planId)

        val versionId = UUID.randomUUID().toString()
        val version = ReadingPlanVersion(
            id = versionId,
            planId = planId,
            versionNumber = previousVersionNumber + 1,
            sourceFileName = preview.sourceFileName,
            sourceSha256 = preview.sourceSha256,
            sourceFormat = preview.sourceFormat.name,
            summaryNote = "${preview.completedCount} completed, ${preview.pendingCount} pending",
            assignmentCount = preview.assignments.size,
            importedAtEpochMs = nowEpochMs,
            isCurrent = true,
            rawSnapshotText = preview.rawSnapshotText
        )
        planDao.insertVersion(version)
        planDao.setCurrentVersion(planId, versionId)

        // Build map of previous assignment notes/dates to preserve on version update
        val prevAssignmentsByNum = previousVersion?.let {
            planDao.getAssignmentsForVersion(it.id).associateBy { a -> a.readingNumber }
        }.orEmpty()
        val allNotes = annotationDao.getAllNotes()

        val assignmentsToInsert = mutableListOf<ReadingAssignment>()
        val segmentsToInsert = mutableListOf<ReadingReferenceSegment>()
        val touchedDates = mutableSetOf<String>()

        for (item in preview.assignments) {
            val prev = prevAssignmentsByNum[item.readingNumber]
            val assignmentId = UUID.randomUUID().toString()
            val shouldPreserveOldCompletion = prev != null &&
                prev.confirmedCompleted &&
                !item.confirmedCompleted &&
                options.preserveUnmarkedExistingProgress &&
                !options.replaceExistingConflicts

            val finalConfirmed = item.confirmedCompleted || shouldPreserveOldCompletion
            val completedDate = when {
                shouldPreserveOldCompletion -> prev?.completedDate
                finalConfirmed && options.recordDatedEntriesInHistory && item.isoDate != null -> item.isoDate
                finalConfirmed -> prev?.completedDate
                else -> null
            }

            val assignment = ReadingAssignment(
                id = assignmentId,
                planVersionId = versionId,
                readingNumber = item.readingNumber,
                dateLabel = item.dateLabel,
                isoDate = item.isoDate,
                displayReferences = item.displayReferences.ifBlank { item.rawSourceText.take(120) },
                rawSourceText = item.rawSourceText,
                milestoneNote = item.milestoneNote,
                detectedStatus = item.detectedStatus.name,
                detectedIndicator = item.detectedIndicator,
                confirmedCompleted = finalConfirmed,
                completedDate = completedDate,
                completedAtEpochMs = if (finalConfirmed) (prev?.completedAtEpochMs ?: nowEpochMs) else null,
                isManuallyEdited = false
            )
            assignmentsToInsert.add(assignment)

            // Preserve any notes linked to the previous assignment with the same reading number
            if (prev != null) {
                allNotes.filter { it.assignmentId == prev.id }.forEach { oldNote ->
                    annotationDao.upsertNote(oldNote.copy(assignmentId = assignmentId))
                }
            }

            item.references.forEachIndexed { idx, ref ->
                segmentsToInsert.add(
                    ReadingReferenceSegment(
                        id = UUID.randomUUID().toString(),
                        assignmentId = assignmentId,
                        segmentOrder = idx,
                        bookId = ref.book.id,
                        startChapter = ref.startChapter,
                        endChapter = ref.endChapter,
                        startVerse = ref.startVerse,
                        endVerse = ref.endVerse,
                        chapterCanonicalId = ref.targetChapterCanonicalId,
                        rawReference = ref.rawText
                    )
                )
            }

            // Record confirmed completed FULL chapters (never partial verses, never skipped gaps!)
            if (finalConfirmed) {
                val fullChapterIds = item.references.flatMap { it.canonicalChapterIds }.distinct()
                val newForThisEntry = mutableListOf<String>()
                var repeatedForThisEntry = 0

                for (cid in fullChapterIds) {
                    val existing = progressDao.getCompletedChapter(cid)
                    val bookCode = cid.substringBefore('-')
                    val chNum = cid.substringAfter('-').toInt()
                    val book = BibleCanon.findByCode(bookCode)!!
                    if (existing == null) {
                        progressDao.upsert(
                            CompletedChapter(
                                chapterCanonicalId = cid,
                                bookId = book.id,
                                chapterNumber = chNum,
                                testament = book.testament,
                                firstCompletedAtEpochMs = nowEpochMs,
                                firstCompletedDate = completedDate,
                                lastReadAtEpochMs = nowEpochMs,
                                source = "PLAN_IMPORT",
                                timesRead = 1
                            )
                        )
                        newForThisEntry.add(cid)
                    } else {
                        // Only increment timesRead if recording a fresh dated log entry not already saved
                        if (options.recordDatedEntriesInHistory && item.isoDate != null) {
                            repeatedForThisEntry++
                            progressDao.upsert(
                                existing.copy(
                                    lastReadAtEpochMs = maxOf(existing.lastReadAtEpochMs, nowEpochMs),
                                    timesRead = existing.timesRead + 1
                                )
                            )
                        }
                    }
                }

                // Only record dated reading sessions into History & Consistency if explicitly opted in
                // AND the document actually carries dates (never fabricate dates!).
                if (options.recordDatedEntriesInHistory && item.isoDate != null && fullChapterIds.isNotEmpty()) {
                    val existingDaySessions = sessionDao.getSessionsForDate(item.isoDate)
                    val alreadyHasImportSession = existingDaySessions.any {
                        it.source == "DOCUMENT_IMPORT" && it.chapterCanonicalIdsCsv == fullChapterIds.joinToString(",")
                    }
                    if (!alreadyHasImportSession) {
                        sessionDao.insertSession(
                            ReadingSession(
                                id = UUID.randomUUID().toString(),
                                sessionDate = item.isoDate,
                                timestampEpochMs = nowEpochMs,
                                rawInput = item.rawSourceText,
                                parsedSummary = item.displayReferences,
                                uniqueNewChaptersCount = newForThisEntry.size,
                                repeatedChaptersCount = repeatedForThisEntry,
                                partialReferencesCount = item.references.count { it.isPartial },
                                durationMinutes = null,
                                isPlannedReading = true,
                                isAdditionalReading = false,
                                assignmentIdsCsv = assignmentId,
                                chapterCanonicalIdsCsv = fullChapterIds.joinToString(","),
                                source = "DOCUMENT_IMPORT",
                                notes = item.milestoneNote
                            )
                        )
                        touchedDates.add(item.isoDate)
                    }
                }
            }
        }

        planDao.insertAssignments(assignmentsToInsert)
        planDao.insertSegments(segmentsToInsert)

        // Update active plan ID in settings
        val curSettings = systemDao.getSettings() ?: UserSettings(id = 1)
        systemDao.upsertSettings(curSettings.copy(activePlanId = planId, updatedAtEpochMs = nowEpochMs))

        // Recompute daily consistency for any dated entries imported
        for (dateStr in touchedDates) {
            recomputeDailyConsistency(dateStr, nowEpochMs)
        }

        systemDao.insertAuditLog(
            AuditLog(
                id = UUID.randomUUID().toString(),
                timestampEpochMs = nowEpochMs,
                action = if (existingPlan == null) "PLAN_IMPORTED" else "PLAN_VERSION_UPDATED",
                details = "Imported '${plan.name}' v${version.versionNumber} from ${preview.sourceFileName}: ${preview.assignments.size} readings (${preview.completedCount} completed, ${preview.pendingCount} pending)."
            )
        )

        context?.userPrefsDataStore?.edit { it[keyActivePlan] = planId }
        plan
    }

    suspend fun switchPlanVersion(planId: String, versionId: String) = db.withTransaction {
        planDao.setCurrentVersion(planId, versionId)
        systemDao.insertAuditLog(
            AuditLog(
                id = UUID.randomUUID().toString(),
                timestampEpochMs = System.currentTimeMillis(),
                action = "PLAN_VERSION_SWITCHED",
                details = "Switched plan $planId to version $versionId (history and completed chapters preserved)."
            )
        )
    }

    suspend fun setActivePlan(planId: String) = db.withTransaction {
        planDao.setActivePlan(planId)
        val curSettings = systemDao.getSettings() ?: UserSettings(id = 1)
        systemDao.upsertSettings(curSettings.copy(activePlanId = planId, updatedAtEpochMs = System.currentTimeMillis()))
    }

    suspend fun updateAssignmentReferences(assignmentId: String, newRawInput: String): ParseResult {
        val lookup = getVerseCountLookup()
        val parsed = BibleReferenceParser.parse(newRawInput, lookup)
        if (!parsed.isSuccess) return parsed

        db.withTransaction {
            val existing = planDao.getAssignmentById(assignmentId) ?: return@withTransaction
            planDao.updateAssignment(
                existing.copy(
                    displayReferences = parsed.compactSummary(),
                    rawSourceText = newRawInput,
                    isManuallyEdited = true
                )
            )
            planDao.deleteSegmentsForAssignment(assignmentId)
            val newSegs = parsed.references.mapIndexed { idx, ref ->
                ReadingReferenceSegment(
                    id = UUID.randomUUID().toString(),
                    assignmentId = assignmentId,
                    segmentOrder = idx,
                    bookId = ref.book.id,
                    startChapter = ref.startChapter,
                    endChapter = ref.endChapter,
                    startVerse = ref.startVerse,
                    endVerse = ref.endVerse,
                    chapterCanonicalId = ref.targetChapterCanonicalId,
                    rawReference = ref.rawText
                )
            }
            planDao.insertSegments(newSegs)
            systemDao.insertAuditLog(
                AuditLog(
                    id = UUID.randomUUID().toString(),
                    timestampEpochMs = System.currentTimeMillis(),
                    action = "ASSIGNMENT_MODIFIED",
                    details = "Updated Reading ${existing.readingNumber} from '${existing.displayReferences}' to '${parsed.compactSummary()}'."
                )
            )
        }
        return parsed
    }

    // --- Daily Reading Input & Completion ---

    suspend fun previewDailyUpdate(rawInput: String): DailyUpdatePreview {
        val lookup = getVerseCountLookup()
        val parseResult = BibleReferenceParser.parse(rawInput, lookup)
        val completedIds = progressDao.getAllCompletedChapters().map { it.chapterCanonicalId }.toSet()

        val fullIds = parseResult.fullChapterCanonicalIds
        val newIds = fullIds.filter { it !in completedIds }
        val alreadyIds = fullIds.filter { it in completedIds }
        val afterSet = completedIds + fullIds

        val activeAssignments = getActiveAssignmentsWithProgress()
        val newlyCompleted = activeAssignments.filter { a ->
            a.state != AssignmentCompletionState.COMPLETED &&
                a.requiredChapterIds.isNotEmpty() &&
                a.requiredChapterIds.all { it in afterSet }
        }
        val plannedChapterSet = activeAssignments
            .filter { it.state != AssignmentCompletionState.COMPLETED }
            .flatMap { it.requiredChapterIds }
            .toSet()

        val overlapsPlanned = fullIds.any { it in plannedChapterSet } || newlyCompleted.isNotEmpty()
        val hasExtra = fullIds.any { it !in plannedChapterSet }

        return DailyUpdatePreview(
            rawInput = rawInput,
            parseResult = parseResult,
            newChapterIds = newIds,
            alreadyCompletedChapterIds = alreadyIds,
            partialReferences = parseResult.partialReferences,
            newlyCompletedAssignments = newlyCompleted,
            isPlannedReading = overlapsPlanned,
            isAdditionalReading = hasExtra || (!overlapsPlanned && (fullIds.isNotEmpty() || parseResult.hasPartial))
        )
    }

    suspend fun commitDailyUpdate(
        preview: DailyUpdatePreview,
        sessionDate: LocalDate = LocalDate.now(),
        durationMinutes: Int? = null,
        notes: String? = null,
        source: String = "DAILY_INPUT",
        nowEpochMs: Long = System.currentTimeMillis()
    ): ReadingSession = db.withTransaction {
        val dateStr = sessionDate.toString()
        val sessionId = UUID.randomUUID().toString()
        val fullIds = preview.parseResult.fullChapterCanonicalIds
        val completedAssignmentIds = preview.newlyCompletedAssignments.map { it.assignment.id }

        var newCount = 0
        var repeatedCount = 0

        for (cid in fullIds) {
            val bookCode = cid.substringBefore('-')
            val chNum = cid.substringAfter('-').toInt()
            val book = BibleCanon.findByCode(bookCode)!!
            val existing = progressDao.getCompletedChapter(cid)
            if (existing == null) {
                progressDao.upsert(
                    CompletedChapter(
                        chapterCanonicalId = cid,
                        bookId = book.id,
                        chapterNumber = chNum,
                        testament = book.testament,
                        firstCompletedAtEpochMs = nowEpochMs,
                        firstCompletedDate = dateStr,
                        lastReadAtEpochMs = nowEpochMs,
                        source = source,
                        timesRead = 1
                    )
                )
                newCount++
            } else {
                progressDao.upsert(
                    existing.copy(
                        lastReadAtEpochMs = nowEpochMs,
                        timesRead = existing.timesRead + 1
                    )
                )
                repeatedCount++
            }
        }

        val session = ReadingSession(
            id = sessionId,
            sessionDate = dateStr,
            timestampEpochMs = nowEpochMs,
            rawInput = preview.rawInput,
            parsedSummary = preview.parseResult.compactSummary(),
            uniqueNewChaptersCount = newCount,
            repeatedChaptersCount = repeatedCount,
            partialReferencesCount = preview.partialReferences.size,
            durationMinutes = durationMinutes,
            isPlannedReading = preview.isPlannedReading,
            isAdditionalReading = preview.isAdditionalReading,
            assignmentIdsCsv = completedAssignmentIds.joinToString(","),
            chapterCanonicalIdsCsv = fullIds.joinToString(","),
            source = source,
            notes = notes?.takeIf { it.isNotBlank() }
        )
        sessionDao.insertSession(session)

        // Save partial verse references SEPARATELY — NEVER marks chapter complete!
        if (preview.partialReferences.isNotEmpty()) {
            progressDao.insertAllPartials(
                preview.partialReferences.map { p ->
                    PartialVerseProgress(
                        id = UUID.randomUUID().toString(),
                        chapterCanonicalId = p.targetChapterCanonicalId,
                        bookId = p.book.id,
                        chapterNumber = p.startChapter,
                        startVerse = p.startVerse ?: 1,
                        endVerse = p.endVerse ?: p.startVerse ?: 1,
                        recordedDate = dateStr,
                        recordedAtEpochMs = nowEpochMs,
                        sessionId = sessionId
                    )
                }
            )
        }

        // Update assignment confirmation metadata for assignments whose chapters are now 100% done
        for (awp in preview.newlyCompletedAssignments) {
            planDao.updateAssignment(
                awp.assignment.copy(
                    confirmedCompleted = true,
                    completedDate = dateStr,
                    completedAtEpochMs = nowEpochMs
                )
            )
        }

        recomputeDailyConsistency(dateStr, nowEpochMs)
        session
    }

    suspend fun markAssignmentComplete(
        assignmentId: String,
        date: LocalDate = LocalDate.now()
    ) {
        val awp = getActiveAssignmentsWithProgress().firstOrNull { it.assignment.id == assignmentId } ?: return
        val preview = previewDailyUpdate(awp.assignment.displayReferences)
        if (preview.parseResult.references.isNotEmpty()) {
            commitDailyUpdate(
                preview = preview.copy(
                    isPlannedReading = true,
                    newlyCompletedAssignments = listOf(awp)
                ),
                sessionDate = date,
                source = "PLAN_MARK_COMPLETE"
            )
        }
    }

    suspend fun markSingleChapterRead(
        bookId: Int,
        chapterNumber: Int,
        date: LocalDate = LocalDate.now()
    ) {
        val ref = "${BibleCanon.getById(bookId).name} $chapterNumber"
        val preview = previewDailyUpdate(ref)
        commitDailyUpdate(preview, sessionDate = date, source = "READER")
    }

    suspend fun toggleChapterCompletedManually(
        canonicalId: String,
        completed: Boolean,
        date: LocalDate = LocalDate.now()
    ) = db.withTransaction {
        val bookCode = canonicalId.substringBefore('-')
        val chNum = canonicalId.substringAfter('-').toInt()
        val book = BibleCanon.findByCode(bookCode) ?: return@withTransaction
        val now = System.currentTimeMillis()
        if (completed) {
            if (progressDao.getCompletedChapter(canonicalId) == null) {
                progressDao.upsert(
                    CompletedChapter(
                        chapterCanonicalId = canonicalId,
                        bookId = book.id,
                        chapterNumber = chNum,
                        testament = book.testament,
                        firstCompletedAtEpochMs = now,
                        firstCompletedDate = date.toString(),
                        lastReadAtEpochMs = now,
                        source = "MANUAL_CORRECTION",
                        timesRead = 1
                    )
                )
            }
        } else {
            progressDao.deleteById(canonicalId)
        }
        systemDao.insertAuditLog(
            AuditLog(
                id = UUID.randomUUID().toString(),
                timestampEpochMs = now,
                action = "CHAPTER_STATUS_CORRECTED",
                details = "${book.name} $chNum manually set to ${if (completed) "COMPLETED" else "INCOMPLETE"}."
            )
        )
    }

    suspend fun editSession(
        sessionId: String,
        newDate: LocalDate,
        newDurationMinutes: Int?,
        newNotes: String?
    ) = db.withTransaction {
        val old = sessionDao.getSessionById(sessionId) ?: return@withTransaction
        val now = System.currentTimeMillis()
        val updated = old.copy(
            sessionDate = newDate.toString(),
            durationMinutes = newDurationMinutes,
            notes = newNotes?.takeIf { it.isNotBlank() }
        )
        sessionDao.updateSession(updated)
        recomputeDailyConsistency(old.sessionDate, now)
        recomputeDailyConsistency(updated.sessionDate, now)
        systemDao.insertAuditLog(
            AuditLog(
                id = UUID.randomUUID().toString(),
                timestampEpochMs = now,
                action = "SESSION_EDITED",
                details = "Edited session '${old.parsedSummary}' (date: ${old.sessionDate} -> ${updated.sessionDate}).",
                previousStateJson = "${old.sessionDate}|${old.durationMinutes}|${old.notes}",
                newStateJson = "${updated.sessionDate}|${updated.durationMinutes}|${updated.notes}"
            )
        )
    }

    suspend fun deleteSession(sessionId: String, revertUniqueChapters: Boolean = false) = db.withTransaction {
        val old = sessionDao.getSessionById(sessionId) ?: return@withTransaction
        val now = System.currentTimeMillis()
        progressDao.deletePartialsForSession(sessionId)
        sessionDao.deleteSession(old)

        if (revertUniqueChapters && old.chapterCanonicalIdsCsv.isNotBlank()) {
            val ids = old.chapterCanonicalIdsCsv.split(',').filter { it.isNotBlank() }
            val remainingSessions = sessionDao.getAllSessions()
            for (cid in ids) {
                val stillReferenced = remainingSessions.any { s ->
                    s.chapterCanonicalIdsCsv.split(',').contains(cid)
                }
                if (!stillReferenced) {
                    progressDao.deleteById(cid)
                }
            }
        }

        recomputeDailyConsistency(old.sessionDate, now)
        systemDao.insertAuditLog(
            AuditLog(
                id = UUID.randomUUID().toString(),
                timestampEpochMs = now,
                action = "SESSION_DELETED",
                details = "Deleted session '${old.parsedSummary}' on ${old.sessionDate} (revertUniqueChapters=$revertUniqueChapters)."
            )
        )
    }

    suspend fun recomputeDailyConsistency(dateStr: String, nowEpochMs: Long = System.currentTimeMillis()) {
        val sessions = sessionDao.getSessionsForDate(dateStr)
        if (sessions.isEmpty()) {
            sessionDao.deleteConsistencyForDate(dateStr)
            return
        }
        val plannedDone = sessions.any { it.isPlannedReading }
        val additionalDone = sessions.any { it.isAdditionalReading }
        val totalChapters = sessions.sumOf { s ->
            if (s.chapterCanonicalIdsCsv.isBlank()) 0 else s.chapterCanonicalIdsCsv.split(',').count { it.isNotBlank() }
        }
        val newUnique = sessions.sumOf { it.uniqueNewChaptersCount }
        val partialOnly = totalChapters == 0 && sessions.any { it.partialReferencesCount > 0 }
        val totalDuration = sessions.mapNotNull { it.durationMinutes }.takeIf { it.isNotEmpty() }?.sum()

        sessionDao.upsertDailyConsistency(
            DailyConsistency(
                date = dateStr,
                hasReading = true,
                plannedCompleted = plannedDone,
                additionalReading = additionalDone,
                partialOnly = partialOnly,
                totalChaptersRead = totalChapters,
                newUniqueChapters = newUnique,
                durationMinutes = totalDuration,
                sessionCount = sessions.size,
                isScheduledDay = true,
                updatedAtEpochMs = nowEpochMs
            )
        )
    }

    // --- Bookmarks & Notes ---

    suspend fun saveBookmark(
        bookId: Int,
        chapterNumber: Int,
        verseNumber: Int,
        verseText: String,
        highlightColor: String,
        note: String? = null
    ) {
        val cid = BibleCanon.chapterCanonicalId(bookId, chapterNumber)
        annotationDao.upsertBookmark(
            VerseBookmark(
                id = UUID.randomUUID().toString(),
                chapterCanonicalId = cid,
                bookId = bookId,
                chapterNumber = chapterNumber,
                verseNumber = verseNumber,
                verseTextSnapshot = verseText,
                highlightColor = highlightColor,
                note = note,
                createdAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun removeBookmark(chapterCanonicalId: String, verseNumber: Int) {
        annotationDao.deleteBookmark(chapterCanonicalId, verseNumber)
    }

    suspend fun saveNote(
        noteType: String,
        title: String,
        content: String,
        chapterCanonicalId: String? = null,
        verseNumber: Int? = null,
        assignmentId: String? = null,
        sessionId: String? = null,
        existingId: String? = null
    ) {
        val now = System.currentTimeMillis()
        annotationDao.upsertNote(
            ReadingNote(
                id = existingId ?: UUID.randomUUID().toString(),
                noteType = noteType,
                chapterCanonicalId = chapterCanonicalId,
                verseNumber = verseNumber,
                assignmentId = assignmentId,
                sessionId = sessionId,
                title = title.ifBlank { "Reading Reflection" },
                content = content,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )
    }

    suspend fun deleteNote(note: ReadingNote) = annotationDao.deleteNote(note)

    // --- Settings ---

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        val current = systemDao.getSettings() ?: UserSettings(id = 1)
        systemDao.upsertSettings(transform(current).copy(id = 1, updatedAtEpochMs = System.currentTimeMillis()))
    }

    // --- Backup & Restore ---

    suspend fun buildBackupPayload(): BackupPayload {
        val settings = systemDao.getSettings()
        return BackupPayload(
            plans = planDao.getAllPlans().map {
                BackupPlanDto(it.id, it.name, it.sourceFileName, it.sourceFormat, it.headerNote, it.isActive, it.createdAtEpochMs, it.updatedAtEpochMs)
            },
            planVersions = planDao.getAllVersions().map {
                BackupPlanVersionDto(it.id, it.planId, it.versionNumber, it.sourceFileName, it.sourceSha256, it.sourceFormat, it.summaryNote, it.assignmentCount, it.importedAtEpochMs, it.isCurrent, it.rawSnapshotText)
            },
            assignments = planDao.getAllAssignments().map {
                BackupAssignmentDto(it.id, it.planVersionId, it.readingNumber, it.dateLabel, it.isoDate, it.displayReferences, it.rawSourceText, it.milestoneNote, it.detectedStatus, it.detectedIndicator, it.confirmedCompleted, it.completedDate, it.completedAtEpochMs, it.isManuallyEdited)
            },
            segments = planDao.getAllSegments().map {
                BackupSegmentDto(it.id, it.assignmentId, it.segmentOrder, it.bookId, it.startChapter, it.endChapter, it.startVerse, it.endVerse, it.chapterCanonicalId, it.rawReference)
            },
            completedChapters = progressDao.getAllCompletedChapters().map {
                BackupCompletedChapterDto(it.chapterCanonicalId, it.bookId, it.chapterNumber, it.testament, it.firstCompletedAtEpochMs, it.firstCompletedDate, it.lastReadAtEpochMs, it.source, it.timesRead)
            },
            partialVerses = progressDao.getAllPartialProgress().map {
                BackupPartialVerseDto(it.id, it.chapterCanonicalId, it.bookId, it.chapterNumber, it.startVerse, it.endVerse, it.recordedDate, it.recordedAtEpochMs, it.sessionId)
            },
            sessions = sessionDao.getAllSessions().map {
                BackupSessionDto(it.id, it.sessionDate, it.timestampEpochMs, it.rawInput, it.parsedSummary, it.uniqueNewChaptersCount, it.repeatedChaptersCount, it.partialReferencesCount, it.durationMinutes, it.isPlannedReading, it.isAdditionalReading, it.assignmentIdsCsv, it.chapterCanonicalIdsCsv, it.source, it.notes)
            },
            consistency = sessionDao.getAllDailyConsistency().map {
                BackupConsistencyDto(it.date, it.hasReading, it.plannedCompleted, it.additionalReading, it.partialOnly, it.totalChaptersRead, it.newUniqueChapters, it.durationMinutes, it.sessionCount, it.isScheduledDay, it.updatedAtEpochMs)
            },
            notes = annotationDao.getAllNotes().map {
                BackupNoteDto(it.id, it.noteType, it.chapterCanonicalId, it.verseNumber, it.assignmentId, it.sessionId, it.title, it.content, it.createdAtEpochMs, it.updatedAtEpochMs)
            },
            bookmarks = annotationDao.getAllBookmarks().map {
                BackupBookmarkDto(it.id, it.chapterCanonicalId, it.bookId, it.chapterNumber, it.verseNumber, it.verseTextSnapshot, it.highlightColor, it.note, it.createdAtEpochMs)
            },
            settings = settings?.let {
                BackupSettingsDto(it.themeMode, it.readerFontSizeSp, it.readerLineSpacing, it.readerMode, it.weeklyGoalDays, it.dailyTargetChapters, it.reminderEnabled, it.reminderHour, it.reminderMinute, it.reminderDaysMask, it.reminderSoundEnabled, it.backupReminderDays, it.activePlanId)
            },
            auditLogs = systemDao.getAllAuditLogs().map {
                BackupAuditDto(it.id, it.timestampEpochMs, it.action, it.details, it.previousStateJson, it.newStateJson)
            }
        )
    }

    suspend fun exportBackup(
        outputStream: OutputStream,
        fileName: String,
        password: String? = null
    ): BackupManifest {
        val now = System.currentTimeMillis()
        val payload = buildBackupPayload()
        val manifest = BackupEngine.createZipBackup(payload, outputStream, password, nowEpochMs = now)
        systemDao.insertBackupMetadata(
            BackupMetadata(
                id = UUID.randomUUID().toString(),
                createdAtEpochMs = now,
                backupType = "EXPORT",
                fileName = fileName,
                schemaVersion = manifest.dbSchemaVersion,
                appVersion = manifest.appVersion,
                sha256Checksum = manifest.payloadSha256,
                isEncrypted = manifest.isEncrypted,
                recordSummary = "${manifest.planCount} plan(s), ${manifest.completedChapterCount} chapters, ${manifest.sessionCount} sessions, ${manifest.noteCount} notes, ${manifest.bookmarkCount} bookmarks",
                planCount = manifest.planCount,
                completedChapterCount = manifest.completedChapterCount,
                sessionCount = manifest.sessionCount
            )
        )
        updateSettings { it.copy(lastBackupAtEpochMs = now) }
        return manifest
    }

    suspend fun validateBackup(
        inputStream: InputStream,
        password: String? = null
    ): BackupValidationResult {
        val existingCompleted = progressDao.getAllCompletedChapters().map { it.chapterCanonicalId }.toSet()
        val existingSessions = sessionDao.getAllSessions().map { it.id }.toSet()
        val existingPlans = planDao.getAllPlans().map { it.id }.toSet()
        return BackupEngine.readAndValidateZipBackup(
            inputStream = inputStream,
            password = password,
            existingCompletedIds = existingCompleted,
            existingSessionIds = existingSessions,
            existingPlanIds = existingPlans
        )
    }

    /**
     * Restores a validated backup inside a single atomic Room transaction.
     * Deduplicates completed chapters, sessions, plans, notes, and bookmarks cleanly.
     * When [replaceExisting] is true, wipes existing user history before restoring (clean restore).
     */
    suspend fun restoreBackup(
        preview: BackupPreviewResult,
        fileName: String,
        replaceExisting: Boolean = false
    ) = db.withTransaction {
        val p = preview.payload
        val now = System.currentTimeMillis()

        if (replaceExisting) {
            progressDao.deleteAllPartials()
            annotationDao.deleteAllBookmarks()
            annotationDao.deleteAllNotes()
            sessionDao.deleteAllDailyConsistency()
            sessionDao.deleteAllSessions()
            progressDao.deleteAllCompletedChapters()
            planDao.deleteAllPlans()
            systemDao.deleteAllAuditLogs()
        }

        for (bp in p.plans) {
            val entity = ReadingPlan(bp.id, bp.name, bp.sourceFileName, bp.sourceFormat, bp.headerNote, bp.isActive, bp.createdAtEpochMs, bp.updatedAtEpochMs)
            if (planDao.getPlanById(bp.id) == null) planDao.insertPlan(entity) else planDao.updatePlan(entity)
        }
        val existingVersionIds = planDao.getAllVersions().map { it.id }.toSet()
        planDao.insertVersions(
            p.planVersions.filter { it.id !in existingVersionIds || replaceExisting }.map {
                ReadingPlanVersion(it.id, it.planId, it.versionNumber, it.sourceFileName, it.sourceSha256, it.sourceFormat, it.summaryNote, it.assignmentCount, it.importedAtEpochMs, it.isCurrent, it.rawSnapshotText)
            }
        )
        val existingAssignmentIds = planDao.getAllAssignments().map { it.id }.toSet()
        planDao.insertAssignments(
            p.assignments.filter { it.id !in existingAssignmentIds || replaceExisting }.map {
                ReadingAssignment(it.id, it.planVersionId, it.readingNumber, it.dateLabel, it.isoDate, it.displayReferences, it.rawSourceText, it.milestoneNote, it.detectedStatus, it.detectedIndicator, it.confirmedCompleted, it.completedDate, it.completedAtEpochMs, it.isManuallyEdited)
            }
        )
        val existingSegmentIds = planDao.getAllSegments().map { it.id }.toSet()
        planDao.insertSegments(
            p.segments.filter { it.id !in existingSegmentIds || replaceExisting }.map {
                ReadingReferenceSegment(it.id, it.assignmentId, it.segmentOrder, it.bookId, it.startChapter, it.endChapter, it.startVerse, it.endVerse, it.chapterCanonicalId, it.rawReference)
            }
        )

        // Merge completed chapters cleanly (keep earliest completion date, higher timesRead)
        for (dto in p.completedChapters) {
            val existing = progressDao.getCompletedChapter(dto.chapterCanonicalId)
            if (existing == null || replaceExisting) {
                progressDao.upsert(
                    CompletedChapter(dto.chapterCanonicalId, dto.bookId, dto.chapterNumber, dto.testament, dto.firstCompletedAtEpochMs, dto.firstCompletedDate, dto.lastReadAtEpochMs, dto.source, dto.timesRead)
                )
            } else {
                progressDao.upsert(
                    existing.copy(
                        firstCompletedAtEpochMs = minOf(existing.firstCompletedAtEpochMs, dto.firstCompletedAtEpochMs),
                        firstCompletedDate = existing.firstCompletedDate ?: dto.firstCompletedDate,
                        lastReadAtEpochMs = maxOf(existing.lastReadAtEpochMs, dto.lastReadAtEpochMs),
                        timesRead = maxOf(existing.timesRead, dto.timesRead)
                    )
                )
            }
        }

        sessionDao.insertSessions(p.sessions.map {
            ReadingSession(it.id, it.sessionDate, it.timestampEpochMs, it.rawInput, it.parsedSummary, it.uniqueNewChaptersCount, it.repeatedChaptersCount, it.partialReferencesCount, it.durationMinutes, it.isPlannedReading, it.isAdditionalReading, it.assignmentIdsCsv, it.chapterCanonicalIdsCsv, it.source, it.notes)
        })
        progressDao.insertAllPartials(p.partialVerses.map {
            PartialVerseProgress(it.id, it.chapterCanonicalId, it.bookId, it.chapterNumber, it.startVerse, it.endVerse, it.recordedDate, it.recordedAtEpochMs, it.sessionId)
        })
        sessionDao.upsertAllDailyConsistency(p.consistency.map {
            DailyConsistency(it.date, it.hasReading, it.plannedCompleted, it.additionalReading, it.partialOnly, it.totalChaptersRead, it.newUniqueChapters, it.durationMinutes, it.sessionCount, it.isScheduledDay, it.updatedAtEpochMs)
        })
        annotationDao.upsertNotes(p.notes.map {
            ReadingNote(it.id, it.noteType, it.chapterCanonicalId, it.verseNumber, it.assignmentId, it.sessionId, it.title, it.content, it.createdAtEpochMs, it.updatedAtEpochMs)
        })
        annotationDao.upsertBookmarks(p.bookmarks.map {
            VerseBookmark(it.id, it.chapterCanonicalId, it.bookId, it.chapterNumber, it.verseNumber, it.verseTextSnapshot, it.highlightColor, it.note, it.createdAtEpochMs)
        })
        p.settings?.let { s ->
            systemDao.upsertSettings(
                UserSettings(
                    id = 1,
                    themeMode = s.themeMode,
                    readerFontSizeSp = s.readerFontSizeSp,
                    readerLineSpacing = s.readerLineSpacing,
                    readerMode = s.readerMode,
                    weeklyGoalDays = s.weeklyGoalDays,
                    dailyTargetChapters = s.dailyTargetChapters,
                    reminderEnabled = s.reminderEnabled,
                    reminderHour = s.reminderHour,
                    reminderMinute = s.reminderMinute,
                    reminderDaysMask = s.reminderDaysMask,
                    reminderSoundEnabled = s.reminderSoundEnabled,
                    lastBackupAtEpochMs = now,
                    backupReminderDays = s.backupReminderDays,
                    activePlanId = s.activePlanId,
                    updatedAtEpochMs = now
                )
            )
        }
        systemDao.insertAllAuditLogs(p.auditLogs.map {
            AuditLog(it.id, it.timestampEpochMs, it.action, it.details, it.previousStateJson, it.newStateJson)
        })
        systemDao.insertBackupMetadata(
            BackupMetadata(
                id = UUID.randomUUID().toString(),
                createdAtEpochMs = now,
                backupType = "RESTORE",
                fileName = fileName,
                schemaVersion = preview.manifest.dbSchemaVersion,
                appVersion = preview.manifest.appVersion,
                sha256Checksum = preview.manifest.payloadSha256,
                isEncrypted = preview.manifest.isEncrypted,
                recordSummary = "Restored ${p.plans.size} plan(s), ${p.completedChapters.size} chapters, ${p.sessions.size} sessions, ${p.notes.size} notes, ${p.bookmarks.size} bookmarks",
                planCount = p.plans.size,
                completedChapterCount = p.completedChapters.size,
                sessionCount = p.sessions.size
            )
        )
        systemDao.insertAuditLog(
            AuditLog(
                id = UUID.randomUUID().toString(),
                timestampEpochMs = now,
                action = "BACKUP_RESTORED",
                details = "Restored backup '$fileName' (checksum ${preview.manifest.payloadSha256.take(12)}…, replaceExisting=$replaceExisting)."
            )
        )
    }

    suspend fun runIntegrityAudit(): IntegrityReport = IntegrityValidator.runAudit(db)

    /** Creates a clean OT/NT follow-up reading plan (offered after OT completion — never modifies original plan!). */
    suspend fun createNewTestamentReadingPlan(chaptersPerDay: Int = 3) = db.withTransaction {
        val now = System.currentTimeMillis()
        val planId = UUID.randomUUID().toString()
        val versionId = UUID.randomUUID().toString()
        val ntChapters = BibleCanon.BOOKS.filter { it.testament == "NT" }.flatMap { b ->
            (1..b.chapterCount).map { ch -> b to ch }
        }
        val chunks = ntChapters.chunked(chaptersPerDay.coerceIn(1, 10))
        planDao.insertPlan(
            ReadingPlan(
                id = planId,
                name = "New Testament Journey",
                sourceFileName = "Generated in-app",
                sourceFormat = "MANUAL",
                headerNote = "Created after completing the Old Testament (260 chapters).",
                isActive = true,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )
        planDao.setActivePlan(planId)
        planDao.insertVersion(
            ReadingPlanVersion(
                id = versionId,
                planId = planId,
                versionNumber = 1,
                sourceFileName = "Generated in-app",
                sourceSha256 = "manual-nt-$now",
                sourceFormat = "MANUAL",
                summaryNote = "${chunks.size} readings covering all 260 NT chapters",
                assignmentCount = chunks.size,
                importedAtEpochMs = now,
                isCurrent = true
            )
        )
        val assignments = mutableListOf<ReadingAssignment>()
        val segments = mutableListOf<ReadingReferenceSegment>()
        chunks.forEachIndexed { idx, chunk ->
            val aId = UUID.randomUUID().toString()
            val byBook = chunk.groupBy({ it.first }, { it.second })
            val display = byBook.entries.joinToString("; ") { (b, chs) ->
                BibleCanon.formatChapterListCompact(b.name, chs)
            }
            assignments.add(
                ReadingAssignment(
                    id = aId,
                    planVersionId = versionId,
                    readingNumber = idx + 1,
                    displayReferences = display,
                    rawSourceText = display
                )
            )
            byBook.entries.forEachIndexed { sIdx, (b, chs) ->
                segments.add(
                    ReadingReferenceSegment(
                        id = UUID.randomUUID().toString(),
                        assignmentId = aId,
                        segmentOrder = sIdx,
                        bookId = b.id,
                        startChapter = chs.min(),
                        endChapter = chs.max(),
                        chapterCanonicalId = BibleCanon.chapterCanonicalId(b.code, chs.min()),
                        rawReference = BibleCanon.formatChapterListCompact(b.name, chs)
                    )
                )
            }
        }
        planDao.insertAssignments(assignments)
        planDao.insertSegments(segments)
    }
}
