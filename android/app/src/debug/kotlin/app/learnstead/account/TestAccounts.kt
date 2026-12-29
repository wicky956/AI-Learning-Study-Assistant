package app.learnstead.account

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.text.InputType
import android.widget.EditText
import androidx.core.content.edit
import app.learnstead.data.StudyException
import java.time.Instant
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Stands in for Google in test builds. The same name on another phone is the same account. */
class TestSignIn : GoogleSignIn {
    override suspend fun ask(activity: Activity, nonce: String): GoogleIdentity? {
        val name = suspendCancellableCoroutine<String?> { answer ->
            val field = EditText(activity).apply { hint = "waqas1"; inputType = InputType.TYPE_CLASS_TEXT; isSingleLine = true }
            val dialog = AlertDialog.Builder(activity)
                .setTitle("Test sign-in")
                .setMessage("This stands in for Google. Type any name, and use the same name on the next phone.")
                .setView(field)
                .setPositiveButton("Sign in") { _, _ -> answer.resume(field.text.toString()) }
                .setNegativeButton("Cancel") { _, _ -> answer.resume(null) }
                .setOnCancelListener { answer.resume(null) }
                .show()
            answer.invokeOnCancellation { dialog.dismiss() }
        } ?: return null
        val clean = name.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.take(30)
        if (clean.isEmpty()) throw StudyException("Type a name with letters or numbers.")
        return GoogleIdentity("test-$clean", "$clean@test")
    }
}

/** Stands in for the server when a test build has none. It keeps the progress on this phone. */
class PretendAccountServer(private val saved: SharedPreferences) : AccountServer {
    override suspend fun signIn(idToken: String) =
        SignedIn(idToken, saved.getLong("$idToken-time", 0).takeIf { it > 0 }?.let(Instant::ofEpochMilli))

    override suspend fun save(session: String, data: String, base: String?, replace: Boolean): String {
        val revision = saved.getInt("$session-revision", 0)
        if (!replace && revision.toString() != (base ?: "0")) throw StudyException("Another phone has saved newer progress.", status = 409)
        saved.edit { putString(session, data); putInt("$session-revision", revision + 1); putLong("$session-time", System.currentTimeMillis()) }
        return "${revision + 1}"
    }

    override suspend fun load(session: String, base: String?): SavedProgress? {
        val revision = saved.getInt("$session-revision", 0).toString()
        return if (revision == "0") null else SavedProgress(revision, if (revision == base) null else saved.getString(session, null))
    }

    override suspend fun signOut(session: String) = Unit
    override suspend fun delete(session: String) = saved.edit { remove(session); remove("$session-revision"); remove("$session-time") }
}
