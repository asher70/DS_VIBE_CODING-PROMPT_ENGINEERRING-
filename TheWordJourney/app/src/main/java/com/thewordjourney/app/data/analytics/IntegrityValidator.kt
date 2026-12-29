package com.thewordjourney.app.data.analytics

import com.thewordjourney.app.data.db.WordJourneyDatabase
import com.thewordjourney.app.data.model.BibleCanon

data class IntegrityCheckItem(
    val name: String,
    val passed: Boolean,
    val details: String
)

data class IntegrityReport(
    val checkedAtEpochMs: Long,
    val items: List<IntegrityCheckItem>
) {
    val allPassed: Boolean get() = items.all { it.passed }
    val passedCount: Int get() = items.count { it.passed }
    val totalCount: Int get() = items.size
}

/**
 * Automated database & data-integrity auditor verifying all Phase 11 rules.
 */
object IntegrityValidator {

    suspend fun runAudit(db: WordJourneyDatabase): IntegrityReport {
        val checks = mutableListOf<IntegrityCheckItem>()
        val bibleDao = db.bibleDao()
        val planDao = db.planDao()
        val progressDao = db.progressDao()
        val sessionDao = db.sessionDao()

        val books = bibleDao.getAllBooks()
        val chapters = bibleDao.getAllChapters()
        val verseCount = bibleDao.countVerses()
        val otChapterCatalog = chapters.count { it.testament == "OT" }
        val ntChapterCatalog = chapters.count { it.testament == "NT" }

        checks.add(
            IntegrityCheckItem(
                name = "Canonical Bible Structure",
                passed = books.size == 66 && chapters.size == 1189 && otChapterCatalog == 929 && ntChapterCatalog == 260,
                details = "${books.size} books, $otChapterCatalog OT chapters, $ntChapterCatalog NT chapters ($verseCount KJV verses loaded)"
            )
        )

        val completed = progressDao.getAllCompletedChapters()
        val validBookIds = books.map { it.id }.toSet()
        val chapterById = chapters.associateBy { it.canonicalId }

        val invalidCompleted = completed.filter { cc ->
            val ch = chapterById[cc.chapterCanonicalId]
            val book = BibleCanon.findById(cc.bookId)
            cc.bookId !in validBookIds || ch == null || book == null || cc.chapterNumber !in 1..book.chapterCount || cc.testament != book.testament
        }
        checks.add(
            IntegrityCheckItem(
                name = "Completed Chapter References",
                passed = invalidCompleted.isEmpty(),
                details = if (invalidCompleted.isEmpty()) "All ${completed.size} completed chapter records refer to valid canonical chapters." else "${invalidCompleted.size} invalid chapter records found!"
            )
        )

        val duplicateCompleted = completed.groupBy { "${it.bookId}:${it.chapterNumber}" }.filterValues { it.size > 1 }
        checks.add(
            IntegrityCheckItem(
                name = "Zero Duplicate Chapter Completions",
                passed = duplicateCompleted.isEmpty(),
                details = if (duplicateCompleted.isEmpty()) "Every completed chapter has a single authoritative record." else "${duplicateCompleted.size} duplicate entries detected!"
            )
        )

        val otCount = progressDao.getOtCompletedCount()
        val ntCount = progressDao.getNtCompletedCount()
        val totalCount = progressDao.getTotalCompletedCount()
        checks.add(
            IntegrityCheckItem(
                name = "Progress Totals Match Database",
                passed = otCount + ntCount == totalCount && totalCount == completed.size,
                details = "OT: $otCount/929, NT: $ntCount/260, Total: $totalCount/1189"
            )
        )

        val partials = progressDao.getAllPartialProgress()
        val partialWronglyCounted = partials.filter { p ->
            completed.any { it.chapterCanonicalId == p.chapterCanonicalId && it.source == "PARTIAL_ONLY" }
        }
        checks.add(
            IntegrityCheckItem(
                name = "Partial Verse Separation",
                passed = partialWronglyCounted.isEmpty(),
                details = "${partials.size} partial verse record(s) tracked separately from full chapter completions."
            )
        )

        val versions = planDao.getAllVersions()
        val allAssignments = planDao.getAllAssignments()
        val dupAssignments = allAssignments.groupBy { "${it.planVersionId}#${it.readingNumber}" }.filterValues { it.size > 1 }
        checks.add(
            IntegrityCheckItem(
                name = "Unique Reading Numbers Per Plan Version",
                passed = dupAssignments.isEmpty(),
                details = if (dupAssignments.isEmpty()) "${allAssignments.size} assignment(s) across ${versions.size} plan version(s), all uniquely numbered." else "${dupAssignments.size} duplicate reading number(s) found!"
            )
        )

        val allSegments = planDao.getAllSegments()
        val invalidSegments = allSegments.filter { seg ->
            val meta = BibleCanon.findById(seg.bookId)
            meta == null || seg.startChapter < 1 || seg.endChapter > meta.chapterCount || seg.startChapter > seg.endChapter
        }
        checks.add(
            IntegrityCheckItem(
                name = "Imported Schedule Reference Validity",
                passed = invalidSegments.isEmpty(),
                details = if (invalidSegments.isEmpty()) "All ${allSegments.size} reading reference segment(s) validated against the 66 Bible books." else "${invalidSegments.size} invalid segment(s) found!"
            )
        )

        val sessions = sessionDao.getAllSessions()
        val consistency = sessionDao.getAllDailyConsistency()
        val fabricatedDays = consistency.filter { dc ->
            dc.hasReading && sessions.none { it.sessionDate == dc.date }
        }
        checks.add(
            IntegrityCheckItem(
                name = "Consistency Backed by Real Sessions",
                passed = fabricatedDays.isEmpty(),
                details = if (fabricatedDays.isEmpty()) "${consistency.count { it.hasReading }} active reading day(s) match ${sessions.size} session record(s)." else "${fabricatedDays.size} day(s) lack backing session records!"
            )
        )

        return IntegrityReport(System.currentTimeMillis(), checks)
    }
}
