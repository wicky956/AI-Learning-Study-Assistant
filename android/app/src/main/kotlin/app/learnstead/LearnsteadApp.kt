package app.learnstead

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import app.learnstead.account.Accounts
import app.learnstead.data.PageReader
import app.learnstead.data.PlayIntegrity
import app.learnstead.data.ServerServices
import app.learnstead.data.StudyDatabase
import app.learnstead.data.StudyRepository
import app.learnstead.focus.FocusTimer
import app.learnstead.lecture.PhoneRecorder
import app.learnstead.lecture.PhoneTranscriber
import app.learnstead.reminders.Reminders
import app.learnstead.sound.SoundPlayer
import app.learnstead.ui.AppParts
import app.learnstead.ui.PacePart
import app.learnstead.ui.StudyViewModel
import app.learnstead.work.KeepGoing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LearnsteadApp : Application(), ViewModelStoreOwner {
    /** What is open and what is being made belong to the app, because Android can close the screen alone to save memory. */
    override val viewModelStore = ViewModelStore()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        PacePart.use(this)
        scope.launch(Dispatchers.IO) { PacePart.load() }
    }

    /** The debug build swaps some parts for stand-ins, so that testers can use every feature. */
    private val build by lazy { BuildParts(this, scope) }

    val store by lazy { build.store }
    val focusTimer by lazy { FocusTimer(getSharedPreferences("focus", MODE_PRIVATE)) }
    val recorder by lazy { PhoneRecorder(this) }
    val transcriber by lazy { PhoneTranscriber(this) }
    val pageReader by lazy { PageReader(this) }
    private val account by lazy { getSharedPreferences("account", MODE_PRIVATE) }
    private val server by lazy {
        ServerServices(
            BuildConfig.SERVER_URL,
            deviceId = build::deviceId,
            purchaseToken = { store.pro.value?.purchaseToken },
            session = { build.countedAccount(accounts?.session) },
            integrityToken = PlayIntegrity(this, BuildConfig.CLOUD_PROJECT_NUMBER)::token,
        )
    }

    /** Null in a build that cannot sign in with Google. */
    val accounts: Accounts? by lazy {
        build.googleSignIn?.let { google ->
            Accounts(google, build.accountServer(server), repository.backup, account, build::deviceId, onRestored = {
                // The permission for reminders does not come along to a new phone.
                if (!Reminders.canNotify(this)) repository.updateProfile { it.copy(reminderOn = false) }
                repository.startDay()
            })
        }
    }
    val repository by lazy {
        StudyRepository(
            db = Room.databaseBuilder(this, StudyDatabase::class.java, "study.db")
                // Version 1 was only in the first test build.
                .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1)
                .build(),
            services = build.services(server),
            isPro = { store.pro.value != null },
            sampleJson = { file -> assets.open("samples/$file.json").bufferedReader().use { it.readText() } },
            background = scope,
            clock = build.clock,
        )
    }

    val model by lazy {
        ViewModelProvider(this, viewModelFactory { initializer { StudyViewModel(repository, pageReader, store, accounts, focusTimer, recorder, transcriber) } })[StudyViewModel::class]
    }
    val keepGoing by lazy { KeepGoing(this, scope, model.work, model::failed) }

    private val sounds by lazy { SoundPlayer(this) }

    fun parts(onTimeChanged: () -> Unit, onReset: () -> Unit) = AppParts(
        store,
        sounds,
        privacyUrl = BuildConfig.SERVER_URL.let { if (it.isEmpty()) "" else "$it/privacy" },
        light = app.learnstead.ui.LightChoice(getSharedPreferences("screen", MODE_PRIVATE)),
        testPanel = { build.TestPanel(repository, onTimeChanged, onReset) },
        testReset = { build.TestReset(repository, onReset) },
    )
}
