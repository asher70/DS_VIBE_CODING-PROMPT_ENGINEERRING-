package com.thewordjourney.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.thewordjourney.app.data.db.WordJourneyDatabase
import com.thewordjourney.app.data.repository.WordJourneyRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class UiNavigationComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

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

    @Test
    fun `navigates cleanly across all 5 bottom tabs and Update Today screen`() {
        composeRule.setContent {
            TheWordJourneyRoot(repo = repo)
        }
        composeRule.waitForIdle()

        // Home dashboard renders brand header & primary CTA
        composeRule.onNodeWithText("THE WORD JOURNEY").assertIsDisplayed()
        composeRule.onNodeWithText("UPDATE TODAY'S READING").assertIsDisplayed()

        // Navigate across bottom tabs
        composeRule.onNodeWithText("Bible").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("KJV Offline Bible").assertIsDisplayed()

        composeRule.onNodeWithText("My Plan").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Import Your Reading Plan").assertIsDisplayed()

        composeRule.onNodeWithText("Progress").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Old Testament").assertIsDisplayed()

        composeRule.onNodeWithText("History").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("History & Consistency").assertIsDisplayed()

        // Back to Home and open Daily Update screen
        composeRule.onNodeWithText("Home").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("UPDATE TODAY'S READING").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Update Today's Reading").assertIsDisplayed()
    }

    @Test
    fun `bible reader exposes read aloud controls on top bar and verse dialog`() {
        runBlocking {
            val sampleVerse = com.thewordjourney.app.data.db.BibleVerse(
                id = 43_003_016,
                chapterCanonicalId = "JHN-003",
                bookId = 43,
                chapterNumber = 3,
                verseNumber = 16,
                text = "For God so loved the world, that he gave his only begotten Son."
            )
            db.bibleDao().insertVerses(listOf(sampleVerse))
        }

        composeRule.setContent {
            com.thewordjourney.app.ui.theme.TheWordJourneyTheme {
                com.thewordjourney.app.ui.screens.BibleReaderScreen(
                    initialBookId = 43,
                    initialChapter = 3,
                    chapterSequenceCsv = "",
                    settings = com.thewordjourney.app.data.db.UserSettings(id = 1),
                    loadVerses = { b, c -> db.bibleDao().getVerses(b, c) },
                    observeBookmarks = { cid -> repo.observeBookmarksForChapter(cid) },
                    observeNotes = { cid -> repo.observeNotesForChapter(cid) },
                    isChapterCompleted = { false },
                    onMarkChapterRead = { _, _ -> },
                    onSaveBookmark = { _, _, _, _, _, _ -> },
                    onRemoveBookmark = { _, _ -> },
                    onSaveNote = { _, _, _, _, _ -> },
                    onUpdateSettings = {},
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("John 3").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Read Chapter Aloud").assertIsDisplayed()

        // Tap verse to open Verse Actions Bottom Sheet and verify Read Aloud / From Here buttons
        composeRule.onNodeWithText("For God so loved the world", substring = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Read Aloud").assertIsDisplayed()
        composeRule.onNodeWithText("From Here").assertIsDisplayed()
    }
}
