package com.thewordjourney.app

import androidx.test.core.app.ApplicationProvider
import com.thewordjourney.app.data.backup.BACKUP_FORMAT_VERSION
import com.thewordjourney.app.data.backup.BackupEngine
import com.thewordjourney.app.data.backup.BackupValidationResult
import com.thewordjourney.app.data.db.WordJourneyDatabase
import com.thewordjourney.app.data.repository.AssignmentCompletionState
import com.thewordjourney.app.data.repository.ImportSaveOptions
import com.thewordjourney.app.data.repository.WordJourneyRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseProgressBackupRecoveryTest {

    private lateinit var db: WordJourneyDatabase
    private lateinit var repo: WordJourneyRepository

    @Before
    fun setup() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = WordJourneyDatabase.buildInMemory(ctx)
        repo = WordJourneyRepository(db, ctx)
        repo.ensureSeedMetadata()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun buildPlanDoc(count: Int, completedUpTo: Int): String = buildString {
        for (i in 1..count) {
            val mark = if (i <= completedUpTo) "[x] Completed" else "Pending"
            // Deliberately jump chapter ranges on Reading 7 & 8 to verify gaps are NEVER marked!
            val ref = when (i) {
                7 -> "Jeremiah 35-37"
                8 -> "Jeremiah 45-47"
                else -> "Genesis ${((i - 1) % 50) + 1}"
            }
            append("Reading $i: $ref — $mark\n")
        }
    }

    @Test
    fun `scenario A fresh install with readings 1-6 completed shows Reading 7 pending`() = runBlocking {
        val docText = buildPlanDoc(count = 20, completedUpTo = 6)
        val preview = repo.prepareImportPreview("my_plan.txt", ByteArrayInputStream(docText.toByteArray()))
        repo.saveImportedPlan(preview, ImportSaveOptions("My Plan"))

        val assignments = repo.getActiveAssignmentsWithProgress()
        assertEquals(20, assignments.size)
        for (i in 1..6) {
            assertEquals("Reading $i should be COMPLETED", AssignmentCompletionState.COMPLETED, assignments[i - 1].state)
        }
        assertEquals(AssignmentCompletionState.PENDING, assignments[6].state) // Reading 7
        val next = assignments.first { it.state != AssignmentCompletionState.COMPLETED }
        assertEquals(7, next.assignment.readingNumber)
        assertEquals(6, db.progressDao().getOtCompletedCount())
        assertEquals(0, db.progressDao().getNtCompletedCount())
        assertTrue(repo.runIntegrityAudit().allPassed)
    }

    @Test
    fun `scenario B new phone clean install with updated doc through Reading 15 shows Reading 16 next`() = runBlocking {
        // Completely fresh DB — NO prior database from old phone!
        val updatedDoc = buildPlanDoc(count = 20, completedUpTo = 15)
        val preview = repo.prepareImportPreview("my_plan_updated.txt", ByteArrayInputStream(updatedDoc.toByteArray()))
        assertEquals(15, preview.highestExplicitlyCompletedNumber)
        repo.saveImportedPlan(preview, ImportSaveOptions("My Plan"))

        val assignments = repo.getActiveAssignmentsWithProgress()
        val next = assignments.first { it.state != AssignmentCompletionState.COMPLETED }
        assertEquals("New phone MUST show Reading 16 next, never revert to 7!", 16, next.assignment.readingNumber)
        // Jeremiah 35-37 (3) + Jeremiah 45-47 (3) + Genesis 1..6, 9..15 (13) = 19 unique OT chapters
        assertEquals(19, db.progressDao().getOtCompletedCount())
        // Verify Jeremiah 38-44 remain INCOMPLETE!
        for (skipped in 38..44) {
            assertNull("JER-%03d must NOT be auto-completed!".format(skipped), db.progressDao().getCompletedChapter("JER-%03d".format(skipped)))
        }
    }

    @Test
    fun `progress tracking handles gaps, re-reads, and partial verses accurately`() = runBlocking {
        val pv1 = repo.previewDailyUpdate("Jeremiah 35-37")
        assertEquals(3, pv1.newChapterIds.size)
        repo.commitDailyUpdate(pv1, LocalDate.of(2026, 12, 20), durationMinutes = 25)
        assertEquals(3, db.progressDao().getOtCompletedCount())

        val pv2 = repo.previewDailyUpdate("Jeremiah 45-47")
        assertEquals(3, pv2.newChapterIds.size)
        repo.commitDailyUpdate(pv2, LocalDate.of(2026, 12, 21), durationMinutes = 20)
        assertEquals(6, db.progressDao().getOtCompletedCount())

        // Verify 38-44 remain incomplete
        for (ch in 38..44) {
            assertNull(db.progressDao().getCompletedChapter("JER-%03d".format(ch)))
        }

        // Re-reading Jeremiah 35 creates a new session WITHOUT increasing unique count!
        val pvReread = repo.previewDailyUpdate("Jeremiah 35")
        assertEquals(0, pvReread.newChapterIds.size)
        assertEquals(1, pvReread.alreadyCompletedChapterIds.size)
        repo.commitDailyUpdate(pvReread, LocalDate.of(2026, 12, 21))
        assertEquals(6, db.progressDao().getOtCompletedCount())
        assertEquals(3, db.sessionDao().getAllSessions().size)
        assertEquals(2, db.progressDao().getCompletedChapter("JER-035")?.timesRead)

        // Partial verse reading Jeremiah 38:1-19 MUST NOT mark Jeremiah 38 complete!
        val pvPartial = repo.previewDailyUpdate("Jeremiah 38:1-19")
        assertEquals(0, pvPartial.newChapterIds.size)
        assertEquals(1, pvPartial.partialReferences.size)
        repo.commitDailyUpdate(pvPartial, LocalDate.of(2026, 12, 22))
        assertNull("Partial verse read must NOT mark JER-038 completed!", db.progressDao().getCompletedChapter("JER-038"))
        assertEquals(6, db.progressDao().getOtCompletedCount())
        assertEquals(1, db.progressDao().getAllPartialProgress().size)

        // Add NT chapters and verify OT + NT == Total
        val pvNt = repo.previewDailyUpdate("Matthew 1-2")
        repo.commitDailyUpdate(pvNt, LocalDate.of(2026, 12, 23))
        assertEquals(6, db.progressDao().getOtCompletedCount())
        assertEquals(2, db.progressDao().getNtCompletedCount())
        assertEquals(8, db.progressDao().getTotalCompletedCount())
    }

    @Test
    fun `scenario C backup export wipe and restore preserves everything without duplicates`() = runBlocking {
        // Seed rich data: plan + notes + bookmark + partial + sessions
        val planText = buildPlanDoc(count = 20, completedUpTo = 15)
        val preview = repo.prepareImportPreview("plan.txt", ByteArrayInputStream(planText.toByteArray()))
        val plan = repo.saveImportedPlan(preview, ImportSaveOptions("My Plan"))

        val firstA = repo.getActiveAssignmentsWithProgress().first()
        repo.saveNote("ASSIGNMENT", "My Reflection", "Powerful opening chapters", assignmentId = firstA.assignment.id)
        repo.saveBookmark(1, 1, 1, "In the beginning God created the heaven and the earth.", "GOLD", "Anchor verse")
        repo.commitDailyUpdate(repo.previewDailyUpdate("Jeremiah 38:1-10"), LocalDate.of(2026, 12, 26))
        repo.commitDailyUpdate(repo.previewDailyUpdate("Matthew 1"), LocalDate.of(2026, 12, 27), durationMinutes = 15)

        val expectedOt = db.progressDao().getOtCompletedCount()
        val expectedNt = db.progressDao().getNtCompletedCount()

        // Export encrypted backup
        val out = ByteArrayOutputStream()
        val manifest = repo.exportBackup(out, "test_backup.zip", password = "SecretPassword123")
        val backupBytes = out.toByteArray()
        assertTrue(manifest.isEncrypted)

        // Wrong password MUST fail
        val wrongPw = repo.validateBackup(ByteArrayInputStream(backupBytes), "WrongPass")
        assertTrue(wrongPw is BackupValidationResult.Invalid)

        // Missing password MUST prompt PasswordRequired
        val noPw = repo.validateBackup(ByteArrayInputStream(backupBytes), null)
        assertTrue(noPw is BackupValidationResult.PasswordRequired)

        // Simulate completely new clean phone DB!
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val newDb = WordJourneyDatabase.buildInMemory(ctx)
        val newRepo = WordJourneyRepository(newDb, ctx)
        newRepo.ensureSeedMetadata()

        val valid = newRepo.validateBackup(ByteArrayInputStream(backupBytes), "SecretPassword123")
        assertTrue("Expected Valid backup, got $valid", valid is BackupValidationResult.Valid)
        val validPreview = (valid as BackupValidationResult.Valid).preview
        assertEquals(16, validPreview.nextPendingReadingNumber)

        newRepo.restoreBackup(validPreview, "test_backup.zip", replaceExisting = true)

        assertEquals(expectedOt, newDb.progressDao().getOtCompletedCount())
        assertEquals(expectedNt, newDb.progressDao().getNtCompletedCount())
        assertEquals(1, newDb.annotationDao().getAllNotes().size)
        assertEquals(1, newDb.annotationDao().getAllBookmarks().size)
        assertEquals(1, newDb.progressDao().getAllPartialProgress().size)
        assertEquals(plan.name, newDb.planDao().getActivePlan()?.name)

        // Restore a second time (merge mode) — MUST NOT duplicate!
        val dupCheck = newRepo.validateBackup(ByteArrayInputStream(backupBytes), "SecretPassword123") as BackupValidationResult.Valid
        assertEquals(expectedOt + expectedNt, dupCheck.preview.duplicateCompletedChapterIds.size)
        newRepo.restoreBackup(dupCheck.preview, "test_backup.zip", replaceExisting = false)
        assertEquals(expectedOt + expectedNt, newDb.progressDao().getTotalCompletedCount())
        assertTrue(newRepo.runIntegrityAudit().allPassed)

        newDb.close()
    }

    @Test
    fun `corrupted checksum and incompatible backup version are rejected`() = runBlocking {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(
                """{"formatVersion":${BACKUP_FORMAT_VERSION + 5},"dbSchemaVersion":1,"appVersion":"9.0","createdAtEpochMs":0,"isEncrypted":false,"payloadSha256":"abc","planCount":0,"assignmentCount":0,"completedChapterCount":0,"sessionCount":0,"noteCount":0,"bookmarkCount":0}""".toByteArray()
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("payload.json"))
            zos.write("{}".toByteArray())
            zos.closeEntry()
        }
        val futureRes = BackupEngine.readAndValidateZipBackup(ByteArrayInputStream(baos.toByteArray()))
        assertTrue(futureRes is BackupValidationResult.Invalid)
        assertTrue((futureRes as BackupValidationResult.Invalid).reason.contains("Incompatible"))

        // Tampered payload fails SHA-256 checksum
        val tampered = ByteArrayOutputStream()
        ZipOutputStream(tampered).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(
                """{"formatVersion":1,"dbSchemaVersion":1,"appVersion":"1.0","createdAtEpochMs":0,"isEncrypted":false,"payloadSha256":"0000000000000000000000000000000000000000000000000000000000000000","planCount":0,"assignmentCount":0,"completedChapterCount":0,"sessionCount":0,"noteCount":0,"bookmarkCount":0}""".toByteArray()
            )
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("payload.json"))
            zos.write("{\"plans\":[]}".toByteArray())
            zos.closeEntry()
        }
        val hashRes = BackupEngine.readAndValidateZipBackup(ByteArrayInputStream(tampered.toByteArray()))
        assertTrue(hashRes is BackupValidationResult.Invalid)
        assertTrue((hashRes as BackupValidationResult.Invalid).reason.contains("checksum", ignoreCase = true))
    }

    @Test
    fun `scenario D updating plan preserves notes, extra chapters, and version history`() = runBlocking {
        val v1Doc = buildPlanDoc(count = 20, completedUpTo = 7)
        val pv1 = repo.prepareImportPreview("plan_v1.txt", ByteArrayInputStream(v1Doc.toByteArray()))
        val plan = repo.saveImportedPlan(pv1, ImportSaveOptions("My Plan"))

        // Add note on Reading 1 + extra reading outside plan (Isaiah 53)
        val r1 = repo.getActiveAssignmentsWithProgress().first()
        repo.saveNote("ASSIGNMENT", "Study Note", "Keep this note forever!", assignmentId = r1.assignment.id)
        repo.commitDailyUpdate(repo.previewDailyUpdate("Isaiah 53"), LocalDate.of(2026, 12, 24))

        // Import updated v2 doc through Reading 15
        val v2Doc = buildPlanDoc(count = 20, completedUpTo = 15)
        val pv2 = repo.prepareImportPreview("plan_v2.txt", ByteArrayInputStream(v2Doc.toByteArray()))
        assertNotNull(pv2.planDiff)
        assertEquals(listOf(8, 9, 10, 11, 12, 13, 14, 15), pv2.planDiff!!.newlyCompletedReadingNumbers)

        repo.saveImportedPlan(pv2, ImportSaveOptions("My Plan", updateExistingPlanId = plan.id))

        val versions = db.planDao().getVersionsForPlan(plan.id)
        assertEquals(2, versions.size)
        // Next pending is now Reading 16!
        val next = repo.getActiveAssignmentsWithProgress().first { it.state != AssignmentCompletionState.COMPLETED }
        assertEquals(16, next.assignment.readingNumber)
        // Note and extra chapter Isaiah 53 are PRESERVED!
        assertNotNull(db.progressDao().getCompletedChapter("ISA-053"))
        assertTrue(db.annotationDao().getAllNotes().any { it.content == "Keep this note forever!" })

        // Version rollback works cleanly without losing completed chapters!
        val v1Id = versions.first { it.versionNumber == 1 }.id
        repo.switchPlanVersion(plan.id, v1Id)
        assertEquals(v1Id, db.planDao().getCurrentVersion(plan.id)?.id)
        assertNotNull(db.progressDao().getCompletedChapter("ISA-053"))
    }

    @Test
    fun `editing and deleting historical session recomputes consistency and logs audit entry`() = runBlocking {
        val s = repo.commitDailyUpdate(repo.previewDailyUpdate("Psalms 1-2"), LocalDate.of(2026, 12, 26), durationMinutes = 10)
        assertNotNull(db.sessionDao().getConsistencyForDate("2026-12-26"))

        repo.editSession(s.id, LocalDate.of(2026, 12, 27), 20, "Corrected date")
        assertNull(db.sessionDao().getConsistencyForDate("2026-12-26"))
        assertEquals(20, db.sessionDao().getConsistencyForDate("2026-12-27")?.durationMinutes)

        repo.deleteSession(s.id, revertUniqueChapters = true)
        assertNull(db.sessionDao().getConsistencyForDate("2026-12-27"))
        assertNull(db.progressDao().getCompletedChapter("PSA-001"))
        assertTrue(db.systemDao().getAllAuditLogs().any { it.action == "SESSION_DELETED" })
        assertTrue(repo.runIntegrityAudit().allPassed)
    }
}
