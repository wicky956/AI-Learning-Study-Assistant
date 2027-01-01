package app.learnstead.core

import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.EOFException
import kotlin.math.abs
import kotlin.math.min

/** What was read on a page, with the words that were put right, and the ones that the student should look at. */
data class CheckedText(val text: String, val fixes: List<Fix>, val unsure: List<String>) {
    data class Fix(val read: String, val now: String)
}

/**
 * Finds words that a camera read wrongly, such as "netuork", and puts them right.
 *
 * A word is changed only when it is no English word and one word is clearly nearer than all others. Everything else stays as it
 * was read and is shown to the student. The words come from the list of SymSpell, packed by tools/make_words.py; the license
 * is in the app's assets, licenses/symspell.txt.
 */
class Spelling private constructor(private val words: Map<String, Int>) {
    private val byLength = words.keys.groupBy { it.length }.mapValues { (_, all) -> all.toTypedArray() to IntArray(all.size) { letters(all[it]) } }

    fun knows(word: String): Boolean {
        val plain = word.lowercase()
        if (plain in words) return true
        // "student's", "self-made"
        val parts = plain.split('\'', '’', '-').filter { it.isNotEmpty() }
        if (parts.size > 1) return parts.all { it.length == 1 || it in words || it in ENDINGS }
        return ENDS.any { (end, base) -> plain.endsWith(end) && plain.length - end.length >= 3 && plain.dropLast(end.length) + base in words }
    }

    /**
     * [known] are words that are surely right, such as the ones of the topic's name. [doubted] are words that the camera itself was not sure of.
     */
    fun check(text: String, known: String = "", doubted: Set<String> = emptySet()): CheckedText {
        val all = WORD.findAll(text).map { it.value.lowercase() }.toList()
        // This is a list of English words, so text in another language stays as it is.
        if (all.isEmpty() || all.count { it in words } * 2 < all.size) return CheckedText(text, emptyList(), emptyList())
        val near = (all + WORD.findAll(known.lowercase()).map { it.value }).filter { it.length >= 4 && it in words }.toSet()
        val fixes = linkedSetOf<CheckedText.Fix>()
        val unsure = linkedSetOf<String>()
        val made = WORD.replace(joined(text, fixes)) { match ->
            val word = match.value
            val now = when {
                knows(word) -> word.also { if (it in doubted && it.length >= 3) unsure += it }
                else -> fix(word, near, opens(text, match.range.first)).also { if (it == null && looksWrong(word)) unsure += word }
            }
            if (now != null && now != word) fixes += CheckedText.Fix(word, now)
            now ?: word
        }
        return CheckedText(made, fixes.toList(), unsure.toList())
    }

    /** Not a word of the list, but close to one: probably misspelled. A new technical word is not close to any. */
    fun isDoubtful(word: String): Boolean = word.length >= 4 && word.all { it.isLowerCase() } && !knows(word) && candidates(word, 1.0, emptySet()).any { it.cost <= 0.6 || words.getValue(it.word) > OFTEN }

    private fun looksWrong(word: String) = word.length >= 4 && word.all { it.isLowerCase() || it.isDigit() || it == '-' } && (word.count(Char::isLetter) >= 3 && word.any(Char::isDigit) || candidates(word, if (word.length < 8) 1.0 else 1.5, emptySet()).isNotEmpty())

    private fun opens(text: String, at: Int) = text.substring(0, min(at, text.length)).trimEnd(' ', '•', '-', '*').let { it.isEmpty() || it.last() in "\n.!?:" }

    /** "pho tosynthesis", but only where one part is no word alone. */
    private fun joined(text: String, fixes: MutableSet<CheckedText.Fix>): String {
        val made = StringBuilder(text)
        for ((one, two) in WORD.findAll(text).toList().zipWithNext().asReversed()) {
            val whole = one.value + two.value
            if (two.range.first != one.range.last + 2 || text[two.range.first - 1] != ' ' || two.value.any { !it.isLowerCase() } || one.value.length < 2 || two.value.length < 2) continue
            if (knows(one.value) && knows(two.value) || (words[whole.lowercase()] ?: 0) < RARE) continue
            made.deleteCharAt(two.range.first - 1)
            fixes += CheckedText.Fix("${one.value} ${two.value}", whole)
        }
        return made.toString()
    }

    private class Candidate(val word: String, val cost: Double, val score: Double)

    private fun candidates(word: String, most: Double, near: Set<String>): List<Candidate> {
        // Most of the words share too few letters, which is quick to see.
        val own = letters(word)
        val allowed = (most / LITTLE).toInt() * 3
        val close = (word.length - 2..word.length + 2).flatMap { length ->
            val (all, masks) = byLength[length] ?: return@flatMap emptyList()
            all.indices.filter { (masks[it] xor own).countOneBits() <= allowed }.map { all[it] }
        }
        return close.mapNotNull { other ->
            val cost = distance(word, other, most)
            if (cost > most) null else Candidate(other, cost, words.getValue(other) / 8.0 - 7 * cost + if (other in near || near.any { it.length >= 5 && other.startsWith(it) || other.length >= 5 && it.startsWith(other) }) 5.0 else 0.0)
        }.sortedByDescending { it.score }
    }

    private fun fix(word: String, near: Set<String>, opens: Boolean): String? {
        val capital = word.first().isUpperCase()
        val shout = word.length > 1 && word.all { !it.isLowerCase() }
        val digits = word.any(Char::isDigit)
        // Short forms, names and formulas are not in the list and are fine.
        if (word.length < 4 || shout && word.length < 6 || digits && word.count(Char::isLetter) < word.count(Char::isDigit) * 2 + 2 || '-' in word || '’' in word || '\'' in word) return null
        val plain = word.lowercase()
        val most = when {
            capital && !opens -> 0.5
            capital || word.length <= 5 -> 0.6
            word.length <= 7 -> 1.0
            else -> 1.5
        }
        if (!capital) split(plain)?.let { return it }
        val found = candidates(plain, most, near)
        val best = found.firstOrNull()?.takeIf { it.score - (found.getOrNull(1)?.score ?: -99.0) >= AHEAD && (words.getValue(it.word) >= RARE || it.word in near) }?.word
            // Most plural forms are not in the list.
            ?: return if (plain.length > 5 && plain.endsWith('s') && !shout) fix(word.dropLast(1), near, opens)?.plus("s") else null
        return if (shout) best.uppercase() else if (capital) best.replaceFirstChar(Char::uppercase) else best
    }

    /** "ofthe" */
    private fun split(word: String): String? = (2..word.length - 2).map { word.take(it) to word.drop(it) }
        .filter { (a, b) -> (words[a] ?: 0) > OFTEN && (words[b] ?: 0) > OFTEN && (a in SMALL || b in SMALL) }
        .singleOrNull()?.let { (a, b) -> "$a $b" }

    companion object {
        /** In the file, the logarithm of how often a word is used, times 8. */
        private const val RARE = 105
        private const val OFTEN = 145
        private const val AHEAD = 2.5
        private const val LITTLE = 0.4
        private val WORD = Regex("""[\p{L}\d]*\p{L}[\p{L}\d]*(?:['’-][\p{L}\d]*\p{L}[\p{L}\d]*)*""")
        private val ENDINGS = setOf("s", "t", "re", "ve", "ll", "d", "m")
        private val ENDS = listOf("s" to "", "es" to "", "ies" to "y", "ed" to "", "ed" to "e", "ing" to "", "ing" to "e", "ly" to "", "isation" to "ization", "ise" to "ize", "ised" to "ized", "ises" to "izes", "ising" to "izing", "yse" to "yze", "ysed" to "yzed")
        private val SMALL = setOf("of", "the", "and", "in", "is", "to", "are", "for", "by", "with", "on", "from", "an", "as", "it", "or")

        private fun letters(word: String) = word.fold(0) { all, it -> if (it in 'a'..'z') all or (1 shl (it - 'a')) else all }

        /** What looks alike in handwriting and in a blurred photo: one letter for another, and two letters for one. */
        private val ALIKE = Array(128) { DoubleArray(128) { 1.0 } }.also { all ->
            for (i in 0..127) all[i][i] = 0.0
            for (pair in "uw vw uv nu nr rv hn ao eo ce ec il lt ft tl ij gq gy qy sz bh hk mn oa ei sr".split(' ')) {
                all[pair[0].code][pair[1].code] = LITTLE
                all[pair[1].code][pair[0].code] = LITTLE
            }
            for (pair in "0o 1l 1i 5s 8b 6b 9g 2z 4a 7t 3e".split(' ')) all[pair[0].code][pair[1].code] = LITTLE / 2
        }
        private val TWO_FOR_ONE = "rnm cld vvw uuw lih iiu nnm nim inm lck old iuw rin cia".split(' ').map { (it[0].code shl 14) or (it[1].code shl 7) or it[2].code }.toSet()
        private fun isTwoForOne(a: Char, b: Char, one: Char) = ((a.code shl 14) or (b.code shl 7) or one.code) in TWO_FOR_ONE

        /** How far apart two words are. Letters that look alike cost less than others. It stops when it is more than [most]. */
        internal fun distance(read: String, word: String, most: Double): Double {
            if (abs(read.length - word.length) > 2 || read.any { it.code > 127 }) return 9.0
            var twoBack = DoubleArray(word.length + 1) { 9.0 }
            var back = DoubleArray(word.length + 1) { it.toDouble() }
            var now = DoubleArray(word.length + 1)
            for (i in 1..read.length) {
                val letter = read[i - 1]
                val before = if (i > 1) read[i - 2] else ' '
                now.fill(9.0)
                if (i <= 2) now[0] = i.toDouble()
                var least = now[0]
                for (j in maxOf(1, i - 2)..min(word.length, i + 2)) {
                    val other = word[j - 1]
                    var best = min(back[j] + if (letter == before) 0.7 else 1.0, now[j - 1] + if (j > 1 && other == word[j - 2]) 0.7 else 1.0)
                    best = min(best, back[j - 1] + ALIKE[letter.code][other.code])
                    if (i > 1 && isTwoForOne(before, letter, other)) best = min(best, twoBack[j - 1] + LITTLE)
                    if (j > 1 && isTwoForOne(word[j - 2], other, letter)) best = min(best, back[j - 2] + LITTLE)
                    if (i > 1 && j > 1 && letter == word[j - 2] && before == other) best = min(best, twoBack[j - 2] + 0.8)
                    now[j] = best
                    least = min(least, best)
                }
                if (least > most && back.min() > most) return 9.0
                val free = twoBack
                twoBack = back
                back = now
                now = free
            }
            return back[word.length]
        }

        fun load(): Spelling = Spelling::class.java.getResourceAsStream("/app/learnstead/core/words.bin")!!.use { file ->
            val from = DataInputStream(ByteArrayInputStream(file.readBytes()))
            val words = HashMap<String, Int>(120_000)
            var last = ""
            try {
                while (true) {
                    val same = from.readUnsignedByte()
                    last = last.take(same) + String(ByteArray(from.readUnsignedByte()).also(from::readFully))
                    words[last] = from.readUnsignedByte()
                }
            } catch (_: EOFException) {
                // The end of the list.
            }
            Spelling(words)
        }
    }
}
