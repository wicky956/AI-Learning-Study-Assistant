package app.exampace.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import app.exampace.core.CardMemory
import app.exampace.core.CardPhase
import app.exampace.core.QuizQuestion
import app.exampace.core.QuizResult
import app.exampace.core.StudyGoal
import app.exampace.core.TodayProgress
import app.exampace.core.Topic
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray

/** One row with everything the student chose, plus the points earned. */
@Entity(tableName = "profile")
data class Profile(
    @PrimaryKey val id: Int = 0,
    val age: Int,
    @Embedded val goal: Goal,
    val reminderOn: Boolean,
    val reminderHour: Int,
    val reminderMinute: Int,
    val points: Int = 0,
    val usageMonth: String = "",
    val setsThisMonth: Int = 0,
)

data class Goal(val subject: String, val examDate: LocalDate?, val dailyMinutes: Int, val startedOn: LocalDate) {
    fun toCore() = StudyGoal(subject, examDate, dailyMinutes, startedOn)
}

@Entity(tableName = "study_sets")
data class StudySet(
    @PrimaryKey val id: String,
    val title: String,
    val sourceName: String,
    val createdAt: Instant,
    val covered: Boolean = false,
    val sample: Boolean = false,
)

@Entity(
    tableName = "pages",
    primaryKeys = ["setId", "number"],
    foreignKeys = [ForeignKey(StudySet::class, ["id"], ["setId"], onDelete = ForeignKey.CASCADE)],
)
data class Page(val setId: String, val number: Int, val text: String)

@Entity(
    tableName = "notes",
    foreignKeys = [ForeignKey(StudySet::class, ["id"], ["setId"], onDelete = ForeignKey.CASCADE)],
)
data class Note(
    @PrimaryKey val id: String,
    @ColumnInfo(index = true) val setId: String,
    val position: Int,
    val heading: String,
    val bullets: List<String>,
    val sourcePage: Int,
)

@Entity(
    tableName = "cards",
    foreignKeys = [ForeignKey(StudySet::class, ["id"], ["setId"], onDelete = ForeignKey.CASCADE)],
)
data class Card(
    @PrimaryKey val id: String,
    @ColumnInfo(index = true) val setId: String,
    val position: Int,
    val front: String,
    val back: String,
    val sourcePage: Int,
    val due: Instant,
    val phase: CardPhase = CardPhase.LEARNING,
    val stability: Double? = null,
    val difficulty: Double? = null,
    val lastReview: Instant? = null,
) {
    fun memory() = CardMemory(due, phase, stability, difficulty, lastReview)

    fun with(memory: CardMemory) = copy(
        due = memory.due,
        phase = memory.phase,
        stability = memory.stability,
        difficulty = memory.difficulty,
        lastReview = memory.lastReview,
    )
}

@Entity(
    tableName = "questions",
    foreignKeys = [ForeignKey(StudySet::class, ["id"], ["setId"], onDelete = ForeignKey.CASCADE)],
)
data class Question(
    @PrimaryKey val id: String,
    @ColumnInfo(index = true) val setId: String,
    val position: Int,
    val question: String,
    val choices: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val sourcePage: Int,
    val supportingQuote: String,
    val reported: Boolean = false,
    val timesAnswered: Int = 0,
    val lastAnswerCorrect: Boolean? = null,
) {
    fun toCore() = QuizQuestion(
        id, setId, question, choices, correctIndex, explanation, sourcePage, supportingQuote,
        reported, timesAnswered, lastAnswerCorrect,
    )
}

/** Kept after its study set is deleted, so that readiness does not lose history. */
@Entity(tableName = "quiz_results")
data class QuizResultRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val setId: String,
    val correct: Int,
    val total: Int,
    val finishedAt: Instant,
) {
    fun toCore() = QuizResult(setId, correct, total, finishedAt)
}

@Entity(tableName = "days")
data class StudyDay(
    @PrimaryKey val date: LocalDate,
    val cardTarget: Int,
    val cardsReviewed: Int = 0,
    val quizNeeded: Boolean,
    val quizzesFinished: Int = 0,
    val finished: Boolean = false,
) {
    fun progress() = TodayProgress(cardTarget, cardsReviewed, quizNeeded, quizzesFinished)
}

@Entity(tableName = "exam_results")
data class ExamResult(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subject: String,
    val examDate: LocalDate,
    val readiness: Int,
    val result: String,
)

data class FullSet(
    @Embedded val set: StudySet,
    @Relation(parentColumn = "id", entityColumn = "setId") val pages: List<Page>,
    @Relation(parentColumn = "id", entityColumn = "setId") val notes: List<Note>,
    @Relation(parentColumn = "id", entityColumn = "setId") val cards: List<Card>,
    @Relation(parentColumn = "id", entityColumn = "setId") val questions: List<Question>,
) {
    val topic get() = Topic(set.id, set.title, set.covered)
    val usableQuestions get() = questions.filterNot { it.reported }
}

@Dao
interface StudyDao {
    @Query("SELECT * FROM profile WHERE id = 0")
    fun watchProfile(): Flow<Profile?>

    @Query("SELECT * FROM profile WHERE id = 0")
    suspend fun profile(): Profile?

    @Upsert
    suspend fun saveProfile(profile: Profile)

    @Transaction
    @Query("SELECT * FROM study_sets ORDER BY createdAt")
    fun watchSets(): Flow<List<FullSet>>

    @Transaction
    @Query("SELECT * FROM study_sets ORDER BY createdAt")
    suspend fun sets(): List<FullSet>

    @Query("SELECT * FROM quiz_results")
    fun watchQuizResults(): Flow<List<QuizResultRow>>

    @Query("SELECT * FROM days")
    fun watchDays(): Flow<List<StudyDay>>

    @Query("SELECT * FROM days WHERE date = :date")
    suspend fun day(date: LocalDate): StudyDay?

    @Upsert
    suspend fun saveDay(day: StudyDay)

    @Query("SELECT * FROM exam_results ORDER BY examDate DESC")
    fun watchExamResults(): Flow<List<ExamResult>>

    @Insert
    suspend fun addExamResult(result: ExamResult)

    @Insert
    suspend fun insertSet(set: StudySet)

    @Insert
    suspend fun insertPages(pages: List<Page>)

    @Insert
    suspend fun insertNotes(notes: List<Note>)

    @Insert
    suspend fun insertCards(cards: List<Card>)

    @Insert
    suspend fun insertQuestions(questions: List<Question>)

    @Query("DELETE FROM study_sets WHERE id = :id")
    suspend fun deleteSet(id: String)

    @Query("UPDATE study_sets SET covered = :covered WHERE id = :id")
    suspend fun setCovered(id: String, covered: Boolean)

    @Query("SELECT * FROM cards WHERE id = :id")
    suspend fun card(id: String): Card?

    @Update
    suspend fun updateCard(card: Card)

    @Query("DELETE FROM cards WHERE id = :id")
    suspend fun deleteCard(id: String)

    @Query("SELECT * FROM questions WHERE id = :id")
    suspend fun question(id: String): Question?

    @Update
    suspend fun updateQuestion(question: Question)

    @Query("DELETE FROM questions WHERE id = :id")
    suspend fun deleteQuestion(id: String)

    @Update
    suspend fun updateNote(note: Note)

    @Insert
    suspend fun addQuizResult(result: QuizResultRow)
}

class Converters {
    @TypeConverter fun instantToLong(value: Instant?): Long? = value?.toEpochMilli()
    @TypeConverter fun longToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
    @TypeConverter fun dateToString(value: LocalDate?): String? = value?.toString()
    @TypeConverter fun stringToDate(value: String?): LocalDate? = value?.let(LocalDate::parse)
    @TypeConverter fun listToJson(value: List<String>): String = JSONArray(value).toString()
    @TypeConverter fun jsonToList(value: String): List<String> = JSONArray(value).let { a -> List(a.length()) { a.getString(it) } }
}

@Database(
    entities = [
        Profile::class, StudySet::class, Page::class, Note::class, Card::class, Question::class,
        QuizResultRow::class, StudyDay::class, ExamResult::class,
    ],
    version = 1,
)
@TypeConverters(Converters::class)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun dao(): StudyDao
}
