package com.thewordjourney.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Canonical 66 books of the Bible (39 Old Testament, 27 New Testament).
 */
@Entity(
    tableName = "bible_books",
    indices = [
        Index(value = ["canonicalCode"], unique = true),
        Index(value = ["bookOrder"], unique = true),
        Index(value = ["name"], unique = true)
    ]
)
data class BibleBook(
    @PrimaryKey val id: Int, // 1..66 canonical order
    val canonicalCode: String, // e.g., GEN, JER, MAT, REV
    val name: String, // e.g., Genesis, Jeremiah
    val testament: String, // "OT" or "NT"
    val chapterCount: Int,
    val bookOrder: Int,
    val abbreviation: String
)

/**
 * Canonical Bible chapter (1,189 rows: 929 OT + 260 NT).
 * Each chapter has one immutable canonicalId (e.g., "JER-035").
 */
@Entity(
    tableName = "bible_chapters",
    foreignKeys = [
        ForeignKey(
            entity = BibleBook::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["bookId", "chapterNumber"], unique = true),
        Index(value = ["testament"])
    ]
)
data class BibleChapter(
    @PrimaryKey val canonicalId: String, // e.g., "GEN-001", "PSA-119"
    val bookId: Int,
    val chapterNumber: Int,
    val testament: String, // "OT" or "NT"
    val verseCount: Int
)

/**
 * Complete offline King James Version (KJV) verses (31,102 rows).
 */
@Entity(
    tableName = "bible_verses",
    foreignKeys = [
        ForeignKey(
            entity = BibleChapter::class,
            parentColumns = ["canonicalId"],
            childColumns = ["chapterCanonicalId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = BibleBook::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["chapterCanonicalId", "verseNumber"], unique = true),
        Index(value = ["bookId", "chapterNumber"])
    ]
)
data class BibleVerse(
    @PrimaryKey val id: Int, // bookId * 1_000_000 + chapterNumber * 1_000 + verseNumber
    val chapterCanonicalId: String,
    val bookId: Int,
    val chapterNumber: Int,
    val verseNumber: Int,
    val text: String
)

/**
 * Logical reading plan container; supports plan versioning without overwriting history.
 */
@Entity(
    tableName = "reading_plans",
    indices = [Index(value = ["isActive"])]
)
data class ReadingPlan(
    @PrimaryKey val id: String,
    val name: String,
    val sourceFileName: String,
    val sourceFormat: String, // DOCX, DOC, PDF, TXT, MANUAL
    val headerNote: String = "",
    val isActive: Boolean = true,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

/**
 * Immutable snapshot of each imported version of a reading plan.
 * Allows rolling back to an earlier imported version and comparing diffs.
 */
@Entity(
    tableName = "reading_plan_versions",
    foreignKeys = [
        ForeignKey(
            entity = ReadingPlan::class,
            parentColumns = ["id"],
            childColumns = ["planId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["planId", "versionNumber"], unique = true),
        Index(value = ["planId", "isCurrent"])
    ]
)
data class ReadingPlanVersion(
    @PrimaryKey val id: String,
    val planId: String,
    val versionNumber: Int,
    val sourceFileName: String,
    val sourceSha256: String,
    val sourceFormat: String,
    val summaryNote: String = "",
    val assignmentCount: Int,
    val importedAtEpochMs: Long,
    val isCurrent: Boolean,
    val rawSnapshotText: String = ""
)

/**
 * Single numbered reading entry in a ReadingPlanVersion.
 * Completion status is ALWAYS computed from required chapters in completed_chapters
 * (never blindly trusting a cached boolean).
 */
@Entity(
    tableName = "reading_assignments",
    foreignKeys = [
        ForeignKey(
            entity = ReadingPlanVersion::class,
            parentColumns = ["id"],
            childColumns = ["planVersionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["planVersionId", "readingNumber"], unique = true),
        Index(value = ["isoDate"])
    ]
)
data class ReadingAssignment(
    @PrimaryKey val id: String,
    val planVersionId: String,
    val readingNumber: Int,
    val dateLabel: String? = null,
    val isoDate: String? = null, // YYYY-MM-DD if the document specifies dates
    val displayReferences: String,
    val rawSourceText: String,
    val milestoneNote: String? = null,
    val detectedStatus: String = "PENDING", // COMPLETED, PENDING, UNCERTAIN
    val detectedIndicator: String? = null, // checkbox_checked, [x], keyword_completed, bold_text, log_entry, manual_cutoff
    val confirmedCompleted: Boolean = false,
    val completedDate: String? = null, // YYYY-MM-DD if actually known
    val completedAtEpochMs: Long? = null,
    val isManuallyEdited: Boolean = false
)

/**
 * Normalized scripture reference segment belonging to a ReadingAssignment.
 * Preserves exact reading sequence and never infers gaps between segments.
 */
@Entity(
    tableName = "reading_reference_segments",
    foreignKeys = [
        ForeignKey(
            entity = ReadingAssignment::class,
            parentColumns = ["id"],
            childColumns = ["assignmentId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = BibleBook::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = BibleChapter::class,
            parentColumns = ["canonicalId"],
            childColumns = ["chapterCanonicalId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["assignmentId", "segmentOrder"]),
        Index(value = ["bookId"]),
        Index(value = ["chapterCanonicalId"])
    ]
)
data class ReadingReferenceSegment(
    @PrimaryKey val id: String,
    val assignmentId: String,
    val segmentOrder: Int,
    val bookId: Int,
    val startChapter: Int,
    val endChapter: Int,
    val startVerse: Int? = null,
    val endVerse: Int? = null,
    val chapterCanonicalId: String, // Starting chapter canonical ID (or sole chapter)
    val rawReference: String
)

/**
 * Single authoritative completion record per unique Bible chapter.
 * Prevents double-counting re-reads in OT/NT/Entire Bible completion statistics.
 */
@Entity(
    tableName = "completed_chapters",
    foreignKeys = [
        ForeignKey(
            entity = BibleChapter::class,
            parentColumns = ["canonicalId"],
            childColumns = ["chapterCanonicalId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = BibleBook::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["bookId", "chapterNumber"], unique = true),
        Index(value = ["testament"]),
        Index(value = ["firstCompletedDate"])
    ]
)
data class CompletedChapter(
    @PrimaryKey val chapterCanonicalId: String,
    val bookId: Int,
    val chapterNumber: Int,
    val testament: String, // "OT" or "NT"
    val firstCompletedAtEpochMs: Long,
    val firstCompletedDate: String? = null, // null when imported without explicit date (never fabricated)
    val lastReadAtEpochMs: Long,
    val source: String, // PLAN_IMPORT, DAILY_INPUT, READER, PLAN_MARK_COMPLETE, BACKUP_RESTORE
    val timesRead: Int = 1
)

/**
 * Records verse-level partial reading. NEVER counts as a completed chapter.
 */
@Entity(
    tableName = "partial_verse_progress",
    foreignKeys = [
        ForeignKey(
            entity = BibleChapter::class,
            parentColumns = ["canonicalId"],
            childColumns = ["chapterCanonicalId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = BibleBook::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = ReadingSession::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["chapterCanonicalId"]),
        Index(value = ["bookId"]),
        Index(value = ["recordedDate"]),
        Index(value = ["sessionId"])
    ]
)
data class PartialVerseProgress(
    @PrimaryKey val id: String,
    val chapterCanonicalId: String,
    val bookId: Int,
    val chapterNumber: Int,
    val startVerse: Int,
    val endVerse: Int,
    val recordedDate: String, // YYYY-MM-DD
    val recordedAtEpochMs: Long,
    val sessionId: String? = null
)

/**
 * Individual reading session event (multiple sessions per day allowed).
 * Re-reads create new session entries without double-counting unique completed chapters.
 */
@Entity(
    tableName = "reading_sessions",
    indices = [
        Index(value = ["sessionDate"]),
        Index(value = ["timestampEpochMs"])
    ]
)
data class ReadingSession(
    @PrimaryKey val id: String,
    val sessionDate: String, // YYYY-MM-DD
    val timestampEpochMs: Long,
    val rawInput: String,
    val parsedSummary: String,
    val uniqueNewChaptersCount: Int,
    val repeatedChaptersCount: Int,
    val partialReferencesCount: Int,
    val durationMinutes: Int? = null,
    val isPlannedReading: Boolean,
    val isAdditionalReading: Boolean,
    val assignmentIdsCsv: String = "",
    val chapterCanonicalIdsCsv: String = "",
    val source: String, // DAILY_INPUT, READER, PLAN_MARK_COMPLETE, DOCUMENT_IMPORT, BACKUP_RESTORE, CORRECTION
    val notes: String? = null
)

/**
 * Per-day consistency summary derived strictly from real reading sessions.
 * Never fabricates completed days.
 */
@Entity(tableName = "daily_consistency")
data class DailyConsistency(
    @PrimaryKey val date: String, // YYYY-MM-DD
    val hasReading: Boolean,
    val plannedCompleted: Boolean,
    val additionalReading: Boolean,
    val partialOnly: Boolean,
    val totalChaptersRead: Int,
    val newUniqueChapters: Int,
    val durationMinutes: Int? = null,
    val sessionCount: Int,
    val isScheduledDay: Boolean = true,
    val updatedAtEpochMs: Long
)

/**
 * User notes attached to chapters, verses, assignments, sessions, or general reflections.
 */
@Entity(
    tableName = "reading_notes",
    foreignKeys = [
        ForeignKey(
            entity = BibleChapter::class,
            parentColumns = ["canonicalId"],
            childColumns = ["chapterCanonicalId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["chapterCanonicalId"]),
        Index(value = ["assignmentId"]),
        Index(value = ["sessionId"]),
        Index(value = ["updatedAtEpochMs"])
    ]
)
data class ReadingNote(
    @PrimaryKey val id: String,
    val noteType: String, // CHAPTER, VERSE, ASSIGNMENT, SESSION, GENERAL
    val chapterCanonicalId: String? = null,
    val verseNumber: Int? = null,
    val assignmentId: String? = null,
    val sessionId: String? = null,
    val title: String,
    val content: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

/**
 * Bookmarks and highlights on authentic KJV verses.
 */
@Entity(
    tableName = "verse_bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = BibleChapter::class,
            parentColumns = ["canonicalId"],
            childColumns = ["chapterCanonicalId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = BibleBook::class,
            parentColumns = ["id"],
            childColumns = ["bookId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["chapterCanonicalId", "verseNumber"], unique = true),
        Index(value = ["bookId"]),
        Index(value = ["createdAtEpochMs"])
    ]
)
data class VerseBookmark(
    @PrimaryKey val id: String,
    val chapterCanonicalId: String,
    val bookId: Int,
    val chapterNumber: Int,
    val verseNumber: Int,
    val verseTextSnapshot: String,
    val highlightColor: String = "GOLD", // NONE, GOLD, SAGE, SKY, ROSE
    val note: String? = null,
    val createdAtEpochMs: Long
)

/**
 * Singleton row (id = 1) mirroring critical settings for portable ZIP backups.
 */
@Entity(tableName = "user_settings")
data class UserSettings(
    @PrimaryKey val id: Int = 1,
    val themeMode: String = "SYSTEM", // SYSTEM, LIGHT, DARK
    val readerFontSizeSp: Float = 18f,
    val readerLineSpacing: Float = 1.6f,
    val readerMode: String = "FOLLOW_APP", // FOLLOW_APP, LIGHT, SEPIA, DARK
    val weeklyGoalDays: Int = 6,
    val dailyTargetChapters: Int = 3,
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 6,
    val reminderMinute: Int = 30,
    val reminderDaysMask: Int = 127, // bit 0=Mon .. bit 6=Sun
    val reminderSoundEnabled: Boolean = true,
    val lastBackupAtEpochMs: Long? = null,
    val backupReminderDays: Int = 7,
    val activePlanId: String? = null,
    val updatedAtEpochMs: Long = 0L
)

/**
 * History of local backup exports and restorations, including SHA-256 checksums.
 */
@Entity(
    tableName = "backup_metadata",
    indices = [Index(value = ["createdAtEpochMs"])]
)
data class BackupMetadata(
    @PrimaryKey val id: String,
    val createdAtEpochMs: Long,
    val backupType: String, // EXPORT, RESTORE
    val fileName: String,
    val schemaVersion: Int,
    val appVersion: String,
    val sha256Checksum: String,
    val isEncrypted: Boolean,
    val recordSummary: String,
    val planCount: Int,
    val completedChapterCount: Int,
    val sessionCount: Int
)

/**
 * Audit trail for imports, corrections, session edits/deletions, and backup restores.
 */
@Entity(
    tableName = "audit_logs",
    indices = [Index(value = ["timestampEpochMs"])]
)
data class AuditLog(
    @PrimaryKey val id: String,
    val timestampEpochMs: Long,
    val action: String,
    val details: String,
    val previousStateJson: String? = null,
    val newStateJson: String? = null
)
