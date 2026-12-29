package app.learnstead.account

import android.app.Activity
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import app.learnstead.data.StudyException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

/** [clientId] is the OAuth client of type "Web application", because the token is for our server. */
class PlaySignIn(private val clientId: String) : GoogleSignIn {
    override suspend fun ask(activity: Activity, nonce: String): GoogleIdentity? {
        val option = GetSignInWithGoogleOption.Builder(clientId).setNonce(nonce).build()
        try {
            val answer = CredentialManager.create(activity).getCredential(activity, GetCredentialRequest(listOf(option))).credential
            if (answer !is CustomCredential || answer.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) throw StudyException(FAILED)
            return GoogleIdTokenCredential.createFrom(answer.data).let { GoogleIdentity(it.idToken, it.email ?: "Google account") }
        } catch (_: GetCredentialCancellationException) {
            return null
        } catch (e: NoCredentialException) {
            throw StudyException("Add a Google account in your phone's settings first, then try again.", e)
        } catch (e: GetCredentialException) {
            throw StudyException(FAILED, e)
        } catch (e: GoogleIdTokenParsingException) {
            throw StudyException(FAILED, e)
        }
    }

    override suspend fun forget(activity: Activity) = try {
        CredentialManager.create(activity).clearCredentialState(ClearCredentialStateRequest())
    } catch (_: ClearCredentialException) {
        // Google then suggests the same account next time.
    }

    private companion object {
        const val FAILED = "Google sign-in didn't work. Update Google Play services, check your connection and try again."
    }
}
