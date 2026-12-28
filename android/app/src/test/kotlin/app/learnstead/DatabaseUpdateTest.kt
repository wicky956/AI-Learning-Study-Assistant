package app.learnstead

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import app.learnstead.core.Skill
import app.learnstead.core.StudyLevel
import app.learnstead.data.StudyDatabase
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
    @Test
    fun studyDataFromVersion2IsKept() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val file = context.getDatabasePath("study.db").apply { parentFile!!.mkdirs() }
        val schema = JSONObject(File("schemas/app.learnstead.data.StudyDatabase/2.json").readText()).getJSONObject("database")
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
            old.execSQL("INSERT INTO subjects (id, name, examDate, dailyMinutes, startedOn, createdAt) VALUES ('b', 'Biology', NULL, 20, '2026-12-28', 0)")
            old.version = 2
        }
        val db = Room.databaseBuilder(context, StudyDatabase::class.java, "study.db").allowMainThreadQueries().build()
        val subject = db.dao().subjects().single()
        db.close()
        assertEquals("Biology", subject.name)
        assertEquals(StudyLevel.COLLEGE to Skill.INTERMEDIATE, subject.level to subject.skill)
    }
}
