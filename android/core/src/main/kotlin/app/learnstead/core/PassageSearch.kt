package app.learnstead.core

import kotlin.math.ln

/** A page together with the study set it belongs to. */
data class SetPage(val setId: String, val page: SourcePage)

/** Word search over the student's own pages, so the tutor gets only the parts it needs. */
object PassageSearch {
    const val MAX_PASSAGES = 4
    private const val PASSAGE_LENGTH = 1400

    private val commonWords = (
        "a about an and are as at be been but by can could did do does explain for from give had has have how i if in into is it its " +
            "me more my not of on or please show so tell than that the their them then there these they this to was were what when where " +
            "which who why will with would you your example simpler"
        ).split(' ').toSet()

    /**
     * The best passages for the question, best first. Two pages with the same number never come
     * together, because the tutor names a page by its number.
     */
    fun find(question: String, pages: List<SetPage>): List<SetPage> {
        val wanted = terms(question).toSet()
        if (wanted.isEmpty()) return emptyList()
        val pageTerms = pages.map { terms(it.page.text) }
        // A word that is on few pages says more about where the answer is.
        val weight = wanted.associateWith { word -> ln(1.0 + pages.size.toDouble() / (1 + pageTerms.count { word in it })) }
        return pages.zip(pageTerms)
            .map { (page, terms) -> page to wanted.sumOf { word -> weight.getValue(word) * minOf(terms.count { it == word }, 3) } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.page.pageNumber }
            .take(MAX_PASSAGES)
            .map { it.copy(page = it.page.copy(text = excerpt(it.page.text, wanted))) }
    }

    /** The page cut to the part that fits the question. */
    fun cut(question: String, page: SetPage): SetPage =
        page.copy(page = page.page.copy(text = excerpt(page.page.text, terms(question).toSet())))

    /** True when one title has all the words of the other, such as "Enzymes" and "How enzymes work". */
    fun sameTopic(one: String, other: String): Boolean {
        val a = terms(one).toSet()
        val b = terms(other).toSet()
        return a.isNotEmpty() && b.isNotEmpty() && (a.containsAll(b) || b.containsAll(a))
    }

    /** The position of the text that shares most words with the question, or null when none does. */
    fun closest(question: String, texts: List<String>): Int? {
        val wanted = terms(question).toSet()
        val shared = texts.map { text -> terms(text).toSet().count { it in wanted } }
        return shared.indices.maxByOrNull { shared[it] }?.takeIf { shared[it] > 0 }
    }

    /** The part of a long page that holds most of the wanted words. */
    private fun excerpt(text: String, wanted: Set<String>): String {
        if (text.length <= PASSAGE_LENGTH) return text
        val starts = (0..text.length - PASSAGE_LENGTH step PASSAGE_LENGTH / 4) + (text.length - PASSAGE_LENGTH)
        val best = starts.maxBy { start -> terms(text.substring(start, start + PASSAGE_LENGTH)).count { it in wanted } }
        return text.substring(best, best + PASSAGE_LENGTH)
    }

    private fun terms(text: String): List<String> =
        text.lowercase().split(Regex("""[^\p{L}\p{N}]+"""))
            .filter { it.length > 1 && it !in commonWords }
            .map(::stem)

    /** Treats "enzymes" and "enzyme" as the same word. */
    private fun stem(word: String) = when {
        word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > 3 && word.endsWith("s") && !word.endsWith("ss") -> word.dropLast(1)
        else -> word
    }
}
