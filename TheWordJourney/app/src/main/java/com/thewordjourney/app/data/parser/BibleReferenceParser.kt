package com.thewordjourney.app.data.parser

import com.thewordjourney.app.data.model.BibleCanon

/**
 * Represents a single parsed scripture segment.
 * When [startVerse] != null, it is a PARTIAL chapter reference and MUST NOT count as a completed chapter.
 */
data class ParsedReference(
    val book: BibleCanon.BookMeta,
    val startChapter: Int,
    val endChapter: Int,
    val startVerse: Int? = null,
    val endVerse: Int? = null,
    val rawText: String
) {
    val isPartial: Boolean get() = startVerse != null

    val chapterNumbers: List<Int>
        get() = if (isPartial) emptyList() else (startChapter..endChapter).toList()

    val canonicalChapterIds: List<String>
        get() = if (isPartial) emptyList() else chapterNumbers.map { BibleCanon.chapterCanonicalId(book.code, it) }

    val targetChapterCanonicalId: String
        get() = BibleCanon.chapterCanonicalId(book.code, startChapter)

    fun formatDisplay(): String {
        return if (isPartial) {
            val v = if (endVerse == null || endVerse == startVerse) "$startVerse" else "$startVerse–$endVerse"
            "${book.name} $startChapter:$v"
        } else if (startChapter == endChapter) {
            "${book.name} $startChapter"
        } else {
            "${book.name} $startChapter–$endChapter"
        }
    }
}

data class ParseIssue(
    val rawFragment: String,
    val message: String,
    val isAmbiguous: Boolean = false
)

data class ParseResult(
    val references: List<ParsedReference>,
    val issues: List<ParseIssue>,
    val lastBookUsed: BibleCanon.BookMeta? = null
) {
    val isSuccess: Boolean get() = issues.isEmpty() && references.isNotEmpty()
    val hasPartial: Boolean get() = references.any { it.isPartial }

    val fullChapterCanonicalIds: List<String>
        get() = references.flatMap { it.canonicalChapterIds }.distinct()

    val uniqueFullChapterCount: Int
        get() = fullChapterCanonicalIds.size

    val partialReferences: List<ParsedReference>
        get() = references.filter { it.isPartial }

    fun compactSummary(): String {
        val grouped = linkedMapOf<Int, MutableList<Int>>()
        val partials = mutableListOf<String>()
        for (ref in references) {
            if (ref.isPartial) {
                partials.add(ref.formatDisplay())
            } else {
                grouped.getOrPut(ref.book.id) { mutableListOf() }.addAll(ref.chapterNumbers)
            }
        }
        val parts = mutableListOf<String>()
        for ((bookId, chs) in grouped) {
            parts.add(BibleCanon.formatChapterListCompact(BibleCanon.getById(bookId).name, chs))
        }
        parts.addAll(partials)
        return parts.joinToString("; ")
    }
}

/**
 * Reliable, offline Bible reference parser validated against all 66 canonical books,
 * their exact chapter counts, and optional KJV verse counts.
 */
object BibleReferenceParser {

    // Match book names with boundary checking: allow glued digits like "1 Corinthians14"
    // but avoid matching short words like "is", "am", "job", "acts", "he", "re", "in" inside other words.
    private val bookTokenRegex: Regex by lazy {
        val pattern = BibleCanon.allSearchTermsLongestFirst.joinToString("|") { (term, _) ->
            Regex.escape(term)
        }
        Regex("(?<![a-zA-Z])($pattern)(?=\\s|:|$|\\d|,|;|\\.|\\(|-|–|—)", RegexOption.IGNORE_CASE)
    }

    private val fullWordOnlyAmbiguousShort = setOf(
        "is", "in", "am", "he", "re", "de", "la", "da", "ho", "jo", "ob", "na", "ti", "ac",
        "ex", "nu", "dt", "gn", "ge", "le", "lv", "nm", "nb", "jg", "ru", "ez", "ne", "es",
        "jb", "ps", "pr", "ec", "je", "jr", "dn", "jl", "mc", "hb", "zp", "hg", "zc", "ml",
        "mt", "mk", "mr", "lk", "jn", "ro", "rm", "ga", "pp", "co", "jm", "jd"
    )

    private val ambiguousNumberedBooks = mapOf(
        "samuel" to listOf("1 Samuel", "2 Samuel"),
        "sam" to listOf("1 Samuel", "2 Samuel"),
        "kings" to listOf("1 Kings", "2 Kings"),
        "kgs" to listOf("1 Kings", "2 Kings"),
        "chronicles" to listOf("1 Chronicles", "2 Chronicles"),
        "chron" to listOf("1 Chronicles", "2 Chronicles"),
        "chr" to listOf("1 Chronicles", "2 Chronicles"),
        "corinthians" to listOf("1 Corinthians", "2 Corinthians"),
        "cor" to listOf("1 Corinthians", "2 Corinthians"),
        "thessalonians" to listOf("1 Thessalonians", "2 Thessalonians"),
        "thess" to listOf("1 Thessalonians", "2 Thessalonians"),
        "thes" to listOf("1 Thessalonians", "2 Thessalonians"),
        "timothy" to listOf("1 Timothy", "2 Timothy"),
        "tim" to listOf("1 Timothy", "2 Timothy"),
        "peter" to listOf("1 Peter", "2 Peter"),
        "pet" to listOf("1 Peter", "2 Peter")
    )

    private val chapterOrVerseRegex = Regex(
        """^\s*(\d+)(?:\s*:\s*(\d+)(?:\s*-\s*(\d+))?|\s*-\s*(\d+))?\s*$"""
    )

    /**
     * Parses free-form user input or document lines.
     * Supports multiple lines, semicolons, comma-separated chapters, multiple ranges,
     * partial verse ranges (e.g., Jeremiah 35:1-19), and optional [continuationBook] for
     * document lines that list bare chapter numbers under a preceding book heading.
     */
    fun parse(
        input: String,
        verseCountLookup: ((bookId: Int, chapterNumber: Int) -> Int?)? = null,
        continuationBook: BibleCanon.BookMeta? = null,
        allowLooseShortCodes: Boolean = false
    ): ParseResult {
        val cleanedInput = normalizeText(input)
        if (cleanedInput.isBlank()) {
            return ParseResult(emptyList(), listOf(ParseIssue(input, "Please enter a Bible reference.")))
        }

        val allRefs = mutableListOf<ParsedReference>()
        val allIssues = mutableListOf<ParseIssue>()
        var lastBook: BibleCanon.BookMeta? = continuationBook

        // Split on newlines and semicolons first
        val lines = cleanedInput.split(Regex("[\\r\\n;]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        for (line in lines) {
            val lineResult = parseSingleSegmentLine(line, lastBook, verseCountLookup, allowLooseShortCodes)
            allRefs.addAll(lineResult.references)
            allIssues.addAll(lineResult.issues)
            if (lineResult.lastBookUsed != null) {
                lastBook = lineResult.lastBookUsed
            }
        }

        return ParseResult(allRefs, allIssues, lastBook)
    }

    private fun normalizeText(raw: String): String {
        return raw
            .replace("\u200B", "") // zero-width space (present in user's real docx!)
            .replace("\uFEFF", "") // BOM
            .replace("\u00A0", " ") // NBSP
            .replace("\u2013", "-") // en-dash
            .replace("\u2014", "-") // em-dash
            .replace("\u2012", "-") // figure dash
            .replace("\u2019", "'") // smart apostrophe
            .replace(Regex("\\s+to\\s+", RegexOption.IGNORE_CASE), "-")
            .replace("*", " ")
            .replace(Regex("^[\\s•\\-–—·☑✓✔✅☐\\[\\]xX✓]+(?=\\s*[0-9A-Za-z])"), "")
            .trim()
    }

    private fun parseSingleSegmentLine(
        line: String,
        initialBook: BibleCanon.BookMeta?,
        verseCountLookup: ((Int, Int) -> Int?)?,
        allowLooseShortCodes: Boolean
    ): ParseResult {
        val refs = mutableListOf<ParsedReference>()
        val issues = mutableListOf<ParseIssue>()
        var activeBook = initialBook

        // Check if the line is pure continuation numbers/ranges (e.g., "76,77,78,79,80" or "91-95")
        if (line.matches(Regex("^[\\d,\\s\\-:]+$"))) {
            if (activeBook == null) {
                return ParseResult(emptyList(), listOf(ParseIssue(line, "Missing Bible book name before '$line'.")), null)
            }
            val parsed = parseChapterTail(activeBook, line, verseCountLookup, line)
            return ParseResult(parsed.first, parsed.second, activeBook)
        }

        // Check for standalone ambiguous numbered book prefix without 1/2/3 (e.g. "Sam 1", "Kings 2", "Cor 5")
        val ambiguousMatch = Regex("^([A-Za-z]+)\\s*:?\\s*\\d+").find(line)
        if (ambiguousMatch != null) {
            val word = ambiguousMatch.groupValues[1].lowercase()
            val candidates = ambiguousNumberedBooks[word]
            if (candidates != null) {
                return ParseResult(
                    emptyList(),
                    listOf(
                        ParseIssue(
                            line,
                            "Ambiguous book name '${ambiguousMatch.groupValues[1]}'. Did you mean ${candidates.joinToString(" or ")}?",
                            isAmbiguous = true
                        )
                    ),
                    activeBook
                )
            }
        }

        // Find all book occurrences inside the line (handles "Ezra 4, 5, 6   Ecclesiastes 5" and "1 Corinthians14")
        val matches = findValidBookMatches(line, allowLooseShortCodes)
        if (matches.isEmpty()) {
            return ParseResult(
                emptyList(),
                listOf(ParseIssue(line, "Could not recognize a Bible book in '$line'.")),
                activeBook
            )
        }

        // Reject unrecognized leading text before the first book (e.g., "Hezekiah 1, Genesis 1")
        val leading = line.substring(0, matches.first().range.first).trim().trimEnd(',', ':', ' ')
        if (leading.isNotEmpty() && !leading.matches(Regex("^[\\d.\\s)\\]]+$"))) {
            if (leading.matches(Regex("^[\\d,\\s\\-:]+$")) && activeBook != null) {
                val (r, iss) = parseChapterTail(activeBook, leading, verseCountLookup, leading)
                refs.addAll(r)
                issues.addAll(iss)
            } else {
                issues.add(ParseIssue(leading, "Unrecognized Bible book or text: '$leading'."))
            }
        }

        for (i in matches.indices) {
            val match = matches[i]
            val book = match.book
            activeBook = book
            val tailStart = match.range.last + 1
            val tailEnd = if (i + 1 < matches.size) matches[i + 1].range.first else line.length
            val tail = line.substring(tailStart, tailEnd)
                .trim()
                .removePrefix(":")
                .removePrefix(".")
                .trim()

            // A book name alone with no chapters on a line (e.g. "Psalms" followed by continuation lines)
            if (tail.isEmpty()) {
                continue
            }

            // Detect trailing unrecognized alphabetic words inside tail (e.g., "Genesis 1 Hezekiah 2")
            val alphaCheck = tail.replace(Regex("[\\d,\\s\\-:]"), "").trim()
            if (alphaCheck.isNotEmpty()) {
                issues.add(ParseIssue(tail, "Unexpected text '$alphaCheck' in '${book.name} $tail'."))
                // Still attempt to parse leading valid tokens? No, be safe and flag the whole fragment!
                continue
            }

            val (parsedRefs, parsedIssues) = parseChapterTail(book, tail, verseCountLookup, "${book.name} $tail")
            refs.addAll(parsedRefs)
            issues.addAll(parsedIssues)
        }

        return ParseResult(refs, issues, activeBook)
    }

    private data class BookMatch(val range: IntRange, val book: BibleCanon.BookMeta)

    private fun findValidBookMatches(line: String, allowLooseShortCodes: Boolean): List<BookMatch> {
        val rawMatches = bookTokenRegex.findAll(line).toList()
        val result = mutableListOf<BookMatch>()
        var lastEnd = -1

        for (m in rawMatches) {
            if (m.range.first <= lastEnd) continue
            val token = m.value.trim()
            val tokenLower = token.lowercase().replace(".", "")
            // Guard against ambiguous 2-letter codes in prose unless followed immediately by chapter digits or loose mode
            if (!allowLooseShortCodes && tokenLower in fullWordOnlyAmbiguousShort) {
                val after = line.substring((m.range.last + 1).coerceAtMost(line.length))
                if (!after.matches(Regex("^\\s*:?\\s*\\d+.*"))) continue
            }
            // Guard against matching "John" when preceded by "1 ", "2 ", "3 " (already handled by longest-first,
            // plus verify no standalone digit immediately before a numbered book candidate)
            val book = BibleCanon.findByNameOrAlias(token) ?: continue

            // Check for ambiguous bare numbered-book words right before the match like "1 Gen" won't happen,
            // but if someone writes "2 Genesis" or "4 John", reject/skip? Detect invalid leading ordinal
            val before = line.substring(0, m.range.first)
            if (book.id in listOf(43, 62, 63, 64) && before.endsWith("4 ")) {
                continue
            }

            result.add(BookMatch(m.range, book))
            lastEnd = m.range.last
        }
        return result
    }

    private fun parseChapterTail(
        book: BibleCanon.BookMeta,
        tail: String,
        verseCountLookup: ((Int, Int) -> Int?)?,
        rawContext: String
    ): Pair<List<ParsedReference>, List<ParseIssue>> {
        val refs = mutableListOf<ParsedReference>()
        val issues = mutableListOf<ParseIssue>()

        // Handle "Jeremiah 35:1,3-5" where comma continues verses of the same chapter,
        // vs "Joshua 1,2 3" (missing comma between chapters!)
        val normalizedTail = tail
            .replace(Regex("\\s*-\\s*"), "-")
            .replace(Regex("\\s*:\\s*"), ":")
            .trim()
            .trimEnd(',')

        // Split by commas; also split space-separated pure integers like "1,2 3"
        val rawTokens = normalizedTail.split(Regex("[,\\s]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        var lastVerseChapter: Int? = null
        for (tok in rawTokens) {
            val match = chapterOrVerseRegex.matchEntire(tok)
            if (match == null) {
                issues.add(ParseIssue(tok, "Invalid reference format '$tok' for ${book.name}."))
                continue
            }

            // Case 1: chapter:verse or chapter:startVerse-endVerse
            if (match.groupValues[2].isNotEmpty()) {
                val chapter = match.groupValues[1].toInt()
                val startVerse = match.groupValues[2].toInt()
                val endVerse = if (match.groupValues[3].isNotEmpty()) match.groupValues[3].toInt() else startVerse

                if (chapter < 1 || chapter > book.chapterCount) {
                    issues.add(
                        ParseIssue(
                            "${book.name} $tok",
                            "${book.name} only has ${book.chapterCount} chapter${if (book.chapterCount == 1) "" else "s"}."
                        )
                    )
                    continue
                }
                if (startVerse < 1 || endVerse < startVerse) {
                    issues.add(ParseIssue("${book.name} $tok", "Invalid verse range '$startVerse–$endVerse' in ${book.name} $chapter."))
                    continue
                }
                val maxVerses = verseCountLookup?.invoke(book.id, chapter)
                if (maxVerses != null && maxVerses > 0 && endVerse > maxVerses) {
                    issues.add(
                        ParseIssue(
                            "${book.name} $tok",
                            "${book.name} $chapter only has $maxVerses verses."
                        )
                    )
                    continue
                }
                lastVerseChapter = chapter
                // Check if this is truly a partial verse range or the entire chapter (if maxVerses known)
                refs.add(
                    ParsedReference(
                        book = book,
                        startChapter = chapter,
                        endChapter = chapter,
                        startVerse = startVerse,
                        endVerse = endVerse,
                        rawText = "${book.name} $tok"
                    )
                )
                continue
            }

            // Case 2: chapter range like 35-37
            if (match.groupValues[4].isNotEmpty()) {
                val start = match.groupValues[1].toInt()
                val end = match.groupValues[4].toInt()
                // If user wrote "Jeremiah 35:1,3-5" handle continuation verse range cleanly
                if (lastVerseChapter != null && tok.contains("-") && start <= end) {
                    // Only if input originally had ":" right before — e.g. check rawContext
                    val isVerseContinuation = Regex(":\\s*\\d+(?:-\\d+)?\\s*,\\s*${Regex.escape(tok)}").containsMatchIn(tail)
                    if (isVerseContinuation) {
                        val maxVerses = verseCountLookup?.invoke(book.id, lastVerseChapter)
                        if (maxVerses != null && end > maxVerses) {
                            issues.add(ParseIssue("${book.name} $lastVerseChapter:$tok", "${book.name} $lastVerseChapter only has $maxVerses verses."))
                        } else {
                            refs.add(ParsedReference(book, lastVerseChapter, lastVerseChapter, start, end, "${book.name} $lastVerseChapter:$tok"))
                        }
                        continue
                    }
                }
                lastVerseChapter = null
                if (start < 1 || start > book.chapterCount || end < 1 || end > book.chapterCount) {
                    issues.add(
                        ParseIssue(
                            "${book.name} $tok",
                            "${book.name} only has ${book.chapterCount} chapter${if (book.chapterCount == 1) "" else "s"} (got $start–$end)."
                        )
                    )
                    continue
                }
                if (start > end) {
                    issues.add(ParseIssue("${book.name} $tok", "Invalid chapter range for ${book.name}: $start is greater than $end."))
                    continue
                }
                refs.add(ParsedReference(book, start, end, null, null, "${book.name} $start–$end"))
                continue
            }

            // Case 3: single chapter number (e.g. 45)
            val num = match.groupValues[1].toInt()
            if (lastVerseChapter != null) {
                val isVerseContinuation = Regex(":\\s*\\d+(?:-\\d+)?(?:\\s*,\\s*\\d+(?:-\\d+)?)*\\s*,\\s*$num").containsMatchIn(tail)
                if (isVerseContinuation) {
                    val maxVerses = verseCountLookup?.invoke(book.id, lastVerseChapter)
                    if (maxVerses != null && num > maxVerses) {
                        issues.add(ParseIssue("${book.name} $lastVerseChapter:$num", "${book.name} $lastVerseChapter only has $maxVerses verses."))
                    } else {
                        refs.add(ParsedReference(book, lastVerseChapter, lastVerseChapter, num, num, "${book.name} $lastVerseChapter:$num"))
                    }
                    continue
                }
            }
            lastVerseChapter = null
            if (num < 1 || num > book.chapterCount) {
                issues.add(
                    ParseIssue(
                        "${book.name} $num",
                        "${book.name} only has ${book.chapterCount} chapter${if (book.chapterCount == 1) "" else "s"} (chapter $num does not exist)."
                    )
                )
                continue
            }
            refs.add(ParsedReference(book, num, num, null, null, rawContext.take(60)))
        }

        return refs to issues
    }
}
