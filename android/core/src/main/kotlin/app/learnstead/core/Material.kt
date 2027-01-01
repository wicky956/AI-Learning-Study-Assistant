package app.learnstead.core

const val MAX_PAGES_PER_SET = 20
private const val MAX_EXAM_PAGES = 60
private const val MAX_EXAM_CHARACTERS = 88_000
private const val MIN_EXAM_CHARACTERS = 1_000

/** A part of a document that fits in one study set. */
data class DocumentPart(val label: String, val firstPage: Int, val lastPage: Int)

object Material {
    /** The two choices of a question that practice without the AI asks when the pages are short. They always keep this order. */
    val RIGHT_OR_WRONG = listOf("True", "False")

    private val chapterHeading =
        Regex("""^\s*(chapter|unit|module|lecture|part)\s+(\d{1,3}|[ivxlc]{1,7})\b[^\n]{0,60}""", RegexOption.IGNORE_CASE)

    /**
     * Splits a document at its chapter headings. A chapter over 20 pages is split again,
     * and a document without headings is split every 20 pages.
     */
    fun split(pages: List<SourcePage>): List<DocumentPart> {
        if (pages.isEmpty()) return emptyList()
        val first = pages.first().pageNumber
        val last = pages.last().pageNumber
        val starts = mutableListOf<Pair<Int, String>>()
        for (page in pages) {
            val heading = chapterHeading.find(page.text)?.value?.trim() ?: continue
            // A heading repeated at the top of every page is a running header, not a new chapter.
            if (starts.lastOrNull()?.second?.equals(heading, ignoreCase = true) != true) {
                starts += page.pageNumber to heading
            }
        }
        if (starts.isEmpty()) return chunk(if (last - first < MAX_PAGES_PER_SET) "Full document" else null, first, last)
        val parts = mutableListOf<DocumentPart>()
        if (starts.first().first > first) parts += chunk("Introduction", first, starts.first().first - 1)
        starts.forEachIndexed { i, (start, title) ->
            val end = if (i + 1 < starts.size) starts[i + 1].first - 1 else last
            parts += chunk(title, start, end)
        }
        return parts
    }

    private fun chunk(title: String?, first: Int, last: Int): List<DocumentPart> {
        val ranges = (first..last step MAX_PAGES_PER_SET).map { it to minOf(last, it + MAX_PAGES_PER_SET - 1) }
        return ranges.mapIndexed { i, (a, b) ->
            val label = when {
                title == null -> "Part ${i + 1}"
                ranges.size == 1 -> title
                else -> "$title, part ${i + 1}"
            }
            DocumentPart(label, a, b)
        }
    }

    /**
     * True only when the quote really appears on the page that it names. Case, spacing and
     * punctuation are ignored, because PDF text and AI output differ in those.
     */
    fun isSupported(quote: String, sourcePage: Int, pages: List<SourcePage>): Boolean {
        val wanted = words(quote)
        if (wanted.size < 3) return false
        val page = pages.firstOrNull { it.pageNumber == sourcePage } ?: return false
        return " ${words(page.text).joinToString(" ")} ".contains(" ${wanted.joinToString(" ")} ")
    }

    /** Pages for a practice exam. When there are too many, it takes them evenly from the whole subject. */
    fun examPages(pages: List<SetPage>): List<SetPage> {
        var count = minOf(pages.size, MAX_EXAM_PAGES)
        while (count > 1) {
            val chosen = List(count) { i -> pages[i * pages.size / count] }
            if (chosen.sumOf { it.page.text.length } <= MAX_EXAM_CHARACTERS) return chosen
            count--
        }
        return pages.take(count)
    }

    fun hasEnoughForExam(pages: List<SetPage>) = pages.sumOf { it.page.text.length } >= MIN_EXAM_CHARACTERS

    fun isUsable(question: QuizQuestion, pages: List<SourcePage>): Boolean =
        question.question.isNotBlank() &&
            (question.choices.size == 4 || question.choices == RIGHT_OR_WRONG) &&
            question.choices.all { it.isNotBlank() } &&
            question.choices.map { it.trim().lowercase() }.distinct().size == question.choices.size &&
            question.correctIndex in question.choices.indices &&
            isSupported(question.supportingQuote, question.sourcePage, pages)

    private fun words(text: String): List<String> =
        text.lowercase().split(Regex("""[^\p{L}\p{N}]+""")).filter { it.isNotEmpty() }
}
