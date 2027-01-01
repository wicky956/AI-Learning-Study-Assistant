package app.learnstead.data

import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.Upsert
import app.learnstead.core.CardMemory
import app.learnstead.core.CardPhase
import app.learnstead.core.Learner
import app.learnstead.core.QuizQuestion
import app.learnstead.core.QuizResult
import app.learnstead.core.Skill
import app.learnstead.core.SkillCheck
import app.learnstead.core.Stage
import app.learnstead.core.StudyAim
import app.learnstead.core.StudyGoal
import app.learnstead.core.StudyLevel
import app.learnstead.core.StudyRules
import app.learnstead.core.TeachStyle
import app.learnstead.core.Tier
import app.learnstead.core.TodayProgress
import app.learnstead.core.Topic
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray

/** One row with everything the student chose, plus the points earned and what was used this month. */
@Entity(tableName = "profile")
data class Profile(
    @PrimaryKey val id: Int = 0,
    val age: Int,
    /** The subject that is open now. */
    val subjectId: String,
    val reminderOn: Boolean,
    val reminderHour: Int,
    val reminderMinute: Int,
    val points: Int = 0,
    val color: String = "",
    val usageMonth: String = "",
    val setsUsed: Int = 0,
    val repliesUsed: Int = 0,
    val examsUsed: Int = 0,
    val sampleExamUsed: Boolean = false,
    val bonusDay: LocalDate? = null,
    @ColumnInfo(defaultValue = "0") val pathsUsed: Int = 0,
    @ColumnInfo(defaultValue = "0") val startTestsUsed: Int = 0,
    @ColumnInfo(defaultValue = "0") val topicsUsed: Int = 0,
    @ColumnInfo(defaultValue = "0") val extrasUsed: Int = 0,
    @ColumnInfo(defaultValue = "0") val solvesUsed: Int = 0,
    @ColumnInfo(defaultValue = "0") val papersUsed: Int = 0,
    @ColumnInfo(defaultValue = "0") val podcastsUsed: Int = 0,
    @ColumnInfo(defaultValue = "0") val lecturesUsed: Int = 0,
    @ColumnInfo(defaultValue = "0") val freePodcastUsed: Boolean = false,
    @ColumnInfo(defaultValue = "0") val freeLectureUsed: Boolean = false,
    @ColumnInfo(defaultValue = "0") val freePathUsed: Boolean = false,
    @ColumnInfo(defaultValue = "0") val secondFreePathUsed: Boolean = false,
    @ColumnInfo(defaultValue = "0") val freeTopicUsed: Boolean = false,
    @ColumnInfo(defaultValue = "0") val secondFreeTopicUsed: Boolean = false,
    /** Not used since the app has no ads. It stays, like [bonusDay], so that older data still opens. */
    @ColumnInfo(defaultValue = "0") val bonusesUsed: Int = 0,
    @ColumnInfo(defaultValue = "1") val soundOn: Boolean = true,
    @ColumnInfo(defaultValue = "1") val vibrationOn: Boolean = true,
    /** How Pace explains. Null in profiles from before 0.17.0, where the age decides. */
    val style: TeachStyle? = null,
    /** What the student has seen once: tips, first steps, and reasons for which the upgrade screen opened by itself. */
    val promptsSeen: List<String> = emptyList(),
) {
    val teachStyle get() = style ?: TeachStyle.of(age, null)
}

/** One subject with its own exam date, material and plan. */
@Entity(tableName = "subjects")
data class Subject(
    @PrimaryKey val id: String,
    val name: String,
    val examDate: LocalDate?,
    val dailyMinutes: Int,
    val startedOn: LocalDate,
    val createdAt: Instant,
    @ColumnInfo(defaultValue = "COLLEGE") val level: StudyLevel = StudyLevel.COLLEGE,
    @ColumnInfo(defaultValue = "INTERMEDIATE") val skill: Skill = Skill.INTERMEDIATE,
    @ColumnInfo(defaultValue = "PASS") val aim: StudyAim = StudyAim.PASS,
    /** First answers since the last change of [skill]. */
    @ColumnInfo(defaultValue = "0") val skillAnswers: Int = 0,
    @ColumnInfo(defaultValue = "0") val skillRight: Int = 0,
    @ColumnInfo(defaultValue = "0") val skillChecked: Boolean = false,
    /** All different questions answered in this subject, without the sample chapter. */
    @ColumnInfo(defaultValue = "0") val questionsAnswered: Int = 0,
    @ColumnInfo(defaultValue = "") val examBoard: String = "",
    @ColumnInfo(defaultValue = "0") val startTestDone: Boolean = false,
    /** The topic list follows a syllabus, or the student said that it fits their course. */
    @ColumnInfo(defaultValue = "0") val topicsMatched: Boolean = false,
    /** The class, or the reason to learn. Null in subjects from before 0.17.0. */
    val stage: Stage? = null,
) {
    val learner get() = Learner(level, skill, aim, stage)
    val skillCheck get() = SkillCheck(skill, skillAnswers, skillRight, skillChecked)

    fun with(check: SkillCheck) =
        copy(skill = check.skill, skillAnswers = check.answers, skillRight = check.right, skillChecked = check.checked)

    fun toCore() = StudyGoal(name, examDate, dailyMinutes, startedOn)
}

@Entity(
    tableName = "study_sets",
    foreignKeys = [ForeignKey(Subject::class, ["id"], ["subjectId"], onDelete = ForeignKey.CASCADE)],
)
data class StudySet(
    @PrimaryKey val id: String,
    @ColumnInfo(index = true) val subjectId: String,
    val title: String,
    val sourceName: String,
    val createdAt: Instant,
    val covered: Boolean = false,
    val sample: Boolean = false,
    /** The pages are a lesson written by the AI and not the student's own material. */
    @ColumnInfo(defaultValue = "0") val aiWritten: Boolean = false,
    /** Empty when the set is in no folder. */
    @ColumnInfo(defaultValue = "") val folder: String = "",
    /** Practice that the phone made without the AI. */
    @ColumnInfo(defaultValue = "0") val quick: Boolean = false,
    /** The fastest round of the match game. */
    val bestMatchSeconds: Int? = null,
    /** The steps of the lesson that the student went through, by their place. */
    @ColumnInfo(defaultValue = "[]") val readSteps: List<String> = emptyList(),
    /** How many of its words have been on the board. */
    @ColumnInfo(defaultValue = "0") val wordsSeen: Int = 0,
)

/** One topic of the AI Study Path. Its lesson is written when the student starts it. */
@Entity(
    tableName = "path_topics",
    foreignKeys = [ForeignKey(Subject::class, ["id"], ["subjectId"], onDelete = ForeignKey.CASCADE)],
)
data class PathTopic(
    @PrimaryKey val id: String,
    @ColumnInfo(index = true) val subjectId: String,
    val position: Int,
    val title: String,
    val summary: String,
    /** The study set with the lesson. A deleted set leaves its id here, and the topic is open again. */
    val setId: String? = null,
    /** From the start test. Null when it asked nothing about this topic. */
    val known: Boolean? = null,
    /** One or two words for the button of the topic. Can be empty. */
    @ColumnInfo(defaultValue = "") val short: String = "",
)

@Entity(
    tableName = "pages",
    primaryKeys = ["setId", "number"],
    foreignKeys = [ForeignKey(StudySet::class, ["id"], ["setId"], onDelete = ForeignKey.CASCADE)],
)
data class Page(
    val setId: String,
    val number: Int,
    val text: String,
    /** What Pace says and draws about this page, as JSON. Empty when there is nothing. */
    @ColumnInfo(defaultValue = "") val board: String = "",
)

/** A term of the subject with its meaning. */
@Entity(
    tableName = "words",
    foreignKeys = [ForeignKey(StudySet::class, ["id"], ["setId"], onDelete = ForeignKey.CASCADE)],
)
data class Word(
    @PrimaryKey val id: String,
    @ColumnInfo(index = true) val setId: String,
    val position: Int,
    val word: String,
    val meaning: String,
    val sourcePage: Int,
)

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
    val lastChoice: Int? = null,
) {
    val rightAnswer get() = choices[correctIndex]

    fun toCore() = QuizQuestion(
        id, setId, question, choices, correctIndex, explanation, sourcePage, supportingQuote,
        reported, timesAnswered, lastAnswerCorrect,
    )
}

/** Kept after its study set is deleted, so that readiness does not lose history. */
@Entity(tableName = "quiz_results")
data class QuizResultRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subjectId: String,
    /** Empty for a practice exam, which covers several sets. */
    val setId: String,
    val correct: Int,
    val total: Int,
    val finishedAt: Instant,
    /** From the sample chapter, which does not count in the rating. */
    @ColumnInfo(defaultValue = "0") val sample: Boolean = false,
) {
    fun toCore() = QuizResult(setId, correct, total, finishedAt, practiceExam = setId.isEmpty())
}

/** The work of one day in one subject. */
@Entity(tableName = "days", primaryKeys = ["date", "subjectId"])
data class StudyDay(
    val date: LocalDate,
    val subjectId: String,
    val cardTarget: Int,
    val cardsReviewed: Int = 0,
    val quizNeeded: Boolean,
    val quizzesFinished: Int = 0,
    val finished: Boolean = false,
    /** Minutes with the focus timer. */
    @ColumnInfo(defaultValue = "0") val focusMinutes: Int = 0,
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

/** The readiness score at the end of a day, for the weekly change and the prediction. */
@Entity(tableName = "readiness", primaryKeys = ["subjectId", "date"])
data class ReadinessDay(val subjectId: String, val date: LocalDate, val value: Int)

@Entity(
    tableName = "practice_exams",
    foreignKeys = [ForeignKey(Subject::class, ["id"], ["subjectId"], onDelete = ForeignKey.CASCADE)],
)
data class PracticeExam(
    @PrimaryKey val id: String,
    @ColumnInfo(index = true) val subjectId: String,
    val createdAt: Instant,
    val secondsLeft: Int,
    val finishedAt: Instant? = null,
)

@Entity(
    tableName = "exam_questions",
    foreignKeys = [ForeignKey(PracticeExam::class, ["id"], ["examId"], onDelete = ForeignKey.CASCADE)],
)
data class ExamQuestion(
    @PrimaryKey val id: String,
    @ColumnInfo(index = true) val examId: String,
    val position: Int,
    val setId: String,
    val question: String,
    val choices: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val sourcePage: Int,
    val supportingQuote: String,
    val answer: Int? = null,
    val reported: Boolean = false,
) {
    val right get() = answer == correctIndex
}

data class FullExam(
    @Embedded val exam: PracticeExam,
    @Relation(parentColumn = "id", entityColumn = "examId") val allQuestions: List<ExamQuestion>,
) {
    val questions get() = allQuestions.filterNot { it.reported }.sortedBy { it.position }
}

@Entity(
    tableName = "messages",
    foreignKeys = [ForeignKey(Subject::class, ["id"], ["subjectId"], onDelete = ForeignKey.CASCADE)],
)
data class Message(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(index = true) val subjectId: String,
    val fromStudent: Boolean,
    val text: String,
    /** The pages the reply is based on, each as "page number:set id". */
    val sources: List<String> = emptyList(),
    /** The fixed message with places to get help. It never goes to the AI. */
    val safety: Boolean = false,
    val reported: Boolean = false,
)

enum class BadgeKind { FIRST_SET, WEEK_STREAK, TOPIC_MASTERED, EXAM_FINISHED }

@Entity(tableName = "badges")
data class Badge(@PrimaryKey val kind: BadgeKind, val earnedOn: LocalDate)

/** The best badges in one subject stay, also when the rating goes down later. */
@Entity(
    tableName = "subject_badges",
    primaryKeys = ["subjectId", "tier"],
    foreignKeys = [ForeignKey(Subject::class, ["id"], ["subjectId"], onDelete = ForeignKey.CASCADE)],
)
data class SubjectBadge(val subjectId: String, val tier: Tier, val earnedOn: LocalDate)

data class FullSet(
    @Embedded val set: StudySet,
    @Relation(parentColumn = "id", entityColumn = "setId") val pages: List<Page>,
    @Relation(parentColumn = "id", entityColumn = "setId") val notes: List<Note>,
    @Relation(parentColumn = "id", entityColumn = "setId") val cards: List<Card>,
    @Relation(parentColumn = "id", entityColumn = "setId") val questions: List<Question>,
    @Relation(parentColumn = "id", entityColumn = "setId") val words: List<Word> = emptyList(),
) {
    val topic get() = Topic(set.id, set.title, set.covered)
    val usableQuestions get() = questions.filterNot { it.reported }

    fun mastery(now: Instant) = StudyRules.mastery(cards.map { it.memory() }, questions.map { it.toCore() }, now)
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

    @Query("SELECT * FROM subjects ORDER BY createdAt")
    fun watchSubjects(): Flow<List<Subject>>

    @Query("SELECT * FROM subjects WHERE id = :id")
    suspend fun subject(id: String): Subject?

    @Upsert
    suspend fun saveSubject(subject: Subject)

    @Query("DELETE FROM subjects WHERE id = :id")
    suspend fun deleteSubject(id: String)

    @Query("SELECT * FROM quiz_results")
    fun watchQuizResults(): Flow<List<QuizResultRow>>

    @Query("SELECT * FROM days")
    fun watchDays(): Flow<List<StudyDay>>

    @Query("SELECT * FROM days WHERE date = :date AND subjectId = :subjectId")
    suspend fun day(date: LocalDate, subjectId: String): StudyDay?

    @Upsert
    suspend fun saveDay(day: StudyDay)

    @Query("SELECT * FROM exam_results ORDER BY examDate DESC")
    fun watchExamResults(): Flow<List<ExamResult>>

    @Insert
    suspend fun addExamResult(result: ExamResult)

    @Query("SELECT * FROM readiness")
    fun watchReadiness(): Flow<List<ReadinessDay>>

    @Upsert
    suspend fun saveReadiness(day: ReadinessDay)

    @Query("SELECT * FROM badges")
    fun watchBadges(): Flow<List<Badge>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addBadge(badge: Badge)

    @Query("SELECT * FROM subject_badges")
    fun watchSubjectBadges(): Flow<List<SubjectBadge>>

    @Query("SELECT * FROM subject_badges WHERE subjectId = :subjectId")
    suspend fun subjectBadges(subjectId: String): List<SubjectBadge>

    @Insert
    suspend fun addSubjectBadges(badges: List<SubjectBadge>)

    @Transaction
    @Query("SELECT * FROM practice_exams ORDER BY createdAt DESC")
    fun watchExams(): Flow<List<FullExam>>

    @Transaction
    @Query("SELECT * FROM practice_exams WHERE id = :id")
    suspend fun exam(id: String): FullExam?

    @Insert
    suspend fun insertExam(exam: PracticeExam)

    @Insert
    suspend fun insertExamQuestions(questions: List<ExamQuestion>)

    @Update
    suspend fun updateExam(exam: PracticeExam)

    @Query("UPDATE practice_exams SET secondsLeft = :seconds WHERE id = :id")
    suspend fun saveExamTime(id: String, seconds: Int)

    @Query("UPDATE exam_questions SET answer = :answer WHERE id = :id")
    suspend fun answerExamQuestion(id: String, answer: Int)

    @Query("UPDATE exam_questions SET reported = 1 WHERE id = :id")
    suspend fun reportExamQuestion(id: String)

    @Query("SELECT * FROM path_topics ORDER BY position")
    fun watchPathTopics(): Flow<List<PathTopic>>

    @Query("SELECT * FROM path_topics WHERE subjectId = :subjectId ORDER BY position")
    suspend fun pathTopics(subjectId: String): List<PathTopic>

    @Upsert
    suspend fun savePathTopics(topics: List<PathTopic>)

    @Query("DELETE FROM path_topics WHERE id = :id")
    suspend fun deletePathTopic(id: String)

    @Query("DELETE FROM path_topics WHERE subjectId = :subjectId")
    suspend fun deletePath(subjectId: String)

    @Query("SELECT * FROM messages ORDER BY id")
    fun watchMessages(): Flow<List<Message>>

    @Insert
    suspend fun addMessage(message: Message): Long

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteMessage(id: Long)

    @Query("UPDATE messages SET reported = 1 WHERE id = :id")
    suspend fun reportMessage(id: Long)

    @Query("DELETE FROM messages WHERE subjectId = :subjectId")
    suspend fun clearMessages(subjectId: String)

    @Query("SELECT * FROM subjects ORDER BY createdAt")
    suspend fun subjects(): List<Subject>

    @Query("SELECT * FROM quiz_results")
    suspend fun quizResults(): List<QuizResultRow>

    @Query("SELECT * FROM days")
    suspend fun days(): List<StudyDay>

    @Query("SELECT * FROM exam_results ORDER BY examDate DESC")
    suspend fun examResults(): List<ExamResult>

    @Query("SELECT * FROM messages ORDER BY id")
    suspend fun messages(): List<Message>

    @Query("SELECT * FROM works ORDER BY createdAt")
    fun watchWorks(): Flow<List<Work>>

    @Query("SELECT * FROM works WHERE id = :id")
    suspend fun work(id: String): Work?

    @Upsert
    suspend fun saveWork(work: Work)

    @Query("DELETE FROM works WHERE id = :id")
    suspend fun deleteWork(id: String)

    @Query("DELETE FROM works WHERE setId = :setId")
    suspend fun deleteWorksOf(setId: String)

    @Insert
    suspend fun insertSet(set: StudySet)

    @Insert
    suspend fun insertPages(pages: List<Page>)

    @Insert
    suspend fun insertWords(words: List<Word>)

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

    @Query("SELECT * FROM study_sets WHERE id = :id")
    suspend fun set(id: String): StudySet?

    @Update
    suspend fun updateSet(set: StudySet)

    @Query("UPDATE study_sets SET title = :title WHERE id = :id")
    suspend fun setTitle(id: String, title: String)

    @Query("UPDATE study_sets SET folder = :folder WHERE id = :id")
    suspend fun setFolder(id: String, folder: String)

    @Query("UPDATE study_sets SET bestMatchSeconds = :seconds WHERE id = :id AND (bestMatchSeconds IS NULL OR bestMatchSeconds > :seconds)")
    suspend fun saveMatchTime(id: String, seconds: Int)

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
        QuizResultRow::class, StudyDay::class, ExamResult::class, Subject::class, ReadinessDay::class,
        PracticeExam::class, ExamQuestion::class, Message::class, Badge::class, SubjectBadge::class, PathTopic::class, Work::class, Word::class,
    ],
    version = 13,
    autoMigrations = [AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10), AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12), AutoMigration(from = 12, to = 13)],
)
@TypeConverters(Converters::class)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun dao(): StudyDao
}
