package app.learnstead.core

import kotlin.test.Test
import kotlin.test.assertEquals

class GrammarTest {
    private val grammar = Grammar.load()

    /** The expected classes are the ones that Apache OpenNLP 2.5.4 gives with the same model. */
    @Test
    fun readsLikeTheOriginal() {
        val expected = mapOf(
            "The nucleus controls the cell." to "DET NOUN VERB DET NOUN PUNCT",
            "In 1665, Robert Hooke described small cells in cork." to "ADP NUM PUNCT PROPN PROPN VERB ADJ NOUN ADP NOUN PUNCT",
            "Plants can quickly store sugar and use it later." to "NOUN AUX ADV VERB ADJ CCONJ VERB PRON ADV PUNCT",
            "The British Parliament passed three new laws because workers protested." to "DET ADJ NOUN VERB NUM ADJ NOUN SCONJ NOUN VERB PUNCT",
        )
        for ((text, tags) in expected) assertEquals(tags, grammar.read(text).words.joinToString(" ") { it.tag }, text)
    }

    @Test
    fun wordsKnowTheirPlace() {
        val text = "Robert Hooke’s book, printed in 1665, shows well-known cells (cork)."
        val read = grammar.read(text)
        assertEquals(read.words.map { it.text }, read.words.map { text.substring(it.start, it.end) })
        assertEquals(listOf("Robert", "Hooke’s", "book", ",", "printed", "in", "1665"), read.words.take(7).map { it.text })
        assertEquals(emptyList(), grammar.read("").words)
    }
}
