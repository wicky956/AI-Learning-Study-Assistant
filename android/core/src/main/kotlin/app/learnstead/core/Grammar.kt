package app.learnstead.core

import java.io.ByteArrayInputStream
import java.io.DataInputStream

/** The class of each word: NOUN, PROPN, VERB, AUX, ADJ, DET and so on (the Universal Dependencies names). */
class Tagged(val text: String, val words: List<Word>)

class Word(val text: String, val tag: String, val start: Int, val end: Int) {
    val lower = text.lowercase()
    val isNoun get() = tag == "NOUN" || tag == "PROPN"
    val isVerb get() = tag == "VERB" || tag == "AUX"
}

/**
 * Finds out what each word of an English sentence is, on the phone and without the internet.
 *
 * The weights come from the English model of Apache OpenNLP, packed by tools/make_grammar.py. The features and the
 * search are the ones of that model, written for this app, because its library is much larger than what is needed here.
 * The license is in the app's assets, licenses/opennlp.txt.
 */
class Grammar private constructor(private val tags: List<String>, private val scale: Float, private val weights: Map<String, ByteArray>) {
    fun read(text: String): Tagged {
        val found = TOKEN.findAll(text).toList()
        val tags = tag(found.map { it.value })
        return Tagged(text, found.mapIndexed { i, it -> Word(it.value, tags[i], it.range.first, it.range.last + 1) })
    }

    private class Path(val before: Path?, val tag: Int, val score: Double)

    /** The best of a few likely ways to read the sentence. */
    fun tag(words: List<String>): List<String> {
        var paths = listOf(Path(null, -1, 0.0))
        val sums = DoubleArray(tags.size)
        for (i in words.indices) {
            val fixed = fixedSums(words, i)
            paths = paths.flatMap { path ->
                fixed.copyInto(sums)
                if (path.tag >= 0) {
                    add("t=${tags[path.tag]}", sums)
                    path.before?.takeIf { it.tag >= 0 }?.let { add("t2=${tags[it.tag]},${tags[path.tag]}", sums) }
                }
                val top = sums.max()
                val all = Math.log(sums.sumOf { Math.exp(it - top) })
                sums.indices.sortedByDescending { sums[it] }.take(WIDTH).map { Path(path, it, path.score + sums[it] - top - all) }
            }.sortedByDescending { it.score }.take(WIDTH)
        }
        return generateSequence(paths.first()) { it.before }.takeWhile { it.tag >= 0 }.map { tags[it.tag] }.toList().asReversed()
    }

    private fun fixedSums(words: List<String>, i: Int): DoubleArray {
        val sums = DoubleArray(tags.size)
        val word = words[i]
        add("def", sums)
        for (n in 1..minOf(4, word.length)) {
            add("suf=${word.takeLast(n)}", sums)
            add("pre=${word.take(n)}", sums)
        }
        for (step in -2..2) {
            val at = i + step
            if (at !in words.indices) continue
            val where = if (step < 0) "p${-step}" else if (step > 0) "n$step" else ""
            add("${where}w=${words[at].lowercase()}", sums)
            if (at == 0) add("${where}S=begin", sums)
        }
        val shape = shape(word)
        add("wc=$shape", sums)
        add("w&c=${word.lowercase()},$shape", sums)
        return sums
    }

    private fun add(feature: String, sums: DoubleArray) {
        val row = weights[feature] ?: return
        for (k in row.indices step 2) sums[row[k].toInt()] += row[k + 1] * scale.toDouble()
    }

    private fun shape(word: String): String {
        val digits = word.count(Char::isDigit)
        return when {
            word.all { it.isLetter() && !it.isUpperCase() } -> "lc"
            digits == 2 -> "2d"
            digits == 4 -> "4d"
            digits > 0 -> if (word.any(Char::isLetter)) "an" else if ('-' in word) "dd" else if ('/' in word) "ds" else if (',' in word) "dc" else if ('.' in word) "dp" else "num"
            word.all(Char::isUpperCase) -> if (word.length == 1) "sc" else "ac"
            word.length == 2 && word[0].isUpperCase() && word[1] == '.' -> "cp"
            word.first().isUpperCase() -> "ic"
            else -> "other"
        }
    }

    companion object {
        private const val WIDTH = 3
        private val TOKEN = Regex("""\p{L}[\p{L}\p{N}]*(?:['’]\p{L}+)*|\d+(?:[.,]\d+)*|[^\s\p{L}\d]""")

        fun load(): Grammar = Grammar::class.java.getResourceAsStream("/app/learnstead/core/grammar.bin")!!.use { file ->
            val from = DataInputStream(ByteArrayInputStream(file.readBytes()))
            fun text(size: Int) = ByteArray(size).also(from::readFully)
            val scale = from.readFloat()
            val tags = List(from.readUnsignedByte()) { String(text(from.readUnsignedByte())) }
            val count = from.readInt()
            val weights = HashMap<String, ByteArray>(count * 4 / 3 + 1)
            var last = ByteArray(0)
            repeat(count) {
                // Only the part that differs from the name before is in the file.
                last = last.copyOf(from.readUnsignedByte()) + text(from.readUnsignedByte())
                weights[String(last)] = text(from.readUnsignedByte() * 2)
            }
            Grammar(tags, scale, weights)
        }
    }
}
