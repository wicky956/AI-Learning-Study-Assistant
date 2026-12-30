package app.learnstead.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import app.learnstead.core.SourcePage
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Turns files, photos and typed notes into page text, all on the phone. */
class PageReader(private val context: Context) {

    /** Looks at the first bytes, because the name and the type that other apps give are often wrong. */
    suspend fun readFile(uri: Uri): List<SourcePage> = withContext(Dispatchers.IO) {
        fun open() = try {
            context.contentResolver.openInputStream(uri)
        } catch (e: IOException) {
            throw StudyException("The file couldn't be opened. Choose it again.", e)
        } ?: throw StudyException("The file couldn't be opened. Choose it again.")
        val start = try {
            open().use { input -> ByteArray(8).let { it.copyOf(input.read(it).coerceAtLeast(0)) } }
        } catch (e: IOException) {
            throw StudyException("The file couldn't be opened. Choose it again.", e)
        }
        fun startsWith(vararg bytes: Int) = start.size >= bytes.size && bytes.indices.all { start[it] == bytes[it].toByte() }
        val pages = when {
            startsWith('P'.code, 'K'.code) -> DocumentReader.read(open())
            startsWith(0xD0, 0xCF, 0x11, 0xE0) -> throw StudyException("This is an old or locked Office file. Open it, save it as .docx, .pptx or PDF, and choose that one.")
            else -> return@withContext readPdf(uri)
        }
        if (pages.none { it.text.length >= MIN_PAGE_TEXT }) {
            throw StudyException("This file has no readable text, so it probably holds only pictures. Take photos of the pages instead.")
        }
        pages
    }

    suspend fun readPdf(uri: Uri): List<SourcePage> = withContext(Dispatchers.IO) {
        PDFBoxResourceLoader.init(context)
        val pages = try {
            val input = context.contentResolver.openInputStream(uri) ?: throw IOException("No data for $uri")
            input.use { stream ->
                PDDocument.load(stream).use { document ->
                    val stripper = PDFTextStripper()
                    (1..document.numberOfPages).map { number ->
                        ensureActive()
                        stripper.startPage = number
                        stripper.endPage = number
                        SourcePage(number, stripper.getText(document).trim())
                    }
                }
            }
        } catch (e: InvalidPasswordException) {
            throw StudyException("This PDF is locked with a password. Open an unlocked copy.", e)
        } catch (e: IOException) {
            throw StudyException("This PDF couldn't be read. Take a photo of the page instead.", e)
        }
        if (pages.none { it.text.length >= MIN_PAGE_TEXT }) {
            throw StudyException("This PDF has no readable text, so it is probably a scan. Take a photo of the page instead.")
        }
        pages
    }

    suspend fun readPhotos(uris: List<Uri>): List<SourcePage> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val pages = try {
            uris.mapIndexed { i, uri ->
                val image = withContext(Dispatchers.IO) { InputImage.fromFilePath(context, uri) }
                val text = suspendCancellableCoroutine { done ->
                    recognizer.process(image)
                        .addOnSuccessListener { done.resume(it.text) }
                        .addOnFailureListener { done.resumeWithException(it) }
                }
                SourcePage(i + 1, text.trim())
            }
        } catch (e: IOException) {
            throw StudyException("The photo couldn't be opened. Choose it again.", e)
        } catch (e: com.google.mlkit.common.MlKitException) {
            throw StudyException("The text in the photo couldn't be read. Try again.", e)
        } finally {
            recognizer.close()
        }
        if (pages.none { it.text.length >= MIN_PAGE_TEXT }) {
            throw StudyException("No text was found in the photo. Try a sharper photo in good light.")
        }
        return pages
    }

    /** A photo for the AI, small enough to send. */
    suspend fun small(uri: Uri): String = Photos.small(context, uri)

    fun fileName(uri: Uri): String {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        return name ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { '.' in it } ?: "File"
    }

    companion object {
        const val MIN_PAGE_TEXT = 15
        private const val TYPED_PAGE_LENGTH = 1600

        /** Typed notes have no pages, so they are cut at paragraph ends into pages of a normal length. */
        fun pagesFromNotes(text: String): List<SourcePage> {
            val pages = mutableListOf<String>()
            val current = StringBuilder()
            for (paragraph in text.trim().split(Regex("\n\\s*\n"))) {
                if (current.isNotEmpty() && current.length + paragraph.length > TYPED_PAGE_LENGTH) {
                    pages += current.toString()
                    current.clear()
                }
                if (current.isNotEmpty()) current.append("\n\n")
                current.append(paragraph.trim())
            }
            if (current.isNotBlank()) pages += current.toString()
            return pages.mapIndexed { i, page -> SourcePage(i + 1, page) }
        }
    }
}
