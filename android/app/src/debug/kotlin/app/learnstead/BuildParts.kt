package app.learnstead

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.learnstead.account.AccountServer
import app.learnstead.account.GoogleSignIn
import app.learnstead.account.PlaySignIn
import app.learnstead.account.PretendAccountServer
import app.learnstead.account.TestSignIn
import app.learnstead.data.ServerServices
import app.learnstead.data.StudyRepository
import app.learnstead.data.StudyServices
import app.learnstead.store.TestStore
import app.learnstead.ui.Hint
import app.learnstead.ui.Panel
import app.learnstead.ui.PanelTitle
import app.learnstead.ui.SecondButton
import app.learnstead.ui.count
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Parts for test builds. Payments are pretend, the date can move forward, and without a server
 * address simple rules on the phone stand in for the AI.
 */
class BuildParts(context: Context, @Suppress("UNUSED_PARAMETER") scope: CoroutineScope) {
    private val saved = context.getSharedPreferences("test-tools", Context.MODE_PRIVATE)

    val clock: Clock = object : Clock() {
        override fun instant(): Instant = Instant.now().plus(Duration.ofDays(saved.getLong("days", 0)))
        override fun getZone(): ZoneId = ZoneId.systemDefault()
        override fun withZone(zone: ZoneId): Clock = Clock.offset(system(zone), Duration.ofDays(saved.getLong("days", 0)))
    }
    val store = TestStore(saved)

    fun services(server: ServerServices): StudyServices = if (BuildConfig.SERVER_URL.isEmpty()) PretendAi() else server

    fun accountServer(server: ServerServices): AccountServer = if (BuildConfig.SERVER_URL.isEmpty()) PretendAccountServer(saved) else server

    /** Without a client ID a window for a made-up name stands in for Google. */
    val googleSignIn: GoogleSignIn? = if (BuildConfig.GOOGLE_CLIENT_ID.isEmpty()) TestSignIn() else PlaySignIn(BuildConfig.GOOGLE_CLIENT_ID)

    @Composable
    fun TestPanel(repository: StudyRepository, onTimeChanged: () -> Unit) = Panel {
        val scope = rememberCoroutineScope()
        val pro by store.pro.collectAsStateWithLifecycle()
        var days by remember { mutableIntStateOf(saved.getLong("days", 0).toInt()) }
        PanelTitle("Test tools")
        Hint(
            if (BuildConfig.SERVER_URL.isEmpty()) {
                "No server is connected, so simple rules write the questions and tutor replies. The real AI writes much better ones."
            } else {
                "Connected to ${BuildConfig.SERVER_URL}"
            },
        )
        SecondButton(if (pro == null) "Turn Pro on" else "Turn Pro off") { store.setPro(pro == null) }
        SecondButton("Go to the next day") {
            days++
            saved.edit { putLong("days", days.toLong()) }
            onTimeChanged()
        }
        if (days > 0) Hint("The app is ${count(days, "day")} ahead.")
        SecondButton("Reset the limits on this phone") {
            scope.launch {
                repository.updateProfile {
                    it.copy(
                        usageMonth = "", sampleExamUsed = false, bonusDay = null, promptsSeen = emptyList(),
                        freePathUsed = false, secondFreePathUsed = false, freeTopicUsed = false, secondFreeTopicUsed = false,
                        freePodcastUsed = false, freeLectureUsed = false,
                    )
                }
            }
        }
        if (BuildConfig.SERVER_URL.isNotEmpty()) Hint("The server counts too. Run reset-limits.sh there as well.")
    }
}
