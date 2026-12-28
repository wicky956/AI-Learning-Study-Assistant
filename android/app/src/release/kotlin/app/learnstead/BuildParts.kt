package app.learnstead

import android.content.Context
import androidx.compose.runtime.Composable
import app.learnstead.data.ServerServices
import app.learnstead.data.StudyRepository
import app.learnstead.data.StudyServices
import app.learnstead.store.PlayStore
import app.learnstead.store.Store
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
