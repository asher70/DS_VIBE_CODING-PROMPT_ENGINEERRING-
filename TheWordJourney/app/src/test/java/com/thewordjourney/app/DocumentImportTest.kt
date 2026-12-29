package com.thewordjourney.app

import com.thewordjourney.app.data.importer.*
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocumentImportTest {

    @Test
    fun `imports optional external sample docx when SAMPLE_DOCX_PATH is set`() {
        val samplePath = System.getenv("SAMPLE_DOCX_PATH")
        org.junit.Assume.assumeTrue("Set SAMPLE_DOCX_PATH to test an external personal .docx locally", !samplePath.isNullOrBlank())
        val sampleFile = File(samplePath!!)
        assertTrue("Sample docx should exist at SAMPLE_DOCX_PATH", sampleFile.exists())

        val extracted = sampleFile.inputStream().use {
            DocumentExtractor.extract(sampleFile.name, it)
        }
        assertEquals(DocumentFormat.DOCX, extracted.format)
        val preview = ReadingPlanImporter.parseDocument(extracted)
        assertTrue("Expected at least one parsed reading entry", preview.assignments.isNotEmpty())
        assertTrue("Unexpected parse issues: ${preview.parseIssues}", preview.parseIssues.isEmpty())
    }

    @Test
    fun `imports docx with checkboxes, tables, keywords, and ambiguous status`() {
        val docXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"
                        xmlns:w14="http://schemas.microsoft.com/office/word/2010/wordml">
              <w:body>
                <w:tbl>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Reading</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Passage</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Status</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Reading 1</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Genesis 1-3</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:sdt><w:sdtPr><w14:checkbox><w14:checked w14:val="1"/></w14:checkbox></w:sdtPr><w:sdtContent><w:r><w:t>☑</w:t></w:r></w:sdtContent></w:sdt></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Reading 2</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Jeremiah 35-37</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>[x] Completed</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Reading 3</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Jeremiah 45, 46, 47</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Done Pending</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Reading 4</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Isaiah 1-3</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>☐ Pending</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
              </w:body>
            </w:document>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("word/document.xml"))
            zos.write(docXml)
            zos.closeEntry()
        }

        val extracted = DocumentExtractor.extract("plan_table.docx", ByteArrayInputStream(baos.toByteArray()))
        val preview = ReadingPlanImporter.parseDocument(extracted)

        assertEquals(4, preview.assignments.size)
        assertEquals(DetectedCompletionStatus.COMPLETED, preview.assignments[0].detectedStatus)
        assertEquals(DetectedCompletionStatus.COMPLETED, preview.assignments[1].detectedStatus)
        assertEquals(DetectedCompletionStatus.UNCERTAIN, preview.assignments[2].detectedStatus) // conflicting marks!
        assertEquals(DetectedCompletionStatus.PENDING, preview.assignments[3].detectedStatus)
        assertEquals(3, preview.assignments[1].chapterCount)
        assertEquals(3, preview.assignments[2].chapterCount)
    }

    @Test
    fun `imports txt files with UTF-8 BOM and explicit cutoff directive`() {
        val text = "\uFEFFCompleted readings up to: 2\n" +
            "Reading 1: Genesis 1-3\n" +
            "Reading 2: Exodus 1-2\n" +
            "Reading 3: Leviticus 1\n"
        val extracted = DocumentExtractor.extract("plan.txt", ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))
        val preview = ReadingPlanImporter.parseDocument(extracted)

        assertEquals(3, preview.assignments.size)
        assertTrue(preview.assignments[0].confirmedCompleted)
        assertTrue(preview.assignments[1].confirmedCompleted)
        assertFalse(preview.assignments[2].confirmedCompleted)
        assertEquals(3, preview.nextPendingReadingNumber)
    }

    @Test
    fun `imports PDF via PdfTextExtractor`() {
        val pdfBytes = ByteArrayOutputStream().also { baos ->
            PDDocument().use { doc ->
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 12f)
                    cs.newLineAtOffset(50f, 700f)
                    cs.showText("Reading 1 - Jeremiah 35-37 [x]")
                    cs.newLineAtOffset(0f, -20f)
                    cs.showText("Reading 2 - Jeremiah 45-47 Pending")
                    cs.endText()
                }
                doc.save(baos)
            }
        }.toByteArray()

        val jvmPdfExtractor = PdfTextExtractor { bytes ->
            PDDocument.load(ByteArrayInputStream(bytes)).use { d -> PDFTextStripper().getText(d) }
        }
        val extracted = DocumentExtractor.extract("plan.pdf", ByteArrayInputStream(pdfBytes), "application/pdf", jvmPdfExtractor)
        val preview = ReadingPlanImporter.parseDocument(extracted)

        assertEquals(DocumentFormat.PDF, preview.sourceFormat)
        assertEquals(2, preview.assignments.size)
        assertTrue(preview.assignments[0].confirmedCompleted)
        assertFalse(preview.assignments[1].confirmedCompleted)
        assertEquals(2, preview.nextPendingReadingNumber)
    }

    @Test
    fun `imports legacy binary doc via OLE2 CFBF fallback`() {
        // Minimal fake OLE2 header with ASCII reading text runs inside to exercise fallback path cleanly
        val header = ByteArray(512)
        header[0] = 0xD0.toByte(); header[1] = 0xCF.toByte(); header[2] = 0x11.toByte(); header[3] = 0xE0.toByte()
        ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).putShort(30, 9) // sectorShift=9 (512B)
        val body = "\r\nReading 1: Genesis 1-2 [x]\r\nReading 2: Genesis 3-4 Pending\r\n".toByteArray(Charsets.ISO_8859_1)
        val combined = header + body

        val extracted = DocumentExtractor.extract("legacy.doc", ByteArrayInputStream(combined), "application/msword")
        val preview = ReadingPlanImporter.parseDocument(extracted)

        assertEquals(DocumentFormat.DOC, extracted.format)
        assertTrue(extracted.warnings.isNotEmpty())
        assertEquals(2, preview.assignments.size)
        assertTrue(preview.assignments[0].confirmedCompleted)
        assertFalse(preview.assignments[1].confirmedCompleted)
    }
}
