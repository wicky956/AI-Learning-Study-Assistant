package app.learnstead

import app.learnstead.core.Learner
import app.learnstead.core.QuizQuestion
import app.learnstead.core.SourcePage
import app.learnstead.data.DraftCard
import app.learnstead.data.DraftNote
import app.learnstead.data.ReportKind
import app.learnstead.data.StudyServices
import app.learnstead.data.StudySetContent
import app.learnstead.data.TutorMode
import app.learnstead.data.TutorQuestion
import app.learnstead.data.TutorReply
import kotlinx.coroutines.delay

/** Makes fill-in questions from the sentences of a page, so that testers can use every screen without the server. */
class PretendAi(private val delayMillis: Long = 1_000) : StudyServices {
    private class Gap(val page: Int, val sentence: String, val word: String) {
        val text = sentence.replaceFirst(word, "_____")
    }

    override suspend fun makeSet(title: String, pages: List<SourcePage>, learner: Learner): StudySetContent {
        delay(delayMillis)
        val gaps = gaps(pages)
        return StudySetContent(
            title,
            pages,
            notes = pages.mapNotNull { page ->
                val sentences = sentences(page.text).take(3)
                if (sentences.isEmpty()) null else DraftNote("Page ${page.pageNumber}", sentences, page.pageNumber)
            },
            cards = gaps.take(30).map { DraftCard("Fill in: ${it.text}", it.word, it.page) },
            questions = questions(gaps, 20),
        )
    }

    override suspend fun makeExam(title: String, pages: List<SourcePage>, learner: Learner): List<QuizQuestion> {
        delay(delayMillis)
        return questions(gaps(pages).reversed(), 40)
    }

    override suspend fun askTutor(question: TutorQuestion): TutorReply {
        delay(delayMillis)
        val page = question.passages.first()
        val sentences = sentences(page.text).ifEmpty { listOf(page.text) }
        val text = when (question.mode) {
            TutorMode.GUIDE -> "Test reply. Page ${page.pageNumber} says: ${sentences.first()} What do you think that means for your question?"
            TutorMode.SIMPLER -> "Test reply. In short: ${sentences.minBy { it.length }}"
            TutorMode.EXAMPLE -> "Test reply. Look at this part of page ${page.pageNumber}: ${sentences.last()}"
            TutorMode.MISTAKES -> question.mistakes.first().let { missed ->
                "Test reply. You were asked: ${missed.question} " + (missed.chosen?.let { "You picked \"$it\". " } ?: "") +
                    "The right answer is \"${missed.rightAnswer}\". Page ${page.pageNumber} says: ${sentences.first()} Can you say it in your own words?"
            }
            TutorMode.QUIZ -> "Test reply. " + (gaps(listOf(page)).firstOrNull()?.let { "Which word is missing? ${it.text}" } ?: "What is this page about?")
        }
        return TutorReply(text, listOf(page.pageNumber))
    }

    override suspend fun addBonusReplies() = Unit
    override suspend fun report(kind: ReportKind, text: String, sourcePage: Int?) = Unit

    private fun sentences(text: String): List<String> =
        text.split(Regex("""(?<=[.!?])\s+|\n+""")).map { it.trim() }.filter { it.split(' ').size >= 5 }

    /** Long words come first, because they are mostly the terms of the subject. */
    private fun gaps(pages: List<SourcePage>): List<Gap> {
        val perSentence = pages.flatMap { page ->
            sentences(page.text).map { sentence ->
                words(sentence).sortedByDescending { it.length }.take(3).map { Gap(page.pageNumber, sentence, it) }
            }
        }
        return (0 until 3).flatMap { i -> perSentence.mapNotNull { it.getOrNull(i) } }
    }

    private fun words(text: String) = Regex("""\p{L}{5,}""").findAll(text).map { it.value }.distinctBy { it.lowercase() }.toList()

    private fun questions(gaps: List<Gap>, most: Int): List<QuizQuestion> {
        val allWords = gaps.map { it.word }.distinctBy { it.lowercase() }
        return gaps.take(most).mapIndexedNotNull { i, gap ->
            val others = List(allWords.size) { allWords[(it + i * 3) % allWords.size] }.filterNot { it.equals(gap.word, ignoreCase = true) }.take(3)
            if (others.size < 3) return@mapIndexedNotNull null
            val correct = i % 4
            QuizQuestion(
                id = "",
                setId = "",
                question = "Which word is missing? ${gap.text}",
                choices = others.toMutableList().apply { add(correct, gap.word) },
                correctIndex = correct,
                explanation = "The page says: ${gap.sentence}",
                sourcePage = gap.page,
                supportingQuote = gap.sentence,
            )
        }
    }
}
