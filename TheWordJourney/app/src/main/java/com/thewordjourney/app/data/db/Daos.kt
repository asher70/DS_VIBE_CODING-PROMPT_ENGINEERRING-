package com.thewordjourney.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class BookProgressRow(
    val id: Int,
    val canonicalCode: String,
    val name: String,
    val testament: String,
    val chapterCount: Int,
    val bookOrder: Int,
    val completedChapters: Int,
    val partialChapters: Int
)

data class ChapterStatusRow(
    val canonicalId: String,
    val bookId: Int,
    val chapterNumber: Int,
    val testament: String,
    val verseCount: Int,
    val isCompleted: Boolean,
    val firstCompletedDate: String?,
    val timesRead: Int,
    val hasPartialProgress: Boolean
)

@Dao
interface BibleDao {
    @Query("SELECT * FROM bible_books ORDER BY bookOrder ASC")
    fun observeAllBooks(): Flow<List<BibleBook>>

    @Query("SELECT * FROM bible_books ORDER BY bookOrder ASC")
    suspend fun getAllBooks(): List<BibleBook>

    @Query("SELECT * FROM bible_books WHERE id = :bookId LIMIT 1")
    suspend fun getBookById(bookId: Int): BibleBook?

    @Query("SELECT * FROM bible_books WHERE canonicalCode = :code LIMIT 1")
    suspend fun getBookByCode(code: String): BibleBook?

    @Query("SELECT * FROM bible_chapters ORDER BY bookId ASC, chapterNumber ASC")
    suspend fun getAllChapters(): List<BibleChapter>

    @Query("SELECT * FROM bible_chapters WHERE bookId = :bookId ORDER BY chapterNumber ASC")
    suspend fun getChaptersForBook(bookId: Int): List<BibleChapter>

    @Query("SELECT * FROM bible_chapters WHERE canonicalId = :canonicalId LIMIT 1")
    suspend fun getChapterById(canonicalId: String): BibleChapter?

    @Query("SELECT COUNT(*) FROM bible_books")
    suspend fun countBooks(): Int

    @Query("SELECT COUNT(*) FROM bible_chapters")
    suspend fun countChapters(): Int

    @Query("SELECT COUNT(*) FROM bible_verses")
    suspend fun countVerses(): Int

    @Query(
        """
        SELECT * FROM bible_verses
        WHERE bookId = :bookId AND chapterNumber = :chapterNumber
        ORDER BY verseNumber ASC
        """
    )
    fun observeVerses(bookId: Int, chapterNumber: Int): Flow<List<BibleVerse>>

    @Query(
        """
        SELECT * FROM bible_verses
        WHERE bookId = :bookId AND chapterNumber = :chapterNumber
        ORDER BY verseNumber ASC
        """
    )
    suspend fun getVerses(bookId: Int, chapterNumber: Int): List<BibleVerse>

    @Query(
        """
        SELECT * FROM bible_verses
        WHERE chapterCanonicalId = :chapterCanonicalId AND verseNumber = :verseNumber
        LIMIT 1
        """
    )
    suspend fun getVerse(chapterCanonicalId: String, verseNumber: Int): BibleVerse?

    @Query(
        """
        SELECT * FROM bible_verses
        WHERE LOWER(text) LIKE '%' || LOWER(:query) || '%'
        ORDER BY bookId ASC, chapterNumber ASC, verseNumber ASC
        LIMIT 120
        """
    )
    suspend fun searchVerses(query: String): List<BibleVerse>

    @Query("SELECT * FROM bible_verses WHERE id = :id LIMIT 1")
    suspend fun getVerseById(id: Int): BibleVerse?

    @Query(
        """
        SELECT b.id, b.canonicalCode, b.name, b.testament, b.chapterCount, b.bookOrder,
               COUNT(DISTINCT cc.chapterCanonicalId) AS completedChapters,
               COUNT(DISTINCT CASE WHEN cc.chapterCanonicalId IS NULL AND pv.chapterCanonicalId IS NOT NULL THEN pv.chapterCanonicalId END) AS partialChapters
        FROM bible_books b
        LEFT JOIN completed_chapters cc ON cc.bookId = b.id
        LEFT JOIN partial_verse_progress pv ON pv.bookId = b.id
        GROUP BY b.id
        ORDER BY b.bookOrder ASC
        """
    )
    fun observeAllBookProgress(): Flow<List<BookProgressRow>>

    @Query(
        """
        SELECT c.canonicalId, c.bookId, c.chapterNumber, c.testament, c.verseCount,
               CASE WHEN cc.chapterCanonicalId IS NOT NULL THEN 1 ELSE 0 END AS isCompleted,
               cc.firstCompletedDate AS firstCompletedDate,
               COALESCE(cc.timesRead, 0) AS timesRead,
               CASE WHEN EXISTS (SELECT 1 FROM partial_verse_progress pv WHERE pv.chapterCanonicalId = c.canonicalId) THEN 1 ELSE 0 END AS hasPartialProgress
        FROM bible_chapters c
        LEFT JOIN completed_chapters cc ON cc.chapterCanonicalId = c.canonicalId
        WHERE c.bookId = :bookId
        ORDER BY c.chapterNumber ASC
        """
    )
    fun observeChapterStatusesForBook(bookId: Int): Flow<List<ChapterStatusRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBooks(books: List<BibleBook>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChapters(chapters: List<BibleChapter>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVerses(verses: List<BibleVerse>)
}

@Dao
interface PlanDao {
    @Query("SELECT * FROM reading_plans ORDER BY updatedAtEpochMs DESC")
    fun observeAllPlans(): Flow<List<ReadingPlan>>

    @Query("SELECT * FROM reading_plans ORDER BY updatedAtEpochMs DESC")
    suspend fun getAllPlans(): List<ReadingPlan>

    @Query("SELECT * FROM reading_plans WHERE isActive = 1 ORDER BY updatedAtEpochMs DESC LIMIT 1")
    fun observeActivePlan(): Flow<ReadingPlan?>

    @Query("SELECT * FROM reading_plans WHERE isActive = 1 ORDER BY updatedAtEpochMs DESC LIMIT 1")
    suspend fun getActivePlan(): ReadingPlan?

    @Query("SELECT * FROM reading_plans WHERE id = :id LIMIT 1")
    suspend fun getPlanById(id: String): ReadingPlan?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlan(plan: ReadingPlan)

    @Update
    suspend fun updatePlan(plan: ReadingPlan)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlans(plans: List<ReadingPlan>)

    @Query("UPDATE reading_plans SET isActive = CASE WHEN id = :planId THEN 1 ELSE 0 END")
    suspend fun setActivePlan(planId: String)

    @Query("SELECT * FROM reading_plan_versions WHERE planId = :planId ORDER BY versionNumber DESC")
    fun observeVersionsForPlan(planId: String): Flow<List<ReadingPlanVersion>>

    @Query("SELECT * FROM reading_plan_versions ORDER BY importedAtEpochMs DESC")
    suspend fun getAllVersions(): List<ReadingPlanVersion>

    @Query("SELECT * FROM reading_plan_versions WHERE planId = :planId ORDER BY versionNumber DESC")
    suspend fun getVersionsForPlan(planId: String): List<ReadingPlanVersion>

    @Query("SELECT * FROM reading_plan_versions WHERE planId = :planId AND isCurrent = 1 LIMIT 1")
    fun observeCurrentVersion(planId: String): Flow<ReadingPlanVersion?>

    @Query("SELECT * FROM reading_plan_versions WHERE planId = :planId AND isCurrent = 1 LIMIT 1")
    suspend fun getCurrentVersion(planId: String): ReadingPlanVersion?

    @Query("UPDATE reading_plan_versions SET isCurrent = CASE WHEN id = :versionId THEN 1 ELSE 0 END WHERE planId = :planId")
    suspend fun setCurrentVersion(planId: String, versionId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersion(version: ReadingPlanVersion)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVersions(versions: List<ReadingPlanVersion>)

    @Query("SELECT * FROM reading_assignments WHERE planVersionId = :versionId ORDER BY readingNumber ASC")
    fun observeAssignmentsForVersion(versionId: String): Flow<List<ReadingAssignment>>

    @Query("SELECT * FROM reading_assignments WHERE planVersionId = :versionId ORDER BY readingNumber ASC")
    suspend fun getAssignmentsForVersion(versionId: String): List<ReadingAssignment>

    @Query("SELECT * FROM reading_assignments ORDER BY planVersionId ASC, readingNumber ASC")
    suspend fun getAllAssignments(): List<ReadingAssignment>

    @Query("SELECT * FROM reading_assignments WHERE id = :id LIMIT 1")
    suspend fun getAssignmentById(id: String): ReadingAssignment?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssignment(assignment: ReadingAssignment)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssignments(assignments: List<ReadingAssignment>)

    @Update
    suspend fun updateAssignment(assignment: ReadingAssignment)

    @Query("DELETE FROM reading_assignments WHERE id = :id")
    suspend fun deleteAssignmentById(id: String)

    @Query("DELETE FROM reading_reference_segments WHERE assignmentId = :assignmentId")
    suspend fun deleteSegmentsForAssignment(assignmentId: String)

    @Query(
        """
        SELECT rs.* FROM reading_reference_segments rs
        INNER JOIN reading_assignments ra ON ra.id = rs.assignmentId
        WHERE ra.planVersionId = :versionId
        ORDER BY ra.readingNumber ASC, rs.segmentOrder ASC
        """
    )
    fun observeSegmentsForVersion(versionId: String): Flow<List<ReadingReferenceSegment>>

    @Query("SELECT * FROM reading_reference_segments WHERE assignmentId = :assignmentId ORDER BY segmentOrder ASC")
    suspend fun getSegmentsForAssignment(assignmentId: String): List<ReadingReferenceSegment>

    @Query("SELECT * FROM reading_reference_segments ORDER BY assignmentId ASC, segmentOrder ASC")
    suspend fun getAllSegments(): List<ReadingReferenceSegment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<ReadingReferenceSegment>)

    @Query("DELETE FROM reading_plans")
    suspend fun deleteAllPlans()
}

@Dao
interface ProgressDao {
    @Query("SELECT * FROM completed_chapters ORDER BY bookId ASC, chapterNumber ASC")
    fun observeCompletedChapters(): Flow<List<CompletedChapter>>

    @Query("SELECT * FROM completed_chapters ORDER BY bookId ASC, chapterNumber ASC")
    suspend fun getAllCompletedChapters(): List<CompletedChapter>

    @Query("SELECT * FROM completed_chapters WHERE chapterCanonicalId = :canonicalId LIMIT 1")
    suspend fun getCompletedChapter(canonicalId: String): CompletedChapter?

    @Query("SELECT COUNT(*) FROM completed_chapters WHERE testament = 'OT'")
    fun observeOtCompletedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM completed_chapters WHERE testament = 'NT'")
    fun observeNtCompletedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM completed_chapters")
    fun observeTotalCompletedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM completed_chapters WHERE testament = 'OT'")
    suspend fun getOtCompletedCount(): Int

    @Query("SELECT COUNT(*) FROM completed_chapters WHERE testament = 'NT'")
    suspend fun getNtCompletedCount(): Int

    @Query("SELECT COUNT(*) FROM completed_chapters")
    suspend fun getTotalCompletedCount(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(chapter: CompletedChapter): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(chapter: CompletedChapter)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(chapters: List<CompletedChapter>)

    @Query("DELETE FROM completed_chapters WHERE chapterCanonicalId = :canonicalId")
    suspend fun deleteById(canonicalId: String)

    @Query("DELETE FROM completed_chapters")
    suspend fun deleteAllCompletedChapters()

    @Query("SELECT * FROM partial_verse_progress ORDER BY recordedAtEpochMs DESC")
    fun observeAllPartialProgress(): Flow<List<PartialVerseProgress>>

    @Query("SELECT * FROM partial_verse_progress ORDER BY recordedAtEpochMs DESC")
    suspend fun getAllPartialProgress(): List<PartialVerseProgress>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPartial(progress: PartialVerseProgress)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllPartials(progress: List<PartialVerseProgress>)

    @Query("DELETE FROM partial_verse_progress WHERE sessionId = :sessionId")
    suspend fun deletePartialsForSession(sessionId: String)

    @Query("DELETE FROM partial_verse_progress")
    suspend fun deleteAllPartials()
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM reading_sessions ORDER BY sessionDate DESC, timestampEpochMs DESC")
    fun observeAllSessions(): Flow<List<ReadingSession>>

    @Query("SELECT * FROM reading_sessions ORDER BY sessionDate DESC, timestampEpochMs DESC")
    suspend fun getAllSessions(): List<ReadingSession>

    @Query("SELECT * FROM reading_sessions WHERE sessionDate = :date ORDER BY timestampEpochMs DESC")
    fun observeSessionsForDate(date: String): Flow<List<ReadingSession>>

    @Query("SELECT * FROM reading_sessions WHERE sessionDate = :date ORDER BY timestampEpochMs ASC")
    suspend fun getSessionsForDate(date: String): List<ReadingSession>

    @Query("SELECT * FROM reading_sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: String): ReadingSession?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ReadingSession)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(sessions: List<ReadingSession>)

    @Update
    suspend fun updateSession(session: ReadingSession)

    @Delete
    suspend fun deleteSession(session: ReadingSession)

    @Query("DELETE FROM reading_sessions")
    suspend fun deleteAllSessions()

    @Query("SELECT * FROM daily_consistency ORDER BY date DESC")
    fun observeAllDailyConsistency(): Flow<List<DailyConsistency>>

    @Query("SELECT * FROM daily_consistency ORDER BY date ASC")
    suspend fun getAllDailyConsistency(): List<DailyConsistency>

    @Query("SELECT * FROM daily_consistency WHERE date = :date LIMIT 1")
    suspend fun getConsistencyForDate(date: String): DailyConsistency?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyConsistency(item: DailyConsistency)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllDailyConsistency(items: List<DailyConsistency>)

    @Query("DELETE FROM daily_consistency WHERE date = :date")
    suspend fun deleteConsistencyForDate(date: String)

    @Query("DELETE FROM daily_consistency")
    suspend fun deleteAllDailyConsistency()
}

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM reading_notes ORDER BY updatedAtEpochMs DESC")
    fun observeAllNotes(): Flow<List<ReadingNote>>

    @Query("SELECT * FROM reading_notes ORDER BY updatedAtEpochMs DESC")
    suspend fun getAllNotes(): List<ReadingNote>

    @Query("SELECT * FROM reading_notes WHERE chapterCanonicalId = :canonicalId ORDER BY updatedAtEpochMs DESC")
    fun observeNotesForChapter(canonicalId: String): Flow<List<ReadingNote>>

    @Query("SELECT * FROM reading_notes WHERE assignmentId = :assignmentId ORDER BY updatedAtEpochMs DESC")
    fun observeNotesForAssignment(assignmentId: String): Flow<List<ReadingNote>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: ReadingNote)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNotes(notes: List<ReadingNote>)

    @Delete
    suspend fun deleteNote(note: ReadingNote)

    @Query("DELETE FROM reading_notes")
    suspend fun deleteAllNotes()

    @Query("SELECT * FROM verse_bookmarks ORDER BY createdAtEpochMs DESC")
    fun observeAllBookmarks(): Flow<List<VerseBookmark>>

    @Query("SELECT * FROM verse_bookmarks ORDER BY createdAtEpochMs DESC")
    suspend fun getAllBookmarks(): List<VerseBookmark>

    @Query("SELECT * FROM verse_bookmarks WHERE chapterCanonicalId = :canonicalId ORDER BY verseNumber ASC")
    fun observeBookmarksForChapter(canonicalId: String): Flow<List<VerseBookmark>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmark(bookmark: VerseBookmark)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookmarks(bookmarks: List<VerseBookmark>)

    @Query("DELETE FROM verse_bookmarks WHERE chapterCanonicalId = :chapterCanonicalId AND verseNumber = :verseNumber")
    suspend fun deleteBookmark(chapterCanonicalId: String, verseNumber: Int)

    @Query("DELETE FROM verse_bookmarks")
    suspend fun deleteAllBookmarks()
}

@Dao
interface SystemDao {
    @Query("SELECT * FROM user_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<UserSettings?>

    @Query("SELECT * FROM user_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): UserSettings?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: UserSettings)

    @Query("SELECT * FROM backup_metadata ORDER BY createdAtEpochMs DESC")
    fun observeBackupMetadata(): Flow<List<BackupMetadata>>

    @Query("SELECT * FROM backup_metadata ORDER BY createdAtEpochMs DESC")
    suspend fun getAllBackupMetadata(): List<BackupMetadata>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBackupMetadata(meta: BackupMetadata)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllBackupMetadata(metas: List<BackupMetadata>)

    @Query("SELECT * FROM audit_logs ORDER BY timestampEpochMs DESC LIMIT 200")
    fun observeAuditLogs(): Flow<List<AuditLog>>

    @Query("SELECT * FROM audit_logs ORDER BY timestampEpochMs DESC")
    suspend fun getAllAuditLogs(): List<AuditLog>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLog)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllAuditLogs(logs: List<AuditLog>)

    @Query("DELETE FROM audit_logs")
    suspend fun deleteAllAuditLogs()

    @Query("DELETE FROM backup_metadata")
    suspend fun deleteAllBackupMetadata()
}
