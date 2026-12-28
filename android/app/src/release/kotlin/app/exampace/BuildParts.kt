package app.exampace

import android.content.Context
import androidx.compose.runtime.Composable
import app.exampace.data.ServerServices
import app.exampace.data.StudyRepository
import app.exampace.data.StudyServices
import app.exampace.store.PlayStore
import app.exampace.store.Store
import java.time.Clock
import kotlinx.coroutines.CoroutineScope

/** The real parts: our server, Google Play payments and the phone's clock. */
class BuildParts(context: Context, scope: CoroutineScope) {
    val clock: Clock = Clock.systemDefaultZone()
    val store: Store = PlayStore(context, scope)

    fun services(server: ServerServices): StudyServices = server

    @Composable
    @Suppress("UNUSED_PARAMETER") // The debug build uses them.
    fun TestPanel(repository: StudyRepository, onTimeChanged: () -> Unit) = Unit
}
