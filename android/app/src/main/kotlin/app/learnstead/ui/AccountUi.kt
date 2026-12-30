package app.learnstead.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.account.AccountState
import app.learnstead.account.Choice
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// Everything about saving progress with a Google account.

/** White with a thin line and the colored mark, as Google asks for its sign-in buttons. */
@Composable
private fun GoogleButton(busy: Boolean, onClick: () -> Unit) = OutlinedButton(
    onClick,
    Modifier.fillMaxWidth().heightIn(min = 54.dp),
    enabled = !busy,
    shape = MaterialTheme.shapes.medium,
    colors = ButtonDefaults.outlinedButtonColors(Color.White, Color(0xFF1F1F1F), Color.White, Color(0xFF1F1F1F)),
    border = BorderStroke(1.dp, Color(0xFF747775)),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(painterResource(R.drawable.ic_google), contentDescription = null, Modifier.size(20.dp), tint = Color.Unspecified)
        }
        Text(if (busy) "Please wait" else "Sign in with Google", fontWeight = FontWeight.Medium)
    }
}

private fun Instant.savedText(): String {
    val at = atZone(ZoneId.systemDefault())
    val time = at.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    return if (at.toLocalDate() == LocalDate.now()) "today at $time" else "on ${at.toLocalDate().pretty()} at $time"
}

/** In Settings. */
@Composable
fun AccountPanel(state: AccountState, model: StudyViewModel) = Panel {
    val activity = LocalActivity.current
    var delete by rememberSaveable { mutableStateOf(false) }
    if (state.email == null) {
        PanelHead("Save your progress", "Sign in, and a new phone brings back your subjects, sets, results and badges.", Kind.QUIZ, R.drawable.art_cloud)
        GoogleButton(state.busy) { activity?.let { model.signIn(it) } }
        Hint("You can use the app without an account too.")
    } else {
        PanelHead("Your progress is saved", state.email, Kind.QUIZ, R.drawable.art_cloud, done = state.savedAt != null)
        Hint(state.savedAt?.let { "Last saved ${it.savedText()}. It is saved again each time you leave the app." } ?: "Your progress is saved when you leave the app.")
        SecondButton(if (state.busy) "Please wait" else "Save now", enabled = !state.busy) { model.saveNow() }
        TextButton({ activity?.let { model.signOut(it) } }, enabled = !state.busy) { Text("Sign out") }
        TextButton({ delete = true }, enabled = !state.busy) { Text("Delete saved progress", color = MaterialTheme.colorScheme.error) }
    }
    state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    if (delete) {
        ConfirmDialog(
            "Delete saved progress?", "Your account and its saved progress are removed from our server, and you are signed out on every phone. What is on this phone stays.",
            "Delete", { model.deleteSavedProgress() },
        ) { delete = false }
    }
}

/** In the welcome steps, for students with a new phone. */
@Composable
fun BringBackPanel(state: AccountState, onSignIn: () -> Unit) = Panel {
    PanelHead("Used Learnstead before?", "Sign in to bring back your saved progress.", Kind.QUIZ, R.drawable.art_cloud)
    if (state.email == null) GoogleButton(state.busy, onSignIn) else Hint("Signed in as ${state.email}")
    state.message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
}

/** Stays open until the student picks one, because the other progress is lost. */
@Composable
fun ChooseProgressDialog(choice: Choice, state: AccountState, model: StudyViewModel) {
    val activity = LocalActivity.current
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Which progress do you want to keep?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    (choice.savedAt?.let { "Your account has progress that was saved ${it.savedText()}." } ?: "Another phone has saved newer progress in your account.") +
                        " This phone has different progress. You can keep one of them, and the other one is deleted.",
                )
                MainButton("Use the saved progress", enabled = !state.busy) { model.chooseProgress(useSaved = true) }
                SecondButton("Keep what is on this phone", enabled = !state.busy) { model.chooseProgress(useSaved = false) }
                state.message?.let { ErrorText(it) }
            }
        },
        confirmButton = { TextButton({ activity?.let { model.signOut(it) } }, enabled = !state.busy) { Text("Decide later and sign out") } },
    )
}
