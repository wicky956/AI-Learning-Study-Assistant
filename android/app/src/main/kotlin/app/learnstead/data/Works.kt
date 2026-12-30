package app.learnstead.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant
import java.util.Base64
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class WorkKind { SOLUTION, WRITTEN_TEST, PAPER, PODCAST }

/** Something the AI made once for the student, kept so that it can be opened again without the internet. */
@Entity(
    tableName = "works",
    foreignKeys = [ForeignKey(Subject::class, ["id"], ["subjectId"], onDelete = ForeignKey.CASCADE)],
)
data class Work(
    @PrimaryKey val id: String,
    @ColumnInfo(index = true) val subjectId: String,
    /** The set it was made from. Empty for a photographed question or paper. */
    val setId: String,
    val kind: WorkKind,
    val title: String,
    /** One of the classes below, as JSON. */
    val content: String,
    val createdAt: Instant,
) {
    val solution get() = Solution.parse(JSONObject(content))
    val writtenTest get() = WrittenTest.parse(JSONObject(content))
    val grading get() = Grading.parse(JSONObject(content))
    val podcast get() = Podcast.parse(JSONObject(content))
}

data class SolutionStep(val title: String, val text: String)

data class Solution(val question: String, val steps: List<SolutionStep>, val answer: String, val practice: String, val practiceAnswer: String) {
    fun toJson(): JSONObject = JSONObject().put("question", question).put("answer", answer).put("practice", practice).put("practiceAnswer", practiceAnswer)
        .put("steps", JSONArray(steps.map { JSONObject().put("title", it.title).put("text", it.text) }))

    companion object {
        fun parse(json: JSONObject) = Solution(
            json.optString("question").trim(), json.objects("steps").map { SolutionStep(it.optString("title").trim(), it.optString("text").trim()) },
            json.optString("answer").trim(), json.optString("practice").trim(), json.optString("practiceAnswer").trim(),
        )
    }
}

data class WrittenQuestion(val question: String, val maxPoints: Int, val sourcePage: Int, val supportingQuote: String) {
    fun toJson(): JSONObject = JSONObject().put("question", question).put("maxPoints", maxPoints).put("sourcePage", sourcePage).put("supportingQuote", supportingQuote)

    companion object {
        fun parse(json: JSONObject) = WrittenQuestion(json.optString("question").trim(), json.optInt("maxPoints", 2), json.optInt("sourcePage"), json.optString("supportingQuote").trim())
    }
}

/** [grading] is null until the student hands the test in. */
data class WrittenTest(val questions: List<WrittenQuestion>, val answers: List<String>, val grading: Grading? = null) {
    fun toJson(): JSONObject = JSONObject().put("questions", JSONArray(questions.map { it.toJson() })).put("answers", JSONArray(answers)).put("grading", grading?.toJson())

    companion object {
        fun parse(json: JSONObject): WrittenTest {
            val answers = json.optJSONArray("answers")
            val questions = json.objects("questions").map(WrittenQuestion::parse)
            return WrittenTest(questions, List(questions.size) { answers?.optString(it).orEmpty() }, json.optJSONObject("grading")?.let(Grading::parse))
        }
    }
}

data class GradedAnswer(val question: String, val answer: String, val points: Int, val maxPoints: Int, val feedback: String, val modelAnswer: String)

data class Grading(val answers: List<GradedAnswer>, val strengths: String, val improve: String) {
    val points get() = answers.sumOf { it.points }
    val maxPoints get() = answers.sumOf { it.maxPoints }
    val percent get() = if (maxPoints == 0) 0 else (points * 100.0 / maxPoints).roundToInt()

    fun toJson(): JSONObject = JSONObject().put("strengths", strengths).put("improve", improve).put(
        "answers",
        JSONArray(answers.map {
            JSONObject().put("question", it.question).put("answer", it.answer).put("points", it.points).put("maxPoints", it.maxPoints)
                .put("feedback", it.feedback).put("modelAnswer", it.modelAnswer)
        }),
    )

    companion object {
        fun parse(json: JSONObject) = Grading(
            json.objects("answers").map {
                val most = it.optInt("maxPoints").coerceAtLeast(1)
                GradedAnswer(
                    it.optString("question").trim(), it.optString("answer").trim(), it.optInt("points").coerceIn(0, most), most,
                    it.optString("feedback").trim(), it.optString("modelAnswer").trim(),
                )
            },
            json.optString("strengths").trim(), json.optString("improve").trim(),
        )
    }
}

/** [speaker] is 0 for the one who explains and 1 for the one who asks. */
data class PodcastLine(val speaker: Int, val text: String)

data class Podcast(val lines: List<PodcastLine>) {
    /** About 150 words a minute. */
    val minutes get() = (lines.sumOf { it.text.split(' ').size } / 150.0).roundToInt().coerceAtLeast(1)

    fun toJson(): JSONObject = JSONObject().put("lines", JSONArray(lines.map { JSONObject().put("speaker", it.speaker).put("text", it.text) }))

    companion object {
        fun parse(json: JSONObject) = Podcast(json.objects("lines").map { PodcastLine(it.optInt("speaker").coerceIn(0, 1), it.optString("text").trim()) }.filter { it.text.isNotEmpty() })
    }
}

/**
 * Makes a photo small enough to send: at most [LONGEST_SIDE] pixels, as JPEG in base64.
 * Drawing it again also leaves out where and when it was taken.
 */
object Photos {
    private const val LONGEST_SIDE = 1600
    private const val QUALITY = 82

    suspend fun small(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val image = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = max(info.size.width, info.size.height)
                if (longest > LONGEST_SIDE) {
                    val scale = LONGEST_SIDE.toFloat() / longest
                    decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
                }
            }
            val bytes = ByteArrayOutputStream()
            image.compress(Bitmap.CompressFormat.JPEG, QUALITY, bytes)
            Base64.getEncoder().encodeToString(bytes.toByteArray())
        } catch (e: IOException) {
            throw StudyException("The photo couldn't be opened. Choose it again.", e)
        } catch (e: SecurityException) {
            throw StudyException("The photo couldn't be opened. Choose it again.", e)
        }
    }
}
