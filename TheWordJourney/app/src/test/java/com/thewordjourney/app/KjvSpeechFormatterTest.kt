package com.thewordjourney.app

import com.thewordjourney.app.audio.KjvSpeechFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

class KjvSpeechFormatterTest {

    @Test
    fun `formats verse with full book chapter and verse announcement`() {
        val text = KjvSpeechFormatter.formatVerse(
            bookName = "John",
            chapterNumber = 3,
            verseNumber = 16,
            verseText = "  For God so loved the world.  ",
            includeBookAndChapter = true
        )
        assertEquals("John, chapter 3, verse 16. For God so loved the world.", text)
    }

    @Test
    fun `formats continuation verse without repeating book and chapter`() {
        val text = KjvSpeechFormatter.formatVerse(
            bookName = "John",
            chapterNumber = 3,
            verseNumber = 17,
            verseText = "For God sent not his Son into the world to condemn the world.",
            includeBookAndChapter = false
        )
        assertEquals("Verse 17. For God sent not his Son into the world to condemn the world.", text)
    }

    @Test
    fun `cycles speech rates smoothly`() {
        assertEquals(1.0f, KjvSpeechFormatter.nextRate(0.8f), 0.001f)
        assertEquals(1.2f, KjvSpeechFormatter.nextRate(1.0f), 0.001f)
        assertEquals(1.5f, KjvSpeechFormatter.nextRate(1.2f), 0.001f)
        assertEquals(0.8f, KjvSpeechFormatter.nextRate(1.5f), 0.001f)
        assertEquals(1.0f, KjvSpeechFormatter.nextRate(1.75f), 0.001f)
    }
}
