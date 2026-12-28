package app.exampace

import android.app.Application
import androidx.room.Room
import app.exampace.data.PageReader
import app.exampace.data.StudyDatabase
import app.exampace.data.StudyRepository
import app.exampace.data.StudySetApi

class ExamPaceApp : Application() {
    val repository by lazy {
        StudyRepository(
            db = Room.databaseBuilder(this, StudyDatabase::class.java, "study.db").build(),
            source = StudySetApi(BuildConfig.SERVER_URL),
            sampleJson = { assets.open("sample_set.json").bufferedReader().use { it.readText() } },
        )
    }
    val pageReader by lazy { PageReader(this) }
}
