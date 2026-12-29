package com.thewordjourney.app.data.importer

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

enum class DocumentFormat(val extension: String, val label: String) {
    DOCX("docx", "Word (.docx)"),
    DOC("doc", "Legacy Word (.doc)"),
    PDF("pdf", "PDF (.pdf)"),
    TXT("txt", "Plain Text (.txt)");

    companion object {
        fun fromFileName(name: String, mimeType: String? = null): DocumentFormat {
            val lower = name.lowercase()
            return when {
                lower.endsWith(".docx") -> DOCX
                lower.endsWith(".doc") -> DOC
                lower.endsWith(".pdf") -> PDF
                lower.endsWith(".txt") || lower.endsWith(".md") -> TXT
                mimeType?.contains("wordprocessingml") == true -> DOCX
                mimeType?.contains("msword") == true -> DOC
                mimeType?.contains("pdf") == true -> PDF
                else -> TXT
            }
        }
    }
}

data class ExtractedLine(
    val text: String,
    val isBold: Boolean = false,
    val isStrikethrough: Boolean = false,
    val hasCheckboxChecked: Boolean = false,
    val hasCheckboxUnchecked: Boolean = false,
    val sourceSection: String = "body", // body, table, header, footer, comment
    val tableRowCells: List<String>? = null
)

data class ExtractedDocument(
    val fileName: String,
    val format: DocumentFormat,
    val sha256: String,
    val lines: List<ExtractedLine>,
    val warnings: List<String> = emptyList()
)

fun interface PdfTextExtractor {
    fun extractText(bytes: ByteArray): String
}

class AndroidPdfBoxExtractor(private val context: Context) : PdfTextExtractor {
    override fun extractText(bytes: ByteArray): String {
        PDFBoxResourceLoader.init(context.applicationContext)
        PDDocument.load(ByteArrayInputStream(bytes)).use { document ->
            val stripper = PDFTextStripper().apply { sortByPosition = true }
            return stripper.getText(document)
        }
    }
}

/**
 * Pure local document reader supporting .docx, .doc, .pdf, and .txt without any cloud service.
 */
object DocumentExtractor {

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun extract(
        fileName: String,
        inputStream: InputStream,
        mimeType: String? = null,
        pdfExtractor: PdfTextExtractor? = null
    ): ExtractedDocument {
        val bytes = inputStream.readBytes()
        val format = DocumentFormat.fromFileName(fileName, mimeType)
        val sha256 = sha256Hex(bytes)

        return when (format) {
            DocumentFormat.DOCX -> extractDocx(fileName, bytes, sha256)
            DocumentFormat.DOC -> extractLegacyDoc(fileName, bytes, sha256)
            DocumentFormat.PDF -> extractPdf(fileName, bytes, sha256, pdfExtractor)
            DocumentFormat.TXT -> extractTextFile(fileName, bytes, sha256)
        }
    }

    private fun extractDocx(fileName: String, bytes: ByteArray, sha256: String): ExtractedDocument {
        val entries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val lower = entry.name.lowercase()
                    if (lower == "word/document.xml" ||
                        lower.startsWith("word/header") ||
                        lower.startsWith("word/footer") ||
                        lower == "word/comments.xml"
                    ) {
                        entries[entry.name] = zis.readBytes()
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val docXml = entries["word/document.xml"]
            ?: return ExtractedDocument(
                fileName,
                DocumentFormat.DOCX,
                sha256,
                emptyList(),
                listOf("Could not find word/document.xml inside this .docx archive.")
            )

        val lines = mutableListOf<ExtractedLine>()
        val warnings = mutableListOf<String>()

        // Headers first if any contain useful title/status notes
        entries.filterKeys { it.lowercase().startsWith("word/header") }.values.forEach { xml ->
            lines.addAll(parseWordXml(xml, "header"))
        }

        // Main body (paragraphs + tables in document order)
        lines.addAll(parseWordXml(docXml, "body"))

        // Footers & comments if present
        entries.filterKeys { it.lowercase().startsWith("word/footer") }.values.forEach { xml ->
            lines.addAll(parseWordXml(xml, "footer"))
        }
        entries["word/comments.xml"]?.let { xml ->
            lines.addAll(parseWordXml(xml, "comment"))
        }

        if (lines.isEmpty()) {
            warnings.add("No readable text was found in this .docx document.")
        }

        return ExtractedDocument(fileName, DocumentFormat.DOCX, sha256, lines, warnings)
    }

    private fun parseWordXml(xmlBytes: ByteArray, section: String): List<ExtractedLine> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            try {
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setFeature("http://xml.org/sax/features/external-general-entities", false)
                setFeature("http://xml.org/sax/features/external-parameter-entities", false)
            } catch (_: Exception) {
                // Ignore unsupported parser features on Android XML implementations
            }
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
        val root = doc.documentElement
        val container = findDirectChildByLocalName(root, "body") ?: root

        val out = mutableListOf<ExtractedLine>()
        val children = container.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val el = node as Element
            when (el.localName) {
                "p" -> parseParagraphElement(el, section)?.let { out.add(it) }
                "tbl" -> parseTableElement(el, out)
                "sdt" -> {
                    // Structured document tag wrapping paragraphs/checkboxes
                    val content = findDirectChildByLocalName(el, "sdtContent")
                    val checked = detectSdtCheckbox(el)
                    if (content != null) {
                        val cNodes = content.childNodes
                        for (j in 0 until cNodes.length) {
                            val cn = cNodes.item(j)
                            if (cn.nodeType == Node.ELEMENT_NODE && cn.localName == "p") {
                                parseParagraphElement(cn as Element, section, checked)?.let { out.add(it) }
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    private fun parseTableElement(tbl: Element, out: MutableList<ExtractedLine>) {
        val rows = findDirectChildrenByLocalName(tbl, "tr")
        for (row in rows) {
            val cells = findDirectChildrenByLocalName(row, "tc")
            val cellTexts = mutableListOf<String>()
            var rowChecked = false
            var rowUnchecked = false
            var rowBold = false
            var rowStrike = false

            for (cell in cells) {
                val cellLines = mutableListOf<ExtractedLine>()
                val nodes = cell.childNodes
                for (i in 0 until nodes.length) {
                    val cn = nodes.item(i)
                    if (cn.nodeType != Node.ELEMENT_NODE) continue
                    when (cn.localName) {
                        "p" -> parseParagraphElement(cn as Element, "table")?.let { cellLines.add(it) }
                        "tbl" -> parseTableElement(cn as Element, cellLines)
                        "sdt" -> {
                            val cb = detectSdtCheckbox(cn as Element)
                            if (cb == true) rowChecked = true
                            if (cb == false) rowUnchecked = true
                            val content = findDirectChildByLocalName(cn, "sdtContent")
                            content?.let {
                                findDirectChildrenByLocalName(it, "p").forEach { p ->
                                    parseParagraphElement(p, "table", cb)?.let { pl -> cellLines.add(pl) }
                                }
                            }
                        }
                    }
                }
                if (cellLines.any { it.hasCheckboxChecked }) rowChecked = true
                if (cellLines.any { it.hasCheckboxUnchecked }) rowUnchecked = true
                if (cellLines.any { it.isBold }) rowBold = true
                if (cellLines.any { it.isStrikethrough }) rowStrike = true
                cellTexts.add(cellLines.joinToString(" | ") { it.text }.trim())
            }

            val joined = cellTexts.filter { it.isNotEmpty() }.joinToString("  |  ")
            if (joined.isNotBlank() || rowChecked || rowUnchecked) {
                out.add(
                    ExtractedLine(
                        text = joined,
                        isBold = rowBold,
                        isStrikethrough = rowStrike,
                        hasCheckboxChecked = rowChecked,
                        hasCheckboxUnchecked = rowUnchecked,
                        sourceSection = "table",
                        tableRowCells = cellTexts
                    )
                )
            }
        }
    }

    private fun parseParagraphElement(
        p: Element,
        section: String,
        overrideCheckbox: Boolean? = null
    ): ExtractedLine? {
        val sb = StringBuilder()
        var hasTextRun = false
        var boldRuns = 0
        var totalRuns = 0
        var strikeRuns = 0
        var checked = overrideCheckbox == true
        var unchecked = overrideCheckbox == false

        fun walk(node: Node, inheritedCheckbox: Boolean? = null) {
            if (node.nodeType != Node.ELEMENT_NODE) return
            val el = node as Element
            when (el.localName) {
                "sdt" -> {
                    val cb = detectSdtCheckbox(el)
                    if (cb == true) checked = true
                    if (cb == false) unchecked = true
                    val content = findDirectChildByLocalName(el, "sdtContent")
                    if (content != null) {
                        val kids = content.childNodes
                        for (i in 0 until kids.length) walk(kids.item(i), cb)
                    }
                }
                "ffData" -> {
                    val cbEl = findDescendantByLocalName(el, "checkBox")
                    if (cbEl != null) {
                        val checkedEl = findDescendantByLocalName(cbEl, "checked")
                        val defaultEl = findDescendantByLocalName(cbEl, "default")
                        val valStr = checkedEl?.getAttributeByLocalName("val")
                            ?: defaultEl?.getAttributeByLocalName("val")
                        if (valStr == "1" || valStr.equals("true", ignoreCase = true)) checked = true
                        else unchecked = true
                    }
                }
                "r" -> {
                    val rText = StringBuilder()
                    val rPr = findDirectChildByLocalName(el, "rPr")
                    var runBold = false
                    var runStrike = false
                    if (rPr != null) {
                        val b = findDirectChildByLocalName(rPr, "b")
                        if (b != null) {
                            val bVal = b.getAttributeByLocalName("val")
                            runBold = bVal == null || (bVal != "0" && !bVal.equals("false", true))
                        }
                        val s = findDirectChildByLocalName(rPr, "strike")
                        if (s != null) {
                            val sVal = s.getAttributeByLocalName("val")
                            runStrike = sVal == null || (sVal != "0" && !sVal.equals("false", true))
                        }
                    }
                    val kids = el.childNodes
                    for (i in 0 until kids.length) {
                        val k = kids.item(i)
                        if (k.nodeType != Node.ELEMENT_NODE) continue
                        when (k.localName) {
                            "t" -> rText.append(k.textContent ?: "")
                            "tab" -> rText.append("   ")
                            "br", "cr" -> rText.append("\n")
                            "sym" -> {
                                val charAttr = (k as Element).getAttributeByLocalName("char")
                                if (charAttr != null) {
                                    when (charAttr.uppercase()) {
                                        "F0FE", "00FE", "2611", "2713", "2714" -> {
                                            checked = true
                                            rText.append("☑")
                                        }
                                        "F0A8", "00A8", "2610" -> {
                                            unchecked = true
                                            rText.append("☐")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    val str = rText.toString()
                    if (str.isNotBlank()) {
                        hasTextRun = true
                        totalRuns++
                        if (runBold) boldRuns++
                        if (runStrike) strikeRuns++
                    }
                    sb.append(str)
                }
                else -> {
                    val kids = el.childNodes
                    for (i in 0 until kids.length) walk(kids.item(i), inheritedCheckbox)
                }
            }
        }

        val kids = p.childNodes
        for (i in 0 until kids.length) walk(kids.item(i))

        val text = sb.toString().replace("\u200B", "").trim()
        if (text.isEmpty() && !checked && !unchecked) return null

        return ExtractedLine(
            text = text,
            isBold = hasTextRun && boldRuns > 0 && boldRuns >= totalRuns,
            isStrikethrough = hasTextRun && strikeRuns > 0 && strikeRuns >= totalRuns,
            hasCheckboxChecked = checked,
            hasCheckboxUnchecked = unchecked,
            sourceSection = section
        )
    }

    private fun detectSdtCheckbox(sdt: Element): Boolean? {
        val pr = findDirectChildByLocalName(sdt, "sdtPr") ?: return null
        val cb = findDescendantByLocalName(pr, "checkbox") ?: return null
        val checked = findDescendantByLocalName(cb, "checked") ?: return null
        val v = checked.getAttributeByLocalName("val") ?: return null
        return v == "1" || v.equals("true", ignoreCase = true)
    }

    private fun extractPdf(
        fileName: String,
        bytes: ByteArray,
        sha256: String,
        pdfExtractor: PdfTextExtractor?
    ): ExtractedDocument {
        if (pdfExtractor == null) {
            return ExtractedDocument(
                fileName,
                DocumentFormat.PDF,
                sha256,
                emptyList(),
                listOf("PDF extraction requires the PDF reader component. Please pass a PdfTextExtractor.")
            )
        }
        return try {
            val text = pdfExtractor.extractText(bytes)
            val lines = text.lines()
                .map { it.replace("\u200B", "").trim() }
                .filter { it.isNotEmpty() }
                .map { ExtractedLine(text = it, sourceSection = "pdf") }
            val warnings = mutableListOf<String>()
            if (lines.isEmpty()) {
                warnings.add("No selectable text was found in this PDF. Scanned image-only PDFs cannot be parsed without OCR.")
            } else {
                warnings.add("Visual checkbox styling inside PDFs may not always extract as text; please confirm completion status in the preview.")
            }
            ExtractedDocument(fileName, DocumentFormat.PDF, sha256, lines, warnings)
        } catch (e: Exception) {
            ExtractedDocument(
                fileName,
                DocumentFormat.PDF,
                sha256,
                emptyList(),
                listOf("Failed to read PDF: ${e.message ?: "unknown error"}")
            )
        }
    }

    private fun extractTextFile(fileName: String, bytes: ByteArray, sha256: String): ExtractedDocument {
        val charset: Charset = when {
            bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() -> Charsets.UTF_8
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> Charsets.UTF_16LE
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
        val text = String(bytes, charset).removePrefix("\uFEFF")
        val lines = text.lines()
            .map { it.replace("\u200B", "").trim() }
            .filter { it.isNotEmpty() }
            .map { ExtractedLine(text = it, sourceSection = "text") }
        return ExtractedDocument(fileName, DocumentFormat.TXT, sha256, lines)
    }

    /**
     * Pure-Kotlin legacy Word (.doc) extractor supporting OLE2/CFBF WordDocument streams
     * with a safe UTF-16LE / ASCII text run fallback for older Word variants.
     */
    private fun extractLegacyDoc(fileName: String, bytes: ByteArray, sha256: String): ExtractedDocument {
        val warnings = mutableListOf(
            "Legacy .doc format has limited formatting fidelity. Checkboxes, bolding, and table borders should be carefully reviewed in the preview."
        )
        // Check OLE2 magic bytes D0 CF 11 E0 A1 B1 1A E1
        val isOle = bytes.size >= 512 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()

        val extractedText = if (isOle) {
            extractTextFromOle2Doc(bytes) ?: fallbackExtractPrintableRuns(bytes)
        } else {
            // Could actually be an RTF or plain text renamed to .doc, or a .docx ZIP renamed to .doc
            if (bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                return extractDocx(fileName, bytes, sha256).let {
                    it.copy(
                        format = DocumentFormat.DOC,
                        warnings = it.warnings + "File had .doc extension but contained a modern .docx archive; parsed as .docx."
                    )
                }
            }
            fallbackExtractPrintableRuns(bytes)
        }

        val lines = extractedText.lines()
            .map { it.replace("\u0007", " | ").replace("\u200B", "").trim() }
            .filter { it.length >= 2 && it.any { ch -> ch.isLetterOrDigit() } }
            .map { ExtractedLine(text = it, sourceSection = "doc") }

        if (lines.isEmpty()) {
            warnings.add("No readable text could be extracted from this .doc file. Try saving it as .docx or .txt in Word and importing again.")
        }
        return ExtractedDocument(fileName, DocumentFormat.DOC, sha256, lines, warnings)
    }

    private fun extractTextFromOle2Doc(bytes: ByteArray): String? {
        return try {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val sectorShift = bb.getShort(30).toInt() and 0xFFFF
            val sectorSize = 1 shl sectorShift
            val numFatSectors = bb.getInt(44)
            val firstDirSector = bb.getInt(48)
            val firstDifatSector = bb.getInt(68)
            val numDifatSectors = bb.getInt(72)

            val fatSectors = mutableListOf<Int>()
            for (i in 0 until 109) {
                val s = bb.getInt(76 + i * 4)
                if (s >= 0) fatSectors.add(s)
            }
            var curDifat = firstDifatSector
            var difatCount = 0
            while (curDifat >= 0 && difatCount < numDifatSectors) {
                val offset = (curDifat + 1) * sectorSize
                if (offset + sectorSize > bytes.size) break
                val entriesPerSector = (sectorSize / 4) - 1
                for (i in 0 until entriesPerSector) {
                    val s = bb.getInt(offset + i * 4)
                    if (s >= 0) fatSectors.add(s)
                }
                curDifat = bb.getInt(offset + entriesPerSector * 4)
                difatCount++
            }

            val fat = IntArray(fatSectors.size * (sectorSize / 4))
            var fatIdx = 0
            for (sec in fatSectors.take(numFatSectors)) {
                val offset = (sec + 1) * sectorSize
                if (offset + sectorSize > bytes.size) break
                for (j in 0 until sectorSize / 4) {
                    if (fatIdx < fat.size) {
                        fat[fatIdx++] = bb.getInt(offset + j * 4)
                    }
                }
            }

            fun readChain(startSector: Int, maxLen: Int): ByteArray {
                val out = ArrayList<Byte>()
                var sec = startSector
                var guard = 0
                while (sec >= 0 && sec < fat.size && guard < 10000 && out.size < maxLen) {
                    val offset = (sec + 1) * sectorSize
                    if (offset + sectorSize > bytes.size) break
                    for (k in 0 until sectorSize) {
                        if (out.size >= maxLen) break
                        out.add(bytes[offset + k])
                    }
                    sec = fat[sec]
                    guard++
                }
                return out.toByteArray()
            }

            val dirBytes = readChain(firstDirSector, 1024 * 1024)
            var wordDocStart = -1
            var wordDocSize = 0
            var tableStart = -1
            var tableSize = 0
            var pos = 0
            while (pos + 128 <= dirBytes.size) {
                val nameLen = ByteBuffer.wrap(dirBytes, pos + 64, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                if (nameLen in 2..64) {
                    val name = String(dirBytes, pos, nameLen - 2, Charsets.UTF_16LE)
                    val startSec = ByteBuffer.wrap(dirBytes, pos + 116, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    val size = ByteBuffer.wrap(dirBytes, pos + 120, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    when (name) {
                        "WordDocument" -> {
                            wordDocStart = startSec
                            wordDocSize = size
                        }
                        "1Table", "0Table" -> {
                            if (tableStart < 0) {
                                tableStart = startSec
                                tableSize = size
                            }
                        }
                    }
                }
                pos += 128
            }

            if (wordDocStart < 0 || wordDocSize < 512) return null
            val wordDoc = readChain(wordDocStart, wordDocSize)
            val wbb = ByteBuffer.wrap(wordDoc).order(ByteOrder.LITTLE_ENDIAN)
            val flags = wbb.getShort(0x000A).toInt() and 0xFFFF
            val fWhichTblStm = (flags and 0x0200) != 0
            val ccpText = wbb.getInt(0x004C)
            val fcClx = wbb.getInt(0x01A2)
            val lcbClx = wbb.getInt(0x01A6)

            if (tableStart < 0 || lcbClx <= 0 || lcbClx > tableSize) {
                // Direct fallback reading from WordDocument stream fcMin..ccpText
                val fcMin = wbb.getInt(0x0018)
                if (fcMin in 0 until wordDoc.size && ccpText > 0 && fcMin + ccpText <= wordDoc.size) {
                    return String(wordDoc, fcMin, ccpText, Charsets.ISO_8859_1)
                        .replace('\r', '\n')
                }
                return null
            }

            // Re-locate exact table stream matching fWhichTblStm if both exist
            val targetName = if (fWhichTblStm) "1Table" else "0Table"
            pos = 0
            while (pos + 128 <= dirBytes.size) {
                val nameLen = ByteBuffer.wrap(dirBytes, pos + 64, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                if (nameLen in 2..64) {
                    val name = String(dirBytes, pos, nameLen - 2, Charsets.UTF_16LE)
                    if (name == targetName) {
                        tableStart = ByteBuffer.wrap(dirBytes, pos + 116, 4).order(ByteOrder.LITTLE_ENDIAN).int
                        tableSize = ByteBuffer.wrap(dirBytes, pos + 120, 4).order(ByteOrder.LITTLE_ENDIAN).int
                        break
                    }
                }
                pos += 128
            }

            val tableBytes = readChain(tableStart, tableSize)
            if (fcClx < 0 || fcClx + lcbClx > tableBytes.size) return null
            var p = fcClx
            val clxEnd = fcClx + lcbClx
            // Skip Grpprls (type 0x01)
            while (p < clxEnd && tableBytes[p].toInt() == 0x01) {
                if (p + 3 > clxEnd) return null
                val cb = ByteBuffer.wrap(tableBytes, p + 1, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                p += 3 + cb
            }
            if (p + 5 > clxEnd || tableBytes[p].toInt() != 0x02) return null
            val plcSize = ByteBuffer.wrap(tableBytes, p + 1, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val plcStart = p + 5
            if (plcSize < 12 || plcStart + plcSize > tableBytes.size) return null
            val n = (plcSize - 4) / 12
            val sb = StringBuilder()
            for (i in 0 until n) {
                val cpStart = ByteBuffer.wrap(tableBytes, plcStart + i * 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val cpEnd = ByteBuffer.wrap(tableBytes, plcStart + (i + 1) * 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val pcdOffset = plcStart + (n + 1) * 4 + i * 8
                val rawFc = ByteBuffer.wrap(tableBytes, pcdOffset + 2, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val isCompressed = (rawFc and 0x40000000) != 0
                val fc = rawFc and 0x3FFFFFFF
                val charCount = cpEnd - cpStart
                if (charCount <= 0) continue
                if (isCompressed) {
                    val byteOff = fc / 2
                    if (byteOff >= 0 && byteOff + charCount <= wordDoc.size) {
                        sb.append(String(wordDoc, byteOff, charCount, Charsets.ISO_8859_1))
                    }
                } else {
                    val byteLen = charCount * 2
                    if (fc >= 0 && fc + byteLen <= wordDoc.size) {
                        sb.append(String(wordDoc, fc, byteLen, Charsets.UTF_16LE))
                    }
                }
            }
            sb.toString().replace('\r', '\n').ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun fallbackExtractPrintableRuns(bytes: ByteArray): String {
        val text = String(bytes, Charsets.ISO_8859_1)
        val regex = Regex("[\\x20-\\x7E\\r\\n]{4,}")
        return regex.findAll(text)
            .map { it.value.trim() }
            .filter { line ->
                line.contains("Reading", true) ||
                    line.contains("Genesis", true) ||
                    line.contains("Exodus", true) ||
                    line.contains("Psalms", true) ||
                    line.contains("Jeremiah", true) ||
                    line.contains("Matthew", true) ||
                    line.matches(Regex(".*\\d{4}.*")) ||
                    line.any { it.isDigit() }
            }
            .joinToString("\n")
    }

    private fun findDirectChildByLocalName(parent: Element, localName: String): Element? {
        val kids = parent.childNodes
        for (i in 0 until kids.length) {
            val n = kids.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && n.localName == localName) return n as Element
        }
        return null
    }

    private fun findDirectChildrenByLocalName(parent: Element, localName: String): List<Element> {
        val out = mutableListOf<Element>()
        val kids = parent.childNodes
        for (i in 0 until kids.length) {
            val n = kids.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && n.localName == localName) out.add(n as Element)
        }
        return out
    }

    private fun findDescendantByLocalName(parent: Element, localName: String): Element? {
        val kids = parent.childNodes
        for (i in 0 until kids.length) {
            val n = kids.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) {
                val el = n as Element
                if (el.localName == localName) return el
                findDescendantByLocalName(el, localName)?.let { return it }
            }
        }
        return null
    }

    private fun Element.getAttributeByLocalName(localName: String): String? {
        val attrs = attributes
        for (i in 0 until attrs.length) {
            val attr = attrs.item(i)
            if (attr.localName == localName || attr.nodeName == localName || attr.nodeName.endsWith(":$localName")) {
                return attr.nodeValue
            }
        }
        return null
    }
}
