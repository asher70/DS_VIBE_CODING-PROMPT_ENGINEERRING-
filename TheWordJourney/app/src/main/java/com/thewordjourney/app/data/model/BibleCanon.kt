package com.thewordjourney.app.data.model

import com.thewordjourney.app.data.db.BibleBook
import com.thewordjourney.app.data.db.BibleChapter

/**
 * Authoritative 66-book Protestant canon metadata (39 OT = 929 chapters, 27 NT = 260 chapters, Total = 1,189 chapters).
 * Includes standard abbreviations and real-world misspellings found in personal Word reading logs.
 */
object BibleCanon {
    const val OT_TOTAL_CHAPTERS = 929
    const val NT_TOTAL_CHAPTERS = 260
    const val BIBLE_TOTAL_CHAPTERS = 1189
    const val OT_BOOK_COUNT = 39
    const val NT_BOOK_COUNT = 27

    data class BookMeta(
        val id: Int,
        val code: String,
        val name: String,
        val testament: String,
        val chapterCount: Int,
        val abbreviation: String,
        val aliases: List<String>
    )

    val BOOKS: List<BookMeta> = listOf(
        // Old Testament (39 books, 929 chapters)
        BookMeta(1, "GEN", "Genesis", "OT", 50, "Gen", listOf("gen", "ge", "gn", "genisis", "geneses")),
        BookMeta(2, "EXO", "Exodus", "OT", 40, "Exod", listOf("exod", "ex", "exo", "exodus")),
        BookMeta(3, "LEV", "Leviticus", "OT", 27, "Lev", listOf("lev", "le", "lv", "levit")),
        BookMeta(4, "NUM", "Numbers", "OT", 36, "Num", listOf("num", "nu", "nm", "nb", "numb")),
        BookMeta(5, "DEU", "Deuteronomy", "OT", 34, "Deut", listOf("deut", "de", "dt", "deuteron")),
        BookMeta(6, "JOS", "Joshua", "OT", 24, "Josh", listOf("josh", "jos", "jsh")),
        BookMeta(7, "JDG", "Judges", "OT", 21, "Judg", listOf("judg", "jdg", "jg", "jdgs", "judge")),
        BookMeta(8, "RUT", "Ruth", "OT", 4, "Ruth", listOf("ruth", "rth", "ru")),
        BookMeta(9, "1SA", "1 Samuel", "OT", 31, "1Sam", listOf("1 samuel", "1samuel", "1 sam", "1sam", "1 sa", "1sa", "1st samuel", "i samuel", "i sam", "first samuel")),
        BookMeta(10, "2SA", "2 Samuel", "OT", 24, "2Sam", listOf("2 samuel", "2samuel", "2 sam", "2sam", "2 sa", "2sa", "2nd samuel", "ii samuel", "ii sam", "second samuel")),
        BookMeta(11, "1KI", "1 Kings", "OT", 22, "1Kgs", listOf("1 kings", "1kings", "1 kgs", "1kgs", "1 ki", "1ki", "1 king", "1st kings", "i kings", "first kings")),
        BookMeta(12, "2KI", "2 Kings", "OT", 25, "2Kgs", listOf("2 kings", "2kings", "2 kgs", "2kgs", "2 ki", "2ki", "2 king", "2nd kings", "ii kings", "second kings")),
        BookMeta(13, "1CH", "1 Chronicles", "OT", 29, "1Chr", listOf("1 chronicles", "1chronicles", "1 chron", "1chron", "1 chr", "1chr", "1 ch", "1ch", "1st chronicles", "i chronicles", "first chronicles")),
        BookMeta(14, "2CH", "2 Chronicles", "OT", 36, "2Chr", listOf("2 chronicles", "2chronicles", "2 chron", "2chron", "2 chr", "2chr", "2 ch", "2ch", "2nd chronicles", "ii chronicles", "second chronicles")),
        BookMeta(15, "EZR", "Ezra", "OT", 10, "Ezra", listOf("ezra", "ezr", "ez")),
        BookMeta(16, "NEH", "Nehemiah", "OT", 13, "Neh", listOf("nehemiah", "neh", "ne")),
        BookMeta(17, "EST", "Esther", "OT", 10, "Esth", listOf("esther", "esth", "est", "es")),
        BookMeta(18, "JOB", "Job", "OT", 42, "Job", listOf("job", "jb")),
        BookMeta(19, "PSA", "Psalms", "OT", 150, "Ps", listOf("psalms", "psalm", "psa", "ps", "pslm", "psm", "pslms")),
        BookMeta(20, "PRO", "Proverbs", "OT", 31, "Prov", listOf("proverbs", "proverb", "prov", "pro", "prv", "pr")),
        BookMeta(21, "ECC", "Ecclesiastes", "OT", 12, "Eccl", listOf("ecclesiastes", "eccl", "ecc", "eccles", "ec", "qoh")),
        BookMeta(22, "SNG", "Song of Solomon", "OT", 8, "Song", listOf("song of solomon", "song of songs", "songs of solomon", "song", "sos", "cant", "canticles")),
        BookMeta(23, "ISA", "Isaiah", "OT", 66, "Isa", listOf("isaiah", "isa", "is")),
        BookMeta(24, "JER", "Jeremiah", "OT", 52, "Jer", listOf("jeremiah", "jer", "je", "jr", "jerem")),
        BookMeta(25, "LAM", "Lamentations", "OT", 5, "Lam", listOf("lamentations", "lam", "la")),
        BookMeta(26, "EZK", "Ezekiel", "OT", 48, "Ezek", listOf("ezekiel", "ezek", "eze", "ezk")),
        BookMeta(27, "DAN", "Daniel", "OT", 12, "Dan", listOf("daniel", "dan", "da", "dn")),
        BookMeta(28, "HOS", "Hosea", "OT", 14, "Hos", listOf("hosea", "hos", "ho")),
        BookMeta(29, "JOL", "Joel", "OT", 3, "Joel", listOf("joel", "joe", "jl")),
        BookMeta(30, "AMO", "Amos", "OT", 9, "Amos", listOf("amos", "am")),
        BookMeta(31, "OBA", "Obadiah", "OT", 1, "Obad", listOf("obadiah", "obad", "ob")),
        BookMeta(32, "JON", "Jonah", "OT", 4, "Jonah", listOf("jonah", "jon", "jnh")),
        BookMeta(33, "MIC", "Micah", "OT", 7, "Mic", listOf("micah", "mic", "mc")),
        BookMeta(34, "NAM", "Nahum", "OT", 3, "Nah", listOf("nahum", "nah", "na")),
        BookMeta(35, "HAB", "Habakkuk", "OT", 3, "Hab", listOf("habakkuk", "hab", "hb", "habakuk")),
        BookMeta(36, "ZEP", "Zephaniah", "OT", 3, "Zeph", listOf("zephaniah", "zeph", "zep", "zp")),
        BookMeta(37, "HAG", "Haggai", "OT", 2, "Hag", listOf("haggai", "hag", "hg")),
        BookMeta(38, "ZEC", "Zechariah", "OT", 14, "Zech", listOf("zechariah", "zech", "zec", "zc")),
        BookMeta(39, "MAL", "Malachi", "OT", 4, "Mal", listOf("malachi", "mal", "ml")),
        // New Testament (27 books, 260 chapters)
        BookMeta(40, "MAT", "Matthew", "NT", 28, "Matt", listOf("matthew", "mathew", "matt", "mat", "mt")),
        BookMeta(41, "MRK", "Mark", "NT", 16, "Mark", listOf("mark", "mrk", "mk", "mr")),
        BookMeta(42, "LUK", "Luke", "NT", 24, "Luke", listOf("luke", "luk", "lk")),
        BookMeta(43, "JHN", "John", "NT", 21, "John", listOf("john", "jhn", "jn")),
        BookMeta(44, "ACT", "Acts", "NT", 28, "Acts", listOf("acts", "act", "ac")),
        BookMeta(45, "ROM", "Romans", "NT", 16, "Rom", listOf("romans", "roman's", "romans'", "roman", "rom", "ro", "rm")),
        BookMeta(46, "1CO", "1 Corinthians", "NT", 16, "1Cor", listOf("1 corinthians", "1corinthians", "1 cor", "1cor", "1 co", "1co", "1st corinthians", "i corinthians", "first corinthians")),
        BookMeta(47, "2CO", "2 Corinthians", "NT", 13, "2Cor", listOf("2 corinthians", "2corinthians", "2 cor", "2cor", "2 co", "2co", "2nd corinthians", "ii corinthians", "second corinthians")),
        BookMeta(48, "GAL", "Galatians", "NT", 6, "Gal", listOf("galatians", "gal", "ga")),
        BookMeta(49, "EPH", "Ephesians", "NT", 6, "Eph", listOf("ephesians", "eph", "ephes")),
        BookMeta(50, "PHP", "Philippians", "NT", 4, "Phil", listOf("philippians", "phil", "php", "pp", "phillippians")),
        BookMeta(51, "COL", "Colossians", "NT", 4, "Col", listOf("colossians", "col", "co")),
        BookMeta(52, "1TH", "1 Thessalonians", "NT", 5, "1Thess", listOf("1 thessalonians", "1thessalonians", "1 thess", "1thess", "1 thes", "1thes", "1 th", "1th", "1st thessalonians", "i thessalonians")),
        BookMeta(53, "2TH", "2 Thessalonians", "NT", 3, "2Thess", listOf("2 thessalonians", "2thessalonians", "2 thess", "2thess", "2 thes", "2thes", "2 th", "2th", "2nd thessalonians", "ii thessalonians")),
        BookMeta(54, "1TI", "1 Timothy", "NT", 6, "1Tim", listOf("1 timothy", "1timothy", "1 tim", "1tim", "1 ti", "1ti", "1st timothy", "i timothy")),
        BookMeta(55, "2TI", "2 Timothy", "NT", 4, "2Tim", listOf("2 timothy", "2timothy", "2 tim", "2tim", "2 ti", "2ti", "2nd timothy", "ii timothy")),
        BookMeta(56, "TIT", "Titus", "NT", 3, "Titus", listOf("titus", "tit", "ti")),
        BookMeta(57, "PHM", "Philemon", "NT", 1, "Phlm", listOf("philemon", "philem", "phlm", "phm")),
        BookMeta(58, "HEB", "Hebrews", "NT", 13, "Heb", listOf("hebrews", "hebrew", "heb", "he")),
        BookMeta(59, "JAS", "James", "NT", 5, "Jas", listOf("james", "jas", "jm")),
        BookMeta(60, "1PE", "1 Peter", "NT", 5, "1Pet", listOf("1 peter", "1peter", "1 pet", "1pet", "1 pe", "1pe", "1 pt", "1st peter", "i peter")),
        BookMeta(61, "2PE", "2 Peter", "NT", 3, "2Pet", listOf("2 peter", "2peter", "2 pet", "2pet", "2 pe", "2pe", "2 pt", "2nd peter", "ii peter")),
        BookMeta(62, "1JN", "1 John", "NT", 5, "1John", listOf("1 john", "1john", "1 jhn", "1jhn", "1 jn", "1jn", "1st john", "i john")),
        BookMeta(63, "2JN", "2 John", "NT", 1, "2John", listOf("2 john", "2john", "2 jhn", "2jhn", "2 jn", "2jn", "2nd john", "ii john")),
        BookMeta(64, "3JN", "3 John", "NT", 1, "3John", listOf("3 john", "3john", "3 jhn", "3jhn", "3 jn", "3jn", "3rd john", "iii john")),
        BookMeta(65, "JUD", "Jude", "NT", 1, "Jude", listOf("jude", "jud", "jd")),
        BookMeta(66, "REV", "Revelation", "NT", 22, "Rev", listOf("revelation", "revelations", "rev", "re", "apoc"))
    )

    private val byId: Map<Int, BookMeta> = BOOKS.associateBy { it.id }
    private val byCode: Map<String, BookMeta> = BOOKS.associateBy { it.code }
    private val aliasMap: Map<String, BookMeta> = buildMap {
        for (book in BOOKS) {
            put(normalizeKey(book.name), book)
            put(normalizeKey(book.abbreviation), book)
            put(normalizeKey(book.code), book)
            for (a in book.aliases) {
                put(normalizeKey(a), book)
                // Also store with apostrophe stripped directly for Roman's -> romans
                put(a.lowercase().replace("'", "").replace(".", "").replace(Regex("\\s+"), " ").trim(), book)
            }
        }
    }

    /** Sorted longest-first for greedy token matching inside lines containing multiple books. */
    val allSearchTermsLongestFirst: List<Pair<String, BookMeta>> = buildList {
        val seen = mutableSetOf<String>()
        for (book in BOOKS) {
            val candidates = listOf(book.name, book.abbreviation) + book.aliases
            for (c in candidates) {
                val lowered = c.lowercase().trim()
                if (seen.add(lowered)) {
                    add(lowered to book)
                }
            }
        }
    }.sortedByDescending { it.first.length }

    private fun normalizeKey(raw: String): String {
        return raw.lowercase()
            .replace("\u2019", "'")
            .replace("'", "")
            .replace(".", "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun getById(id: Int): BookMeta = byId.getValue(id)
    fun findById(id: Int): BookMeta? = byId[id]
    fun findByCode(code: String): BookMeta? = byCode[code.uppercase()]

    fun findByNameOrAlias(raw: String): BookMeta? {
        val normalized = normalizeKey(raw)
        aliasMap[normalized]?.let { return it }
        val compact = normalized.replace(" ", "")
        return aliasMap.entries.firstOrNull { it.key.replace(" ", "") == compact }?.value
    }

    fun chapterCanonicalId(bookId: Int, chapterNumber: Int): String {
        val code = getById(bookId).code
        return "%s-%03d".format(code, chapterNumber)
    }

    fun chapterCanonicalId(code: String, chapterNumber: Int): String {
        return "%s-%03d".format(code.uppercase(), chapterNumber)
    }

    fun formatChapterListCompact(bookName: String, chapters: List<Int>): String {
        if (chapters.isEmpty()) return bookName
        val sorted = chapters.distinct().sorted()
        val ranges = mutableListOf<String>()
        var start = sorted.first()
        var prev = start
        for (i in 1 until sorted.size) {
            val cur = sorted[i]
            if (cur == prev + 1) {
                prev = cur
            } else {
                ranges.add(if (start == prev) "$start" else "$start–$prev")
                start = cur
                prev = cur
            }
        }
        ranges.add(if (start == prev) "$start" else "$start–$prev")
        return "$bookName ${ranges.joinToString(", ")}"
    }

    fun toBibleBookEntities(): List<BibleBook> = BOOKS.map {
        BibleBook(
            id = it.id,
            canonicalCode = it.code,
            name = it.name,
            testament = it.testament,
            chapterCount = it.chapterCount,
            bookOrder = it.id,
            abbreviation = it.abbreviation
        )
    }

    fun toBibleChapterEntities(verseCountLookup: Map<String, Int> = emptyMap()): List<BibleChapter> =
        BOOKS.flatMap { book ->
            (1..book.chapterCount).map { ch ->
                val cid = chapterCanonicalId(book.code, ch)
                BibleChapter(
                    canonicalId = cid,
                    bookId = book.id,
                    chapterNumber = ch,
                    testament = book.testament,
                    verseCount = verseCountLookup[cid] ?: 0
                )
            }
        }
}
