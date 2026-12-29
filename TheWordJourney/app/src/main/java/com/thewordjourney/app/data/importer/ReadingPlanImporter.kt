package com.thewordjourney.app.data.importer

import com.thewordjourney.app.data.db.ReadingAssignment
import com.thewordjourney.app.data.model.BibleCanon
import com.thewordjourney.app.data.parser.BibleReferenceParser
import com.thewordjourney.app.data.parser.ParseIssue
import com.thewordjourney.app.data.parser.ParsedReference
import java.time.LocalDate
import java.util.Locale

enum class DetectedCompletionStatus {
    COMPLETED,
    PENDING,
    UNCERTAIN
}

data class ImportedAssignmentPreview(
    val readingNumber: Int,
    val dateLabel: String? = null,
    val isoDate: String? = null,
    val references: List<ParsedReference>,
    val rawSourceText: String,
    val milestoneNote: String? = null,
    val detectedStatus: DetectedCompletionStatus,
    val detectedIndicator: String? = null,
    val confirmedCompleted: Boolean,
    val parseIssues: List<ParseIssue> = emptyList()
) {
    val displayReferences: String
        get() {
            val grouped = linkedMapOf<Int, MutableList<Int>>()
            val partials = mutableListOf<String>()
            for (r in references) {
                if (r.isPartial) partials.add(r.formatDisplay())
                else grouped.getOrPut(r.book.id) { mutableListOf() }.addAll(r.chapterNumbers)
            }
            val parts = grouped.map { (bid, chs) ->
                BibleCanon.formatChapterListCompact(BibleCanon.getById(bid).name, chs)
            } + partials
            return parts.joinToString("; ")
        }

    val uniqueChapterIds: List<String>
        get() = references.flatMap { it.canonicalChapterIds }.distinct()

    val chapterCount: Int
        get() = uniqueChapterIds.size
}

data class PlanImportDiff(
    val existingPlanId: String,
    val existingPlanName: String,
    val existingVersionNumber: Int,
    val newlyCompletedReadingNumbers: List<Int>,
    val alreadyCompletedReadingNumbers: List<Int>,
    val newlyAddedReadingNumbers: List<Int>,
    val conflictingReadingNumbers: List<Int>, // completed in app, unmarked in new doc
    val modifiedReferenceReadingNumbers: List<Int>
)

data class ImportedPlanPreview(
    val suggestedPlanName: String,
    val sourceFileName: String,
    val sourceFormat: DocumentFormat,
    val sourceSha256: String,
    val headerNotes: List<String>,
    val assignments: List<ImportedAssignmentPreview>,
    val warnings: List<String>,
    val parseIssues: List<ParseIssue>,
    val hasExplicitCompletionMarks: Boolean,
    val highestExplicitlyCompletedNumber: Int,
    val rawSnapshotText: String,
    val hasDatesOnEntries: Boolean,
    val planDiff: PlanImportDiff? = null
) {
    val completedCount: Int get() = assignments.count { it.confirmedCompleted }
    val uncertainCount: Int get() = assignments.count { it.detectedStatus == DetectedCompletionStatus.UNCERTAIN }
    val pendingCount: Int get() = assignments.count { !it.confirmedCompleted }

    val uniqueCompletedChapters: Set<String>
        get() = assignments.filter { it.confirmedCompleted }.flatMap { it.uniqueChapterIds }.toSet()

    val uniqueCompletedOtCount: Int
        get() = uniqueCompletedChapters.count { id ->
            val code = id.substringBefore('-')
            BibleCanon.findByCode(code)?.testament == "OT"
        }

    val uniqueCompletedNtCount: Int
        get() = uniqueCompletedChapters.count { id ->
            val code = id.substringBefore('-')
            BibleCanon.findByCode(code)?.testament == "NT"
        }

    val nextPendingReadingNumber: Int?
        get() = assignments.firstOrNull { !it.confirmedCompleted }?.readingNumber

    fun withCompletedCutoff(upToReadingNumber: Int): ImportedPlanPreview {
        val updated = assignments.map { a ->
            a.copy(
                confirmedCompleted = a.readingNumber <= upToReadingNumber,
                detectedIndicator = if (a.readingNumber <= upToReadingNumber && a.detectedIndicator == null) "manual_cutoff" else a.detectedIndicator
            )
        }
        return copy(assignments = updated)
    }

    fun withAssignmentToggle(readingNumber: Int, completed: Boolean): ImportedPlanPreview {
        val updated = assignments.map { a ->
            if (a.readingNumber == readingNumber) a.copy(confirmedCompleted = completed) else a
        }
        return copy(assignments = updated)
    }
}

/**
 * Intelligent reading-plan parser that handles:
 * 1) Numbered reading schedules (Reading 1, Day 1, 1., tables, checkboxes, [x], Done, Completed, Read)
 * 2) Date-grouped reading logs (like "1st June 2026" .. "31st December 2026", multi-line continuations)
 * 3) Plan version comparison / diffing against an existing database plan (Scenario D)
 *
 * CRITICAL RULE: Never automatically marks an unmarked reading as completed.
 */
object ReadingPlanImporter {

    private val numberedHeaderRegex = Regex(
        """^\s*(?:[\[\(]?\s*([xX✓✔✅☑])\s*[\]\)]?\s*|☐\s*|\[\s*\]\s*)?(?:reading|day|session|entry|#)\s*(\d{1,4})\b\s*(?:[:.\-–—|]\s*(.*))?$""",
        RegexOption.IGNORE_CASE
    )

    private val bareNumberedRegex = Regex(
        """^\s*(?:[\[\(]?\s*([xX✓✔✅☑])\s*[\]\)]?\s*|☐\s*|\[\s*\]\s*)?(\d{1,4})\s*[.):]\s+(.+)$"""
    )

    // Supports "1st June 2026", "18th Nov 26", "3rd November 2026", "21st July 2026", "1st September 2026"
    private val dateHeaderRegex = Regex(
        """^\s*(?:[\[\(]?\s*([xX✓✔✅☑])\s*[\]\)]?\s*|☐\s*|\[\s*\]\s*)?(\d{1,2})\s*(?:st|nd|rd|th)(?:\s+d)?\s+([A-Za-z]+)\s+(\d{2,4})(?:\s*[-–—:|]\s*(.*))?\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val isoDateHeaderRegex = Regex(
        """^\s*(?:[\[\(]?\s*([xX✓✔✅☑])\s*[\]\)]?\s*|☐\s*|\[\s*\]\s*)?(\d{4}-\d{2}-\d{2})(?:\s*[-–—:|]\s*(.*))?\s*$"""
    )

    private val explicitCutoffRegex = Regex(
        """(?:completed\s+(?:readings?\s+)?(?:up\s+to|through)|finished\s+(?:readings?\s+)?(?:up\s+to|through)|last\s+completed\s+reading)\s*:?\s*(?:reading\s*)?(\d{1,4})""",
        RegexOption.IGNORE_CASE
    )

    private val explicitCompletedListRegex = Regex(
        """completed\s+readings?\s*:\s*([\d,\s\-–—]+)""",
        RegexOption.IGNORE_CASE
    )

    private val completedKeywordRegex = Regex(
        """\b(completed|complete|done|finished)\b|(?:\(\s*read\s*\)|\[\s*read\s*\]|status\s*:\s*read\b|\s+-\s*read\b)""",
        RegexOption.IGNORE_CASE
    )

    private val pendingKeywordRegex = Regex(
        """\b(pending|upcoming|not\s+started|unread|todo|to\s+read|remaining)\b""",
        RegexOption.IGNORE_CASE
    )

    private val checkedSymbolRegex = Regex("""([✓✔✅☑]|\[[xX]\]|\([xX]\))""")
    private val uncheckedSymbolRegex = Regex("""([☐]|\[\s\]|\(\s\))""")

    private val monthMap = mapOf(
        "jan" to 1, "january" to 1,
        "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12
    )

    fun parseDocument(
        doc: ExtractedDocument,
        verseCountLookup: ((bookId: Int, chapterNumber: Int) -> Int?)? = null
    ): ImportedPlanPreview {
        val headerNotes = mutableListOf<String>()
        val warnings = doc.warnings.toMutableList()
        val allParseIssues = mutableListOf<ParseIssue>()
        val explicitCompletedNumbers = mutableSetOf<Int>()
        var explicitCutoffNumber = 0
        var sawAnyExplicitCompletionMark = false

        data class WorkingEntry(
            val readingNumber: Int,
            val dateLabel: String?,
            val isoDate: String?,
            val rawLines: MutableList<String>,
            val references: MutableList<ParsedReference>,
            val issues: MutableList<ParseIssue>,
            var milestoneNote: String? = null,
            var explicitChecked: Boolean = false,
            var explicitUnchecked: Boolean = false,
            var hasCompletedKeyword: Boolean = false,
            var hasPendingKeyword: Boolean = false,
            var hasBoldStyling: Boolean = false,
            var hasStrikethrough: Boolean = false,
            var hasAsteriskMarker: Boolean = false,
            var indicator: String? = null
        )

        val entries = mutableListOf<WorkingEntry>()
        var current: WorkingEntry? = null
        var continuationBook: BibleCanon.BookMeta? = null
        var nextAutoNumber = 1
        var sawHeader = false

        fun parseInlineLineInto(entry: WorkingEntry, rawLine: String, lineObj: ExtractedLine) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return

            // Milestone notes inside a reading (e.g., "old testament completed")
            if (trimmed.contains("old testament read", true) ||
                trimmed.contains("new testament read", true) ||
                trimmed.contains("time completed", true) ||
                trimmed.contains("bible completed", true)
            ) {
                entry.milestoneNote = listOfNotNull(entry.milestoneNote, trimmed).joinToString(" • ")
                return
            }

            if (lineObj.hasCheckboxChecked || checkedSymbolRegex.containsMatchIn(trimmed)) {
                entry.explicitChecked = true
                entry.indicator = entry.indicator ?: if (lineObj.hasCheckboxChecked) "checkbox_checked" else "checkmark"
                sawAnyExplicitCompletionMark = true
            }
            if (lineObj.hasCheckboxUnchecked || uncheckedSymbolRegex.containsMatchIn(trimmed)) {
                entry.explicitUnchecked = true
                entry.indicator = entry.indicator ?: "checkbox_unchecked"
            }
            if (completedKeywordRegex.containsMatchIn(trimmed)) {
                entry.hasCompletedKeyword = true
                entry.indicator = entry.indicator ?: "keyword_completed"
                sawAnyExplicitCompletionMark = true
            }
            if (pendingKeywordRegex.containsMatchIn(trimmed)) {
                entry.hasPendingKeyword = true
                entry.indicator = entry.indicator ?: "keyword_pending"
            }
            if (lineObj.isBold) entry.hasBoldStyling = true
            if (lineObj.isStrikethrough) {
                entry.hasStrikethrough = true
                entry.indicator = entry.indicator ?: "strikethrough"
                sawAnyExplicitCompletionMark = true
            }
            if (trimmed.contains("*")) {
                entry.hasAsteriskMarker = true
            }

            // Strip status markers & table separators before reference parsing
            val stripped = stripCompletionMarkers(trimmed)
            if (stripped.isBlank()) return

            val parseRes = BibleReferenceParser.parse(
                input = stripped,
                verseCountLookup = verseCountLookup,
                continuationBook = continuationBook
            )
            entry.references.addAll(parseRes.references)
            entry.issues.addAll(parseRes.issues)
            allParseIssues.addAll(parseRes.issues)
            if (parseRes.lastBookUsed != null) {
                continuationBook = parseRes.lastBookUsed
            }
        }

        for (lineObj in doc.lines) {
            val raw = lineObj.text.replace("\u200B", "").trim()
            if (raw.isEmpty()) continue

            // Check document-wide explicit completion directives
            explicitCutoffRegex.find(raw)?.let { m ->
                val num = m.groupValues[1].toIntOrNull()
                if (num != null && num > explicitCutoffNumber) {
                    explicitCutoffNumber = num
                    sawAnyExplicitCompletionMark = true
                }
            }
            explicitCompletedListRegex.find(raw)?.let { m ->
                val listStr = m.groupValues[1]
                for (tok in listStr.split(Regex("[,\\s]+")).filter { it.isNotBlank() }) {
                    val norm = tok.replace("–", "-").replace("—", "-")
                    if (norm.contains("-")) {
                        val (a, b) = norm.split("-", limit = 2)
                        val s = a.toIntOrNull()
                        val e = b.toIntOrNull()
                        if (s != null && e != null && s <= e) {
                            (s..e).forEach { explicitCompletedNumbers.add(it) }
                            sawAnyExplicitCompletionMark = true
                        }
                    } else {
                        norm.toIntOrNull()?.let {
                            explicitCompletedNumbers.add(it)
                            sawAnyExplicitCompletionMark = true
                        }
                    }
                }
            }

            // 1) Check table rows containing explicit reading numbers/dates + references + status
            if (lineObj.sourceSection == "table" && !lineObj.tableRowCells.isNullOrEmpty()) {
                val cells = lineObj.tableRowCells.map { it.trim() }.filter { it.isNotEmpty() }
                if (cells.isEmpty()) continue
                val firstCell = cells.first()
                val joinedRest = cells.drop(1).joinToString("; ")
                // Skip header rows like "Reading | Reference | Status"
                if (firstCell.equals("reading", true) || firstCell.equals("day", true) ||
                    firstCell.equals("date", true) || firstCell.equals("#", true) ||
                    firstCell.equals("no.", true)
                ) {
                    continue
                }
                val numMatch = numberedHeaderRegex.matchEntire(firstCell) ?: bareNumberedRegex.matchEntire(firstCell)
                val numOnly = firstCell.toIntOrNull()
                val dateMatch = dateHeaderRegex.matchEntire(firstCell) ?: isoDateHeaderRegex.matchEntire(firstCell)

                if (numMatch != null || numOnly != null || dateMatch != null) {
                    val rNum = numMatch?.let {
                        (if (it.groupValues.size >= 3) it.groupValues[2] else it.groupValues[1]).toIntOrNull()
                    } ?: numOnly ?: nextAutoNumber
                    val iso = if (dateMatch != null) parseDateHeader(firstCell) else null
                    val dLabel = if (dateMatch != null) firstCell else null
                    val entry = WorkingEntry(
                        readingNumber = rNum,
                        dateLabel = dLabel,
                        isoDate = iso,
                        rawLines = mutableListOf(raw),
                        references = mutableListOf(),
                        issues = mutableListOf(),
                        explicitChecked = lineObj.hasCheckboxChecked,
                        explicitUnchecked = lineObj.hasCheckboxUnchecked,
                        hasBoldStyling = lineObj.isBold,
                        hasStrikethrough = lineObj.isStrikethrough,
                        indicator = when {
                            lineObj.hasCheckboxChecked -> "checkbox_checked"
                            lineObj.hasCheckboxUnchecked -> "checkbox_unchecked"
                            lineObj.isStrikethrough -> "strikethrough"
                            else -> null
                        }
                    )
                    if (lineObj.hasCheckboxChecked || lineObj.isStrikethrough) sawAnyExplicitCompletionMark = true
                    continuationBook = null
                    val contentToParse = buildString {
                        if (numMatch != null && numMatch.groupValues.size >= 4 && numMatch.groupValues[3].isNotBlank()) {
                            append(numMatch.groupValues[3]).append("; ")
                        }
                        append(joinedRest)
                    }
                    // Detect keywords across entire table row
                    if (checkedSymbolRegex.containsMatchIn(raw)) {
                        entry.explicitChecked = true
                        entry.indicator = entry.indicator ?: "checkmark"
                        sawAnyExplicitCompletionMark = true
                    }
                    if (uncheckedSymbolRegex.containsMatchIn(raw)) {
                        entry.explicitUnchecked = true
                        entry.indicator = entry.indicator ?: "checkbox_unchecked"
                    }
                    if (completedKeywordRegex.containsMatchIn(raw)) {
                        entry.hasCompletedKeyword = true
                        entry.indicator = entry.indicator ?: "keyword_completed"
                        sawAnyExplicitCompletionMark = true
                    }
                    if (pendingKeywordRegex.containsMatchIn(raw)) {
                        entry.hasPendingKeyword = true
                    }
                    // Parse only scripture-bearing cells
                    for (cell in cells.drop(1)) {
                        val strippedCell = stripCompletionMarkers(cell)
                        if (strippedCell.isBlank()) continue
                        if (pendingKeywordRegex.matches(strippedCell) || completedKeywordRegex.matches(strippedCell)) continue
                        val res = BibleReferenceParser.parse(strippedCell, verseCountLookup, continuationBook)
                        if (res.references.isNotEmpty() || res.issues.none { it.message.startsWith("Could not recognize") }) {
                            entry.references.addAll(res.references)
                            entry.issues.addAll(res.issues)
                            allParseIssues.addAll(res.issues)
                            if (res.lastBookUsed != null) continuationBook = res.lastBookUsed
                        }
                    }
                    if (entry.references.isEmpty() && contentToParse.isNotBlank()) {
                        parseInlineLineInto(entry, contentToParse, lineObj)
                    }
                    entries.add(entry)
                    current = entry
                    nextAutoNumber = maxOf(nextAutoNumber, rNum + 1)
                    sawHeader = true
                    continue
                }
            }

            // 2) Numbered reading header ("Reading 7", "Reading 7: Jeremiah 35-37", "[x] Reading 6 - ...")
            val nMatch = numberedHeaderRegex.matchEntire(raw)
            if (nMatch != null) {
                val rNum = nMatch.groupValues[2].toIntOrNull()
                if (rNum != null) {
                    val entry = WorkingEntry(
                        readingNumber = rNum,
                        dateLabel = null,
                        isoDate = null,
                        rawLines = mutableListOf(raw),
                        references = mutableListOf(),
                        issues = mutableListOf(),
                        explicitChecked = nMatch.groupValues[1].isNotEmpty() || lineObj.hasCheckboxChecked,
                        explicitUnchecked = lineObj.hasCheckboxUnchecked || uncheckedSymbolRegex.containsMatchIn(raw),
                        hasBoldStyling = lineObj.isBold,
                        hasStrikethrough = lineObj.isStrikethrough,
                        indicator = when {
                            lineObj.hasCheckboxChecked -> "checkbox_checked"
                            nMatch.groupValues[1].isNotEmpty() -> "checkmark"
                            lineObj.hasCheckboxUnchecked -> "checkbox_unchecked"
                            lineObj.isStrikethrough -> "strikethrough"
                            else -> null
                        }
                    )
                    if (entry.explicitChecked || entry.hasStrikethrough) sawAnyExplicitCompletionMark = true
                    continuationBook = null
                    val tail = nMatch.groupValues[3]
                    if (completedKeywordRegex.containsMatchIn(raw)) {
                        entry.hasCompletedKeyword = true
                        entry.indicator = entry.indicator ?: "keyword_completed"
                        sawAnyExplicitCompletionMark = true
                    }
                    if (pendingKeywordRegex.containsMatchIn(raw)) {
                        entry.hasPendingKeyword = true
                        entry.indicator = entry.indicator ?: "keyword_pending"
                    }
                    if (tail.isNotBlank()) {
                        parseInlineLineInto(entry, tail, lineObj)
                    }
                    entries.add(entry)
                    current = entry
                    nextAutoNumber = maxOf(nextAutoNumber, rNum + 1)
                    sawHeader = true
                    continue
                }
            }

            // 3) Date header ("1st June 2026", "31st December 2026", "2026-12-31")
            val dMatch = dateHeaderRegex.matchEntire(raw)
            val isoMatch = isoDateHeaderRegex.matchEntire(raw)
            if (dMatch != null || isoMatch != null) {
                val iso = parseDateHeader(raw)
                val checkGroup = dMatch?.groupValues?.get(1) ?: isoMatch?.groupValues?.get(1) ?: ""
                val tail = dMatch?.groupValues?.get(5) ?: isoMatch?.groupValues?.get(3) ?: ""
                val dateLabelOnly = if (tail.isNotBlank()) raw.substringBefore(tail).trim().trimEnd('-', '–', '—', ':', '|') else raw
                val entry = WorkingEntry(
                    readingNumber = nextAutoNumber++,
                    dateLabel = stripCompletionMarkers(dateLabelOnly).trim(),
                    isoDate = iso,
                    rawLines = mutableListOf(raw),
                    references = mutableListOf(),
                    issues = mutableListOf(),
                    explicitChecked = checkGroup.isNotEmpty() || lineObj.hasCheckboxChecked,
                    explicitUnchecked = lineObj.hasCheckboxUnchecked || uncheckedSymbolRegex.containsMatchIn(raw),
                    hasBoldStyling = lineObj.isBold,
                    hasStrikethrough = lineObj.isStrikethrough,
                    indicator = when {
                        lineObj.hasCheckboxChecked -> "checkbox_checked"
                        checkGroup.isNotEmpty() -> "checkmark"
                        lineObj.hasCheckboxUnchecked -> "checkbox_unchecked"
                        lineObj.isStrikethrough -> "strikethrough"
                        else -> null
                    }
                )
                if (entry.explicitChecked || entry.hasStrikethrough) sawAnyExplicitCompletionMark = true
                continuationBook = null
                if (tail.isNotBlank()) parseInlineLineInto(entry, tail, lineObj)
                entries.add(entry)
                current = entry
                sawHeader = true
                continue
            }

            // 4) Bare numbered line ("1. Jeremiah 1-3 [x]")
            val bMatch = bareNumberedRegex.matchEntire(raw)
            if (bMatch != null) {
                val rNum = bMatch.groupValues[2].toIntOrNull()
                val body = bMatch.groupValues[3]
                // Make sure this really looks like a reading entry with scripture references
                val testParse = BibleReferenceParser.parse(stripCompletionMarkers(body), verseCountLookup)
                if (rNum != null && testParse.references.isNotEmpty()) {
                    val entry = WorkingEntry(
                        readingNumber = rNum,
                        dateLabel = null,
                        isoDate = null,
                        rawLines = mutableListOf(raw),
                        references = mutableListOf(),
                        issues = mutableListOf(),
                        explicitChecked = bMatch.groupValues[1].isNotEmpty() || lineObj.hasCheckboxChecked,
                        explicitUnchecked = lineObj.hasCheckboxUnchecked || uncheckedSymbolRegex.containsMatchIn(raw),
                        hasBoldStyling = lineObj.isBold,
                        hasStrikethrough = lineObj.isStrikethrough,
                        indicator = when {
                            lineObj.hasCheckboxChecked -> "checkbox_checked"
                            bMatch.groupValues[1].isNotEmpty() -> "checkmark"
                            lineObj.hasCheckboxUnchecked -> "checkbox_unchecked"
                            else -> null
                        }
                    )
                    if (entry.explicitChecked || entry.hasStrikethrough) sawAnyExplicitCompletionMark = true
                    continuationBook = null
                    parseInlineLineInto(entry, body, lineObj)
                    entries.add(entry)
                    current = entry
                    nextAutoNumber = maxOf(nextAutoNumber, rNum + 1)
                    sawHeader = true
                    continue
                }
            }

            // 5) Content belonging to the current reading entry OR header notes before first entry
            if (current == null && !sawHeader) {
                // Before the first reading/date header: store title/status notes like "ANNUAL READING PLAN"
                headerNotes.add(raw)
                // If it's actually a bare scripture line with no header at all, treat as Reading 1
                val quick = BibleReferenceParser.parse(stripCompletionMarkers(raw), verseCountLookup)
                if (quick.references.isNotEmpty()) {
                    val entry = WorkingEntry(
                        readingNumber = nextAutoNumber++,
                        dateLabel = null,
                        isoDate = null,
                        rawLines = mutableListOf(raw),
                        references = mutableListOf(),
                        issues = mutableListOf()
                    )
                    headerNotes.removeAt(headerNotes.lastIndex)
                    parseInlineLineInto(entry, raw, lineObj)
                    entries.add(entry)
                    current = entry
                }
            } else if (current != null) {
                current.rawLines.add(raw)
                parseInlineLineInto(current, raw, lineObj)
            }
        }

        // Convert WorkingEntry -> ImportedAssignmentPreview with honest status classification
        val previews = entries.map { e ->
            val explicitListed = e.readingNumber in explicitCompletedNumbers || (explicitCutoffNumber > 0 && e.readingNumber <= explicitCutoffNumber)
            val status: DetectedCompletionStatus
            val confirmed: Boolean
            var indicator = e.indicator

            when {
                // Conflicting signals (both completed & pending keywords/checkboxes) -> UNCERTAIN!
                (e.explicitChecked || e.hasCompletedKeyword) && (e.explicitUnchecked || e.hasPendingKeyword) -> {
                    status = DetectedCompletionStatus.UNCERTAIN
                    confirmed = false
                    indicator = "conflicting_marks"
                }
                e.explicitChecked || e.hasCompletedKeyword || e.hasStrikethrough || explicitListed -> {
                    status = DetectedCompletionStatus.COMPLETED
                    confirmed = true
                    if (explicitListed && indicator == null) indicator = "explicit_completed_number"
                }
                e.explicitUnchecked || e.hasPendingKeyword -> {
                    status = DetectedCompletionStatus.PENDING
                    confirmed = false
                }
                // Bold entries in a log (e.g., Dec 27 & Dec 28 in user's real docx) or asterisk-flagged rows -> UNCERTAIN!
                e.hasBoldStyling || e.hasAsteriskMarker -> {
                    status = DetectedCompletionStatus.UNCERTAIN
                    confirmed = false
                    indicator = when {
                        e.hasBoldStyling && e.hasAsteriskMarker -> "bold_and_asterisk"
                        e.hasBoldStyling -> "bold_text"
                        else -> "asterisk_marker"
                    }
                }
                else -> {
                    // Never assume an unmarked reading is completed!
                    status = DetectedCompletionStatus.PENDING
                    confirmed = false
                }
            }

            ImportedAssignmentPreview(
                readingNumber = e.readingNumber,
                dateLabel = e.dateLabel,
                isoDate = e.isoDate,
                references = e.references,
                rawSourceText = e.rawLines.joinToString("\n"),
                milestoneNote = e.milestoneNote,
                detectedStatus = status,
                detectedIndicator = indicator,
                confirmedCompleted = confirmed,
                parseIssues = e.issues
            )
        }

        // Duplicate reading number warning check
        val dupNumbers = previews.groupBy { it.readingNumber }.filterValues { it.size > 1 }.keys
        if (dupNumbers.isNotEmpty()) {
            warnings.add("Duplicate reading numbers detected: ${dupNumbers.sorted().joinToString(", ")}. Please review before saving.")
        }

        val highestCompleted = previews.filter { it.detectedStatus == DetectedCompletionStatus.COMPLETED }
            .maxOfOrNull { it.readingNumber } ?: 0

        val hasDates = previews.any { it.isoDate != null }
        if (!sawAnyExplicitCompletionMark && previews.isNotEmpty()) {
            if (hasDates) {
                warnings.add("This document uses date headings without explicit checkmarks. Unmarked entries stay Pending until you confirm \"I have completed readings up to...\" or toggle individual readings.")
            } else {
                warnings.add("No explicit completion marks were found. Use \"I have completed readings up to:\" or toggle individual completed readings before importing.")
            }
        }
        val uncertain = previews.count { it.detectedStatus == DetectedCompletionStatus.UNCERTAIN }
        if (uncertain > 0) {
            warnings.add("$uncertain reading${if (uncertain == 1) " has" else "s have"} uncertain formatting (e.g., bold, asterisk, or conflicting marks) and need your confirmation.")
        }
        if (allParseIssues.isNotEmpty()) {
            warnings.add("${allParseIssues.size} reference parsing issue${if (allParseIssues.size == 1) "" else "s"} detected. Review below before saving.")
        }

        val suggestedName = doc.fileName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            .ifBlank { "My Bible Reading Plan" }

        return ImportedPlanPreview(
            suggestedPlanName = suggestedName,
            sourceFileName = doc.fileName,
            sourceFormat = doc.format,
            sourceSha256 = doc.sha256,
            headerNotes = headerNotes,
            assignments = previews,
            warnings = warnings,
            parseIssues = allParseIssues,
            hasExplicitCompletionMarks = sawAnyExplicitCompletionMark,
            highestExplicitlyCompletedNumber = highestCompleted,
            rawSnapshotText = doc.lines.joinToString("\n") { it.text },
            hasDatesOnEntries = hasDates
        )
    }

    /**
     * Compares a newly imported preview against the currently active plan version in Room (Scenario D).
     * Never silently deletes previously completed progress; flags any conflicts for user confirmation.
     */
    fun computeDiff(
        existingPlanId: String,
        existingPlanName: String,
        existingVersionNumber: Int,
        existingAssignments: List<ReadingAssignment>,
        existingCompletedAssignmentIds: Set<String>,
        newPreview: ImportedPlanPreview
    ): PlanImportDiff {
        val oldByNum = existingAssignments.associateBy { it.readingNumber }
        val newlyCompleted = mutableListOf<Int>()
        val alreadyCompleted = mutableListOf<Int>()
        val newlyAdded = mutableListOf<Int>()
        val conflicting = mutableListOf<Int>()
        val modifiedRefs = mutableListOf<Int>()

        for (item in newPreview.assignments) {
            val old = oldByNum[item.readingNumber]
            if (old == null) {
                newlyAdded.add(item.readingNumber)
                if (item.confirmedCompleted) newlyCompleted.add(item.readingNumber)
            } else {
                val oldCompleted = old.id in existingCompletedAssignmentIds || old.confirmedCompleted
                if (item.displayReferences != old.displayReferences) {
                    modifiedRefs.add(item.readingNumber)
                }
                when {
                    item.confirmedCompleted && !oldCompleted -> newlyCompleted.add(item.readingNumber)
                    item.confirmedCompleted && oldCompleted -> alreadyCompleted.add(item.readingNumber)
                    !item.confirmedCompleted && oldCompleted -> conflicting.add(item.readingNumber)
                }
            }
        }

        return PlanImportDiff(
            existingPlanId = existingPlanId,
            existingPlanName = existingPlanName,
            existingVersionNumber = existingVersionNumber,
            newlyCompletedReadingNumbers = newlyCompleted.sorted(),
            alreadyCompletedReadingNumbers = alreadyCompleted.sorted(),
            newlyAddedReadingNumbers = newlyAdded.sorted(),
            conflictingReadingNumbers = conflicting.sorted(),
            modifiedReferenceReadingNumbers = modifiedRefs.sorted()
        )
    }

    private fun stripCompletionMarkers(raw: String): String {
        return raw
            .replace(checkedSymbolRegex, " ")
            .replace(uncheckedSymbolRegex, " ")
            .replace(Regex("""\b(completed|complete|done|finished|pending|upcoming|not\s+started|unread|todo)\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\(\s*read\s*\)|\[\s*read\s*\]|status\s*:\s*\w+""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\s+-\s*read\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\|"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('-', '–', '—', ':', ',', ';')
            .trim()
    }

    private fun parseDateHeader(raw: String): String? {
        isoDateHeaderRegex.matchEntire(raw)?.let { m ->
            return runCatching { LocalDate.parse(m.groupValues[2]).toString() }.getOrNull()
        }
        val m = dateHeaderRegex.matchEntire(raw) ?: return null
        val day = m.groupValues[2].toIntOrNull() ?: return null
        val month = monthMap[m.groupValues[3].lowercase()] ?: return null
        var year = m.groupValues[4].toIntOrNull() ?: return null
        if (year < 100) year += 2000
        return runCatching { LocalDate.of(year, month, day).toString() }.getOrNull()
    }
}
