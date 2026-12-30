package app.learnstead.data

import app.learnstead.core.SourcePage
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory

/** Takes the text out of Word (.docx) and PowerPoint (.pptx) files, which are zipped XML. */
internal object DocumentReader {
    /** A small file can unzip to a huge one, so reading stops here. */
    private const val MOST_BYTES = 40_000_000
    private const val WORD = "word/document.xml"
    private const val SLIDES = "ppt/presentation.xml"
    private val WANTED = Regex("""word/document\.xml|ppt/presentation\.xml|ppt/_rels/presentation\.xml\.rels|ppt/slides/(_rels/)?slide\d+\.xml(\.rels)?|ppt/notesSlides/notesSlide\d+\.xml""")

    fun read(input: InputStream): List<SourcePage> {
        val files = try {
            unzip(input)
        } catch (e: IOException) {
            throw StudyException("This file couldn't be opened. It may be damaged.", e)
        } catch (e: IllegalArgumentException) {
            throw StudyException("This file couldn't be opened. It may be damaged.", e)
        }
        return try {
            when {
                WORD in files -> word(files.getValue(WORD))
                SLIDES in files -> slides(files)
                else -> throw StudyException("This kind of file can't be read. Choose a PDF, Word (.docx) or PowerPoint (.pptx) file.")
            }
        } catch (e: XmlPullParserException) {
            throw StudyException("This file couldn't be opened. It may be damaged.", e)
        }
    }

    private fun unzip(input: InputStream): Map<String, ByteArray> {
        val files = mutableMapOf<String, ByteArray>()
        var room = MOST_BYTES
        ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                if (!WANTED.matches(entry.name)) return@forEach
                val data = zip.readNBytesOrFail(room)
                room -= data.size
                files[entry.name] = data
            }
        }
        return files
    }

    private fun InputStream.readNBytesOrFail(most: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16_384)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > most) throw StudyException("This file is too large. Choose a shorter one.")
            out.write(buffer, 0, n)
        }
    }

    private fun parser(xml: ByteArray): XmlPullParser =
        XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }.newPullParser().apply { setInput(xml.inputStream(), null) }

    /** Goes through all tags. "Fallback" repeats a drawing for old versions of Office, so it is left out. */
    private inline fun XmlPullParser.each(onStart: (String) -> Unit, onEnd: (String) -> Unit) {
        while (next() != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG) {
                if (name == "Fallback") skip() else onStart(name)
            } else if (eventType == XmlPullParser.END_TAG) onEnd(name)
        }
    }

    private fun XmlPullParser.skip() {
        val end = depth
        while (!(next() == XmlPullParser.END_TAG && depth == end)) if (eventType == XmlPullParser.END_DOCUMENT) return
    }

    private fun XmlPullParser.value(name: String): String? = (0 until attributeCount).firstOrNull { getAttributeName(it) == name }?.let(::getAttributeValue)

    private fun word(xml: ByteArray): List<SourcePage> {
        val pages = mutableListOf<String>()
        val page = StringBuilder()
        fun turn() {
            // Word marks one page end in two ways, one after the other.
            if (page.isBlank()) return
            pages += page.toString().trim()
            page.clear()
        }
        val p = parser(xml)
        p.each(
            onStart = {
                when (it) {
                    "t" -> page.append(p.nextText())
                    "tab" -> if (page.isNotEmpty()) page.append(' ')
                    "br" -> if (p.value("type") == "page") turn() else page.append('\n')
                    "lastRenderedPageBreak" -> turn()
                }
            },
            onEnd = {
                when (it) {
                    "p" -> page.append('\n')
                    "tc" -> { while (page.endsWith("\n")) page.setLength(page.length - 1); page.append(" | ") }
                    "tr" -> { page.setLength(page.trimEnd(' ', '|').length); page.append('\n') }
                }
            },
        )
        turn()
        // Files from other programs have no page ends in them.
        if (pages.size == 1) return PageReader.pagesFromNotes(pages.single().replace("\n", "\n\n")).map { it.copy(text = it.text.replace("\n\n", "\n")) }
        return pages.mapIndexed { i, text -> SourcePage(i + 1, text) }
    }

    private fun links(files: Map<String, ByteArray>, name: String): Map<String, String> {
        val found = mutableMapOf<String, String>()
        val p = parser(files[name] ?: return found)
        p.each({ if (it == "Relationship") p.value("Id")?.let { id -> found[id] = p.value("Target").orEmpty().substringAfterLast('/') } }, {})
        return found
    }

    private fun slides(files: Map<String, ByteArray>): List<SourcePage> {
        val names = links(files, "ppt/_rels/presentation.xml.rels")
        val order = mutableListOf<String>()
        val p = parser(files.getValue(SLIDES))
        p.each(
            { tag ->
                if (tag == "sldId") {
                    val link = (0 until p.attributeCount).firstOrNull { p.getAttributeName(it) == "id" && p.getAttributeNamespace(it).isNotEmpty() }?.let(p::getAttributeValue)
                    names[link]?.let(order::add)
                }
            },
            {},
        )
        return order.mapIndexed { i, name ->
            val notes = links(files, "ppt/slides/_rels/$name.rels").values.firstOrNull { it.startsWith("notesSlide") }?.let { files["ppt/notesSlides/$it"] }
            val text = listOfNotNull(files["ppt/slides/$name"]?.let(::slideText), notes?.let(::slideText)).filter { it.isNotBlank() }
            SourcePage(i + 1, text.joinToString("\n"))
        }
    }

    private fun slideText(xml: ByteArray): String {
        val text = StringBuilder()
        var inField = false
        val p = parser(xml)
        p.each(
            onStart = {
                when (it) {
                    // Slide numbers and dates.
                    "fld" -> inField = true
                    "t" -> { val part = p.nextText(); if (!inField) text.append(part) }
                    "br" -> text.append('\n')
                }
            },
            onEnd = {
                when (it) {
                    "fld" -> inField = false
                    "p" -> if (text.isNotEmpty() && !text.endsWith("\n")) text.append('\n')
                }
            },
        )
        return text.toString().trim()
    }
}
