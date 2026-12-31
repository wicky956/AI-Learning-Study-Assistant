package app.learnstead.account

import android.app.Activity
import android.content.SharedPreferences
import androidx.core.content.edit
import app.learnstead.data.Backup
import app.learnstead.data.StudyException
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class GoogleIdentity(val idToken: String, val email: String)

/** Google's own sign-in window. */
interface GoogleSignIn {
    /** Null when the student closed the window. [nonce] ties the answer to this phone. */
    suspend fun ask(activity: Activity, nonce: String): GoogleIdentity?
    suspend fun forget(activity: Activity) = Unit
}

/** [savedAt] is null when the account has no saved progress yet. */
class SignedIn(val session: String, val savedAt: Instant?)

/** [data] is null when the phone already has this [revision]. */
class SavedProgress(val revision: String, val data: String?)

/** The part of our server that keeps the progress of signed-in students. */
interface AccountServer {
    suspend fun signIn(idToken: String): SignedIn
    /** Returns the new revision. Fails with status 409 when the save is no longer the one with revision [base]. */
    suspend fun save(session: String, data: String, base: String?, replace: Boolean): String
    suspend fun load(session: String, base: String?): SavedProgress?
    suspend fun signOut(session: String)
    suspend fun delete(session: String)
}

data class AccountState(
    /** Null when nobody is signed in. */
    val email: String? = null,
    val savedAt: Instant? = null,
    val busy: Boolean = false,
    /** Set when the phone and the account have different progress and the student must pick one. */
    val choice: Choice? = null,
    val message: String? = null,
)

/** [savedAt] is unknown when another phone has just saved. */
data class Choice(val savedAt: Instant?)

/** Saves the progress with the student's Google account and brings it back on another phone. */
class Accounts(
    private val google: GoogleSignIn,
    private val server: AccountServer,
    private val backup: Backup,
    private val saved: SharedPreferences,
    private val deviceId: () -> String,
    private val now: () -> Instant = Instant::now,
    /** After other progress has replaced what was on this phone. */
    private val onRestored: suspend () -> Unit = {},
) {
    private val working = Mutex()
    private val current = MutableStateFlow(
        AccountState(saved.getString(EMAIL, null), saved.getLong(SAVED_AT, 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli)),
    )
    val state: StateFlow<AccountState> = current
    val session: String? get() = saved.getString(SESSION, null)
    private var checkedAt: Instant? = null

    /** [age] is given in the welcome steps, where saved progress opens at once because there is nothing to lose. */
    suspend fun signIn(activity: Activity, age: Int? = null) = work {
        val identity = google.ask(activity, deviceId()) ?: return@work
        val answer = server.signIn(identity.idToken)
        saved.edit { clear(); putString(SESSION, answer.session); putString(EMAIL, identity.email) }
        current.update { AccountState(identity.email, busy = true) }
        when {
            answer.savedAt == null && age == null -> upload(replace = false)
            answer.savedAt == null -> say("This account has no saved progress yet. Go on, and Learnstead saves it from now on.")
            age != null -> bringBack(age)
            else -> current.update { it.copy(choice = Choice(answer.savedAt)) }
        }
    }

    /** The student's answer to [Choice]. The other progress is gone after it. */
    suspend fun choose(useSaved: Boolean, age: Int) = work {
        if (useSaved) bringBack(age) else upload(replace = true)
        current.update { it.copy(choice = null) }
    }

    suspend fun saveNow() = work { upload(replace = false) }

    /** Saves in the background. Returns false when it should be tried again later. */
    suspend fun save(): Boolean = working.withLock {
        if (session == null || current.value.choice != null) return true
        try {
            upload(replace = false)
            true
        } catch (e: StudyException) {
            explain(e, quiet = true)
            e.status != null && e.status < 500
        }
    }

    /** When the app opens: gets what another phone saved since the last time. */
    suspend fun check(age: Int): Unit = working.withLock {
        val session = session ?: return
        if (current.value.choice != null || checkedAt?.plusSeconds(CHECK_EVERY)?.isAfter(now()) == true) return
        checkedAt = now()
        try {
            val base = saved.getString(REVISION, null)
            val progress = server.load(session, base)
            if (progress?.data == null) return
            if (backup.make()?.print == saved.getString(PRINT, null)) use(progress, age) else current.update { it.copy(choice = Choice(null)) }
        } catch (e: StudyException) {
            explain(e, quiet = true)
        }
    }

    /** The progress stays on this phone and in the account. */
    suspend fun signOut(activity: Activity) = work {
        val session = session ?: return@work
        if (current.value.choice == null) quietly { upload(replace = false) }
        quietly { server.signOut(session) }
        google.forget(activity)
        end()
    }

    /** Removes the account and its saved progress from the server. Returns false when that failed. */
    suspend fun delete(): Boolean {
        val session = session ?: return true
        work {
            server.delete(session)
            end("Your saved progress was deleted. What is on this phone is still here.")
        }
        return this.session == null
    }

    private suspend fun bringBack(age: Int) {
        val progress = server.load(session!!, null)
        if (progress?.data == null) say("This account has no saved progress yet.") else use(progress, age)
    }

    private suspend fun use(progress: SavedProgress, age: Int) {
        backup.restore(progress.data!!, age)
        remember(progress.revision, backup.make()?.print)
        onRestored()
    }

    private suspend fun upload(replace: Boolean) {
        val copy = backup.make() ?: return
        if (!replace && copy.print == saved.getString(PRINT, null)) return
        remember(server.save(session!!, copy.data, saved.getString(REVISION, null), replace), copy.print)
    }

    private fun remember(revision: String, print: String?) {
        val time = now()
        saved.edit { putString(REVISION, revision); putString(PRINT, print); putLong(SAVED_AT, time.toEpochMilli()) }
        current.update { it.copy(savedAt = time, message = null) }
    }

    private suspend fun work(block: suspend () -> Unit) = working.withLock {
        current.update { it.copy(busy = true, message = null) }
        try {
            block()
        } catch (e: StudyException) {
            explain(e, quiet = false)
        } finally {
            current.update { it.copy(busy = false) }
        }
    }

    private suspend fun quietly(block: suspend () -> Unit) = try { block() } catch (_: StudyException) { }

    private fun explain(e: StudyException, quiet: Boolean) = when (e.status) {
        401 -> if (session != null) end("You were signed out. Sign in again to save your progress.") else say(e.message)
        409 -> current.update { it.copy(choice = Choice(null)) }
        // The next try is soon enough. The student did not ask for this one.
        else -> if (quiet && (e.status == null || e.status >= 500)) Unit else say(e.message)
    }

    private fun say(message: String?) = current.update { it.copy(message = message) }

    private fun end(message: String? = null) {
        saved.edit { clear() }
        checkedAt = null
        current.update { AccountState(message = message, busy = it.busy) }
    }

    private companion object {
        const val SESSION = "session"
        const val EMAIL = "email"
        const val REVISION = "revision"
        const val PRINT = "print"
        const val SAVED_AT = "savedAt"
        const val CHECK_EVERY = 15 * 60L
    }
}
