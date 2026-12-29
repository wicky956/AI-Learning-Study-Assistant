package app.learnstead

import app.learnstead.core.Learner
import app.learnstead.core.QuizQuestion
import app.learnstead.core.SourcePage
import app.learnstead.data.Course
import app.learnstead.data.DraftCard
import app.learnstead.data.DraftNote
import app.learnstead.data.LessonRequest
import app.learnstead.data.ReportKind
import app.learnstead.data.StartQuestion
import app.learnstead.data.StudyServices
import app.learnstead.data.StudySetContent
import app.learnstead.data.TopicDraft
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

    override suspend fun makeTopics(course: Course, syllabus: String): List<TopicDraft> {
        delay(delayMillis)
        val own = syllabus.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val titles = own.ifEmpty { listOf("The basics", "Important terms", "How it works", "Causes and effects", "Common problems", "Real examples", "Review of the course") }
        return titles.map { TopicDraft(it.take(120), "Test topic for ${course.subject}.") }
    }

    override suspend fun makeStartTest(course: Course, topics: List<String>): List<StartQuestion> {
        delay(delayMillis)
        return List(8) { i -> StartQuestion(i % topics.size, "Test question ${i + 1} about ${topics[i % topics.size]}", listOf("Right", "Wrong", "Not this", "Nor this"), 0, "This is a test.") }
    }

    override suspend fun makeLesson(course: Course, request: LessonRequest): StudySetContent {
        val name = request.topic.title
        val pages = List(if (request.mistakes.isEmpty()) 4 else 1) { i ->
            SourcePage(
                i + 1,
                "Part ${i + 1} of $name\nThis test lesson stands in for the real one about ${course.subject}. The server writes the actual explanation with worked examples. " +
                    "Every important statement becomes a flashcard or a question afterwards. Students read one section, repeat it aloud and then continue. " +
                    "Section ${i + 1} covers another aspect of the chosen subject.",
            )
        }
        return makeSet(name, pages, course.learner)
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
