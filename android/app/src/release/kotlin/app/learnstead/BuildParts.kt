package app.learnstead

import android.content.Context
import androidx.compose.runtime.Composable
import app.learnstead.account.AccountServer
import app.learnstead.account.GoogleSignIn
import app.learnstead.account.PlaySignIn
import app.learnstead.data.ServerServices
import app.learnstead.data.StudyRepository
import app.learnstead.data.StudyServices
import app.learnstead.data.deviceId
import app.learnstead.store.PlayStore
import app.learnstead.store.Store
import java.time.Clock
import kotlinx.coroutines.CoroutineScope

/** The real parts: our server, Google Play payments and the phone's clock. */
class BuildParts(private val context: Context, scope: CoroutineScope) {
    val clock: Clock = Clock.systemDefaultZone()
    val store: Store = PlayStore(context, scope)

    fun deviceId(): String = deviceId(context)
    fun countedAccount(session: String?): String? = session
    fun services(server: ServerServices): StudyServices = server
    fun accountServer(server: ServerServices): AccountServer = server

    /** Null hides everything about saving progress. */
    val googleSignIn: GoogleSignIn? =
        if (BuildConfig.GOOGLE_CLIENT_ID.isEmpty() || BuildConfig.SERVER_URL.isEmpty()) null else PlaySignIn(BuildConfig.GOOGLE_CLIENT_ID)

    @Composable
    @Suppress("UNUSED_PARAMETER") // The debug build uses them.
    fun TestPanel(repository: StudyRepository, onTimeChanged: () -> Unit, onReset: () -> Unit) = Unit

    @Composable
    @Suppress("UNUSED_PARAMETER")
    fun TestReset(repository: StudyRepository, onReset: () -> Unit) = Unit
}
