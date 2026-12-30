package app.learnstead

import android.content.Context
import android.net.Uri
import app.learnstead.data.PageReader
import app.learnstead.data.StudyException
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class PageReaderTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    private fun pdf(vararg pages: String): Uri {
        PDFBoxResourceLoader.init(context)
        val file = File.createTempFile("test", ".pdf", context.cacheDir)
        PDDocument().use { document ->
            pages.forEach { text ->
                val page = PDPage().also(document::addPage)
                if (text.isNotEmpty()) {
                    PDPageContentStream(document, page).use {
                        it.beginText()
                        it.setFont(PDType1Font.HELVETICA, 12f)
                        it.newLineAtOffset(50f, 700f)
                        it.showText(text)
                        it.endText()
                    }
                }
            }
            document.save(file)
        }
        return Uri.fromFile(file)
    }

    @Test
    fun readsEachPdfPageWithItsNumber() = runBlocking {
        val pages = PageReader(context).readPdf(pdf("Chapter 1 Cells are the unit of life.", "", "Glycolysis needs no oxygen."))
        assertEquals(listOf(1, 2, 3), pages.map { it.pageNumber })
        assertEquals("Chapter 1 Cells are the unit of life.", pages[0].text)
        assertEquals("Glycolysis needs no oxygen.", pages[2].text)
    }

    @Test
    fun scannedAndBrokenPdfsGiveAUsefulMessage() {
        val scan = assertThrows(StudyException::class.java) { runBlocking { PageReader(context).readPdf(pdf("", "")) } }
        assertTrue(scan.message!!.contains("photo"))
        val broken = File.createTempFile("broken", ".pdf", context.cacheDir).apply { writeText("not a pdf") }
        assertThrows(StudyException::class.java) { runBlocking { PageReader(context).readPdf(Uri.fromFile(broken)) } }
    }

    private fun office(vararg parts: Pair<String, String>): Uri {
        val file = File.createTempFile("test", ".bin", context.cacheDir)
        ZipOutputStream(file.outputStream()).use { zip ->
            parts.forEach { (name, xml) -> zip.putNextEntry(ZipEntry(name)); zip.write(xml.toByteArray()); zip.closeEntry() }
        }
        return Uri.fromFile(file)
    }

    @Test
    fun readsAWordFileWithPagesAndTables() = runBlocking {
        fun p(text: String) = "<w:p><w:r><w:t>$text</w:t></w:r></w:p>"
        val table = "<w:tbl><w:tr><w:tc>${p("Organ")}</w:tc><w:tc>${p("Task")}</w:tc></w:tr></w:tbl>"
        fun body(xml: String) = office("word/document.xml" to """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>$xml</w:body></w:document>""")
        val pages = PageReader(context).readFile(body(p("Cells &amp; life") + table + """<w:p><w:r><w:br w:type="page"/><w:t>Second page.</w:t></w:r></w:p>"""))
        assertEquals(listOf(1, 2), pages.map { it.pageNumber })
        assertEquals("Cells & life\nOrgan | Task", pages[0].text)
        assertEquals("Second page.", pages[1].text)
        assertThrows(StudyException::class.java) { runBlocking { PageReader(context).readFile(body(p(""))) } }
        Unit
    }

    @Test
    fun readsSlidesInTheirOrderWithTheSpeakerNotes() = runBlocking {
        val a = "xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\""
        fun slide(text: String) = "<p:sld xmlns:p=\"p\" $a><a:p><a:r><a:t>$text</a:t></a:r></a:p><a:p><a:fld type=\"slidenum\"><a:t>7</a:t></a:fld></a:p></p:sld>"
        fun links(vararg to: Pair<String, String>) = "<Relationships>" + to.joinToString("") { "<Relationship Id=\"${it.first}\" Target=\"${it.second}\"/>" } + "</Relationships>"
        val pages = PageReader(context).readFile(
            office(
                "ppt/presentation.xml" to """<p:presentation xmlns:p="p" xmlns:r="r"><p:sldIdLst><p:sldId id="256" r:id="rId2"/><p:sldId id="257" r:id="rId1"/></p:sldIdLst></p:presentation>""",
                "ppt/_rels/presentation.xml.rels" to links("rId1" to "slides/slide1.xml", "rId2" to "slides/slide2.xml"),
                "ppt/slides/slide1.xml" to slide("The end of the talk"), "ppt/slides/slide2.xml" to slide("The start of the talk"),
                "ppt/slides/_rels/slide2.xml.rels" to links("rId1" to "../notesSlides/notesSlide1.xml"),
                "ppt/notesSlides/notesSlide1.xml" to slide("Say hello first"),
            ),
        )
        assertEquals(listOf("The start of the talk\nSay hello first", "The end of the talk"), pages.map { it.text })
    }

    @Test
    fun otherFilesGiveAUsefulMessage() {
        fun message(uri: Uri) = assertThrows(StudyException::class.java) { runBlocking { PageReader(context).readFile(uri) } }.message!!
        assertTrue("Word" in message(office("xl/workbook.xml" to "<a/>")))
        val old = File.createTempFile("old", ".doc", context.cacheDir).apply { writeBytes(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 1, 2, 3, 4)) }
        assertTrue("old" in message(Uri.fromFile(old)))
    }

    @Test
    fun longNotesAreCutAtParagraphs() {
        val pages = PageReader.pagesFromNotes(List(5) { "x".repeat(700) }.joinToString("\n\n"))
        assertEquals(listOf(1402, 1402, 700), pages.map { it.text.length })
    }
}
