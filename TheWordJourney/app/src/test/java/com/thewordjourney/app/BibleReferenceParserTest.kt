package com.thewordjourney.app

import com.thewordjourney.app.data.model.BibleCanon
import com.thewordjourney.app.data.parser.BibleReferenceParser
import org.junit.Assert.*
import org.junit.Test

class BibleReferenceParserTest {

    @Test
    fun `parses chapter range Jeremiah 35-37 as exactly 3 chapters`() {
        val res = BibleReferenceParser.parse("Jeremiah 35-37")
        assertTrue(res.isSuccess)
        assertEquals(3, res.uniqueFullChapterCount)
        assertEquals(listOf("JER-035", "JER-036", "JER-037"), res.fullChapterCanonicalIds)
        assertFalse(res.hasPartial)
    }

    @Test
    fun `parses comma separated chapters Jeremiah 45,46,47 as 3 chapters`() {
        val res = BibleReferenceParser.parse("Jeremiah 45,46,47")
        assertTrue(res.isSuccess)
        assertEquals(3, res.uniqueFullChapterCount)
        assertEquals(listOf("JER-045", "JER-046", "JER-047"), res.fullChapterCanonicalIds)
    }

    @Test
    fun `parses multiple ranges Jeremiah 35-37, 45-47 as 6 chapters without gaps 38-44`() {
        val res = BibleReferenceParser.parse("Jeremiah 35-37, 45-47")
        assertTrue(res.isSuccess)
        assertEquals(6, res.uniqueFullChapterCount)
        assertEquals(
            listOf("JER-035", "JER-036", "JER-037", "JER-045", "JER-046", "JER-047"),
            res.fullChapterCanonicalIds
        )
        for (skipped in 38..44) {
            assertFalse("JER-%03d must NOT be marked!".format(skipped), res.fullChapterCanonicalIds.contains("JER-%03d".format(skipped)))
        }
    }

    @Test
    fun `parses newline separated references across same book`() {
        val res = BibleReferenceParser.parse("Jeremiah 35-37\nJeremiah 45-47")
        assertTrue(res.isSuccess)
        assertEquals(6, res.uniqueFullChapterCount)
    }

    @Test
    fun `parses semicolon separated references across two books`() {
        val res = BibleReferenceParser.parse("Jeremiah 35-37; Isaiah 1-3")
        assertTrue(res.isSuccess)
        assertEquals(6, res.uniqueFullChapterCount)
        assertEquals(
            listOf("JER-035", "JER-036", "JER-037", "ISA-001", "ISA-002", "ISA-003"),
            res.fullChapterCanonicalIds
        )
    }

    @Test
    fun `parses partial verse range Jeremiah 35_1-19 without counting full chapter`() {
        val verseLookup: (Int, Int) -> Int? = { bookId, ch -> if (bookId == 24 && ch == 35) 19 else null }
        val res = BibleReferenceParser.parse("Jeremiah 35:1-19", verseCountLookup = verseLookup)
        assertTrue(res.isSuccess)
        assertTrue(res.hasPartial)
        assertEquals(0, res.uniqueFullChapterCount)
        assertTrue(res.fullChapterCanonicalIds.isEmpty())
        assertEquals(1, res.partialReferences.size)
        assertEquals(1, res.partialReferences[0].startVerse)
        assertEquals(19, res.partialReferences[0].endVerse)
    }

    @Test
    fun `rejects invalid out-of-range chapter and verse references`() {
        assertFalse(BibleReferenceParser.parse("Genesis 51").isSuccess)
        assertFalse(BibleReferenceParser.parse("Obadiah 2").isSuccess)
        assertFalse(BibleReferenceParser.parse("Jeremiah 40-35").isSuccess)
        assertFalse(BibleReferenceParser.parse("Hezekiah 1").isSuccess)

        val verseLookup: (Int, Int) -> Int? = { bookId, ch -> if (bookId == 43 && ch == 3) 36 else null }
        val badVerse = BibleReferenceParser.parse("John 3:99", verseCountLookup = verseLookup)
        assertFalse(badVerse.isSuccess)
        assertTrue(badVerse.issues.any { it.message.contains("36") })
    }

    @Test
    fun `flags ambiguous numbered book names without ordinal`() {
        val res = BibleReferenceParser.parse("Sam 1")
        assertFalse(res.isSuccess)
        assertTrue(res.issues.any { it.isAmbiguous })
    }

    @Test
    fun `handles real-world typos and formatting quirks from original reading plan`() {
        assertEquals(listOf("GEN-001", "GEN-002", "GEN-003"), BibleReferenceParser.parse("Genisis 1,2,3").fullChapterCanonicalIds)
        assertEquals(listOf("MAT-001"), BibleReferenceParser.parse("Mathew 1").fullChapterCanonicalIds)
        assertEquals(listOf("ROM-001"), BibleReferenceParser.parse("Roman's 1").fullChapterCanonicalIds)
        assertEquals(listOf("HEB-001", "HEB-002", "HEB-003"), BibleReferenceParser.parse("Hebrew 1-3").fullChapterCanonicalIds)
        assertEquals(listOf("1CO-014"), BibleReferenceParser.parse("1 Corinthians14").fullChapterCanonicalIds)
        assertEquals(listOf("JOS-001", "JOS-002", "JOS-003"), BibleReferenceParser.parse("Joshua 1,2 3").fullChapterCanonicalIds)
        assertEquals(listOf("1CH-003", "1CH-004", "1CH-005"), BibleReferenceParser.parse("1 Chronicles: 3, 4, 5").fullChapterCanonicalIds)
        assertEquals(listOf("1CH-006", "1CH-007", "1CH-008"), BibleReferenceParser.parse("\u200B1 Chronicles 6, 7, 8  ").fullChapterCanonicalIds)
        assertEquals(listOf("JER-006", "JER-007", "JER-008", "JER-009", "JER-010"), BibleReferenceParser.parse("* Jeremiah 6–10").fullChapterCanonicalIds)
        assertEquals(listOf("EZR-004", "EZR-005", "EZR-006", "ECC-005"), BibleReferenceParser.parse("Ezra 4, 5, 6        Ecclesiastes 5").fullChapterCanonicalIds)
    }

    @Test
    fun `canonical chapter totals equal 929 OT and 260 NT and 1189 total`() {
        val ot = BibleCanon.BOOKS.filter { it.testament == "OT" }.sumOf { it.chapterCount }
        val nt = BibleCanon.BOOKS.filter { it.testament == "NT" }.sumOf { it.chapterCount }
        assertEquals(39, BibleCanon.BOOKS.count { it.testament == "OT" })
        assertEquals(27, BibleCanon.BOOKS.count { it.testament == "NT" })
        assertEquals(929, ot)
        assertEquals(260, nt)
        assertEquals(1189, ot + nt)
    }
}
