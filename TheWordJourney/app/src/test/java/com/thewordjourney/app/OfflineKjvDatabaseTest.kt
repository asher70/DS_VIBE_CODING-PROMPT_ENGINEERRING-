package com.thewordjourney.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thewordjourney.app.data.db.WordJourneyDatabase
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
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OfflineKjvDatabaseTest {

    private lateinit var db: WordJourneyDatabase
    private lateinit var repo: WordJourneyRepository

    @Before
    fun setup() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Force fresh prepackaged asset copy in a uniquely named DB file
        val dbName = "kjv_asset_test_${System.nanoTime()}.db"
        db = Room.databaseBuilder(ctx, WordJourneyDatabase::class.java, dbName)
            .createFromAsset(WordJourneyDatabase.SEED_ASSET_PATH)
            .allowMainThreadQueries()
            .build()
        repo = WordJourneyRepository(db, ctx)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `prepackaged offline KJV database has exact canonical counts and authentic wording`() = runBlocking {
        assertEquals(66, db.bibleDao().countBooks())
        assertEquals(1189, db.bibleDao().countChapters())
        assertEquals(31102, db.bibleDao().countVerses())

        val chapters = db.bibleDao().getAllChapters()
        assertEquals(929, chapters.count { it.testament == "OT" })
        assertEquals(260, chapters.count { it.testament == "NT" })

        val gen1_1 = db.bibleDao().getVerse("GEN-001", 1)
        assertEquals("In the beginning God created the heaven and the earth.", gen1_1?.text)

        val jer35_1 = db.bibleDao().getVerse("JER-035", 1)
        assertTrue(jer35_1?.text?.contains("Rechabites") == true || jer35_1?.text?.contains("Jehoiakim") == true)

        val john3_16 = db.bibleDao().getVerse("JHN-003", 16)
        assertEquals(
            "For God so loved the world, that he gave his only begotten Son, that whosoever believeth in him should not perish, but have everlasting life.",
            john3_16?.text
        )

        val rev22_21 = db.bibleDao().getVerse("REV-022", 21)
        assertEquals("The grace of our Lord Jesus Christ be with you all. Amen.", rev22_21?.text)

        // Offline search works without network
        val searchHits = repo.searchVerses("good shepherd")
        assertTrue(searchHits.isNotEmpty())
        assertTrue(searchHits.any { it.bookId == 43 && it.chapterNumber == 10 })

        // Integrity audit passes completely on fresh prepackaged DB
        val report = repo.runIntegrityAudit()
        assertTrue("Integrity report failed: ${report.items.filter { !it.passed }}", report.allPassed)
    }

    @Test
    fun `verse of the day prioritizes todays reading assignment from local KJV DB`() = runBlocking {
        val doc = "Reading 1: Jeremiah 35-37\n"
        val pv = repo.prepareImportPreview("test.txt", ByteArrayInputStream(doc.toByteArray()))
        repo.saveImportedPlan(pv, ImportSaveOptions("Test"))

        val votd = repo.getVerseOfTheDay(LocalDate.of(2026, 12, 28))
        assertNotNull(votd)
        assertTrue("Should prioritize today's assignment", votd!!.fromTodaysReading)
        assertEquals("Jeremiah", votd.bookName)
        assertTrue(votd.chapterNumber in 35..37)
        assertTrue(votd.text.isNotBlank())
    }
}
