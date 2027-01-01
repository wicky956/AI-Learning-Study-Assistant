package app.learnstead

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import app.learnstead.core.Skill
import app.learnstead.core.StudyLevel
import app.learnstead.core.TeachStyle
import app.learnstead.data.StudyDatabase
import app.learnstead.data.lessonOf
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class DatabaseUpdateTest {
    private val context = RuntimeEnvironment.getApplication()

    /** Makes the database of an old version, as a phone has it before the update. */
    private fun old(version: Int, vararg rows: String): StudyDatabase {
        val file = context.getDatabasePath("study.db").apply { parentFile!!.mkdirs(); delete() }
        val schema = JSONObject(File("schemas/app.learnstead.data.StudyDatabase/$version.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            val entities = schema.getJSONArray("entities")
            repeat(entities.length()) { i ->
                val entity = entities.getJSONObject(i)
                fun run(sql: String) = old.execSQL(sql.replace("\${TABLE_NAME}", entity.getString("tableName")))
                run(entity.getString("createSql"))
                entity.optJSONArray("indices")?.let { all -> repeat(all.length()) { run(all.getJSONObject(it).getString("createSql")) } }
            }
            val setup = schema.getJSONArray("setupQueries")
            repeat(setup.length()) { old.execSQL(setup.getString(it)) }
            rows.forEach(old::execSQL)
            old.version = version
        }
        return Room.databaseBuilder(context, StudyDatabase::class.java, "study.db").allowMainThreadQueries().build()
    }

    @Test
    fun studyDataFromVersion2IsKept() = runBlocking {
        val db = old(2, "INSERT INTO subjects (id, name, examDate, dailyMinutes, startedOn, createdAt) VALUES ('b', 'Biology', NULL, 20, '2026-12-28', 0)")
        val subject = db.dao().subjects().single()
        db.close()
        assertEquals("Biology", subject.name)
        assertEquals(StudyLevel.COLLEGE to Skill.INTERMEDIATE, subject.level to subject.skill)
    }

    /** Someone who updates from 0.16 keeps the sets and is taught in the style of their age. */
    @Test
    fun setsFromBeforeTheBoardAreTaughtFromTheirNotes() = runBlocking {
        val db = old(
            9,
            "INSERT INTO subjects (id, name, examDate, dailyMinutes, startedOn, createdAt) VALUES ('b', 'Biology', NULL, 20, '2026-12-28', 0)",
            "INSERT INTO study_sets (id, subjectId, title, sourceName, createdAt, covered, sample) VALUES ('s', 'b', 'Cells', 'notes.pdf', 0, 0, 0)",
            "INSERT INTO pages (setId, number, text) VALUES ('s', 1, 'The text of a page.')",
            "INSERT INTO notes (id, setId, position, heading, bullets, sourcePage) VALUES ('n', 's', 0, 'Parts', '[\"One\",\"Two\"]', 1)",
        )
        val set = db.dao().sets().single()
        val subject = db.dao().subjects().single()
        db.close()
        // Nobody is asked again for a class.
        assertEquals(null to StudyLevel.COLLEGE, subject.learner.stage to subject.level)
        assertEquals("Parts", lessonOf(set).single().title)
        assertEquals(TeachStyle.STUDENT, app.learnstead.data.Profile(age = 20, subjectId = "b", reminderOn = false, reminderHour = 0, reminderMinute = 0).teachStyle)
    }

    /** The progress of a lesson is saved since 0.29.0. */
    @Test
    fun setsFromBeforeTheProgressBarsStartEmpty() = runBlocking {
        val db = old(
            12,
            "INSERT INTO subjects (id, name, examDate, dailyMinutes, startedOn, createdAt) VALUES ('b', 'Biology', NULL, 20, '2026-12-28', 0)",
            "INSERT INTO study_sets (id, subjectId, title, sourceName, createdAt, covered, sample) VALUES ('s', 'b', 'Cells', 'notes.pdf', 0, 0, 0)",
        )
        val set = db.dao().sets().single().set
        db.close()
        assertEquals(emptyList<String>() to 0, set.readSteps to set.wordsSeen)
    }
}
