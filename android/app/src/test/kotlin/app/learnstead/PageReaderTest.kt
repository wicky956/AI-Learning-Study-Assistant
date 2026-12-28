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

    @Test
    fun longNotesAreCutAtParagraphs() {
        val pages = PageReader.pagesFromNotes(List(5) { "x".repeat(700) }.joinToString("\n\n"))
        assertEquals(listOf(1402, 1402, 700), pages.map { it.text.length })
    }
}
