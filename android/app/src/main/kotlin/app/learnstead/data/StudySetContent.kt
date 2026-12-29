package app.learnstead.data

import app.learnstead.core.Material
import app.learnstead.core.QuizQuestion
import app.learnstead.core.SourcePage
import org.json.JSONArray
import org.json.JSONObject

data class DraftNote(val heading: String, val bullets: List<String>, val sourcePage: Int)

data class DraftCard(val front: String, val back: String, val sourcePage: Int)

data class StudySetContent(
    val title: String,
    val pages: List<SourcePage>,
    val notes: List<DraftNote>,
    val cards: List<DraftCard>,
    val questions: List<QuizQuestion>,
) {
    companion object {
        /**
         * Reads the server's answer. Any card or question whose quote is not on the page it
         * names is dropped here, so unsupported AI output never reaches the student.
         */
        fun parse(json: JSONObject, pages: List<SourcePage>): StudySetContent {
            val pageNumbers = pages.map { it.pageNumber }.toSet()
            val notes = json.objects("notes").map {
                DraftNote(it.optString("heading").trim(), it.strings("bullets"), it.optInt("sourcePage"))
            }.filter { it.heading.isNotEmpty() && it.bullets.isNotEmpty() && it.sourcePage in pageNumbers }
            val cards = json.objects("flashcards").filter {
                Material.isSupported(it.optString("supportingQuote"), it.optInt("sourcePage"), pages)
            }.map {
                DraftCard(it.optString("front").trim(), it.optString("back").trim(), it.optInt("sourcePage"))
            }.filter { it.front.isNotEmpty() && it.back.isNotEmpty() }
            val questions = json.objects("quizQuestions").map {
                QuizQuestion(
                    id = "",
                    setId = "",
                    question = it.optString("question").trim(),
                    choices = it.strings("choices"),
                    correctIndex = it.optInt("correctIndex", -1),
                    explanation = it.optString("explanation").trim(),
                    sourcePage = it.optInt("sourcePage"),
                    supportingQuote = it.optString("supportingQuote").trim(),
                )
            }.filter { Material.isUsable(it, pages) }
            return StudySetContent(json.optString("title").trim(), pages, notes, cards, questions)
        }

        fun parsePages(json: JSONObject): List<SourcePage> =
            json.objects("pages").map { SourcePage(it.optInt("pageNumber"), it.optString("text")) }
    }
}

internal fun JSONObject.objects(key: String): List<JSONObject> {
    val array = optJSONArray(key) ?: return emptyList()
    return (0 until array.length()).mapNotNull(array::optJSONObject)
}

internal fun JSONObject.strings(key: String): List<String> {
    val array: JSONArray = optJSONArray(key) ?: return emptyList()
    return (0 until array.length()).map { array.optString(it).trim() }.filter { it.isNotEmpty() }
}
