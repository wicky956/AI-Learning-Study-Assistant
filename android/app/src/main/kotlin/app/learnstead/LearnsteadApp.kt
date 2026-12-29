package app.learnstead

import android.app.Application
import androidx.room.Room
import app.learnstead.ads.AdUnits
import app.learnstead.ads.Ads
import app.learnstead.ads.GoogleAds
import app.learnstead.data.PageReader
import app.learnstead.data.PlayIntegrity
import app.learnstead.data.ServerServices
import app.learnstead.data.StudyDatabase
import app.learnstead.data.StudyRepository
import app.learnstead.data.deviceId
import app.learnstead.sound.SoundPlayer
import app.learnstead.ui.AppParts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class LearnsteadApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** The debug build swaps some parts for stand-ins, so that testers can use every feature. */
    private val build by lazy { BuildParts(this, scope) }
    private val ads: Ads? by lazy {
        val units = AdUnits(BuildConfig.ADMOB_APP_ID, BuildConfig.NATIVE_AD_UNIT, BuildConfig.REWARDED_AD_UNIT)
        if (units.native.isEmpty() || units.rewarded.isEmpty()) null else GoogleAds(this, units, scope)
    }

    val store by lazy { build.store }
    val pageReader by lazy { PageReader(this) }
    val repository by lazy {
        val server = ServerServices(
            BuildConfig.SERVER_URL,
            deviceId(this),
            purchaseToken = { store.pro.value?.purchaseToken },
            integrityToken = PlayIntegrity(this, BuildConfig.CLOUD_PROJECT_NUMBER)::token,
        )
        StudyRepository(
            db = Room.databaseBuilder(this, StudyDatabase::class.java, "study.db")
                // Version 1 was only in the first test build.
                .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1)
                .build(),
            services = build.services(server),
            isPro = { store.pro.value != null },
            sampleJson = { assets.open("sample_set.json").bufferedReader().use { it.readText() } },
            background = scope,
            clock = build.clock,
        )
    }

    private val sounds by lazy { SoundPlayer(this) }

    fun parts(onTimeChanged: () -> Unit) = AppParts(
        store,
        ads,
        sounds,
        privacyUrl = BuildConfig.SERVER_URL.let { if (it.isEmpty()) "" else "$it/privacy" },
        testPanel = { build.TestPanel(repository, onTimeChanged) },
    )
}
