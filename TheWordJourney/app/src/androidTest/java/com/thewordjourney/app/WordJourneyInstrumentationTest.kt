package com.thewordjourney.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.thewordjourney.app.data.db.WordJourneyDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-device / emulator instrumentation test suite.
 * Run with: ./gradlew connectedDebugAndroidTest
 */
@RunWith(AndroidJUnit4::class)
class WordJourneyInstrumentationTest {

    @Test
    fun appUsesExpectedPackageAndBundlesCompleteOfflineKjv() = runBlocking {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.thewordjourney.app", appContext.packageName)

        val db = WordJourneyDatabase.getInstance(appContext)
        assertEquals(66, db.bibleDao().countBooks())
        assertEquals(1189, db.bibleDao().countChapters())
        assertEquals(31102, db.bibleDao().countVerses())
        assertTrue(db.bibleDao().getVerse("JHN-003", 16)?.text?.contains("only begotten Son") == true)
    }
}
