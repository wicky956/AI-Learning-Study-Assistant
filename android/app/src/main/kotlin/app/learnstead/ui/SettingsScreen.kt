package app.learnstead.ui

import android.Manifest
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.learnstead.R
import app.learnstead.ads.Ads
import app.learnstead.data.Profile
import app.learnstead.reminders.Reminders
import app.learnstead.sound.Sound
import app.learnstead.sound.whySilent
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    profile: Profile,
    isPro: Boolean,
    ads: Ads?,
    privacyUrl: String,
    onChange: (Profile) -> Unit,
    onHelp: () -> Unit,
    onUpgrade: () -> Unit,
    export: suspend () -> String,
    onDeleteAll: () -> Unit,
    /** The panel for saving progress with a Google account. */
    accountPanel: @Composable () -> Unit,
    signedIn: Boolean,
    testPanel: @Composable () -> Unit,
    onBack: () -> Unit,
) = SubPage("Profile and settings", onBack) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scope = rememberCoroutineScope()
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var delete by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) onChange(profile.copy(reminderOn = true))
        message = if (allowed) null else "Allow notifications for Learnstead in your phone's settings to get reminders."
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val saved = runCatching {
                val text = export()
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }
            }
            message = if (saved.isSuccess) "Your data was saved." else "Your data couldn't be saved. Try another folder."
        }
    }

    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Daily reminder", Modifier.weight(1f))
            Switch(profile.reminderOn, { on ->
                if (on && Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(context)) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    onChange(profile.copy(reminderOn = on))
                }
            })
        }
        if (profile.reminderOn) {
            val time = LocalTime.of(profile.reminderHour, profile.reminderMinute)
            val format = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a")
            SecondButton("Remind me at ${time.format(format)}") { pickTime = true }
        }
    }
    Panel {
        val sounds = LocalSounds.current
        SwitchRow("Sounds", "Short sounds for buttons, answers and finished steps. They use the media volume and are off when your phone is on silent.", profile.soundOn) {
            onChange(profile.copy(soundOn = it))
        }
        if (profile.soundOn) {
            var silent by remember { mutableStateOf<String?>(null) }
            TextButton({
                silent = whySilent(context.getSystemService(AudioManager::class.java))
                sounds.play(Sound.FINISH, 0)
            }) { Text("Listen to one") }
            silent?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
        SwitchRow("Vibration", "A light touch when you answer or swipe a card.", profile.vibrationOn) { onChange(profile.copy(vibrationOn = it)) }
    }
    Panel {
        PanelHead("How Learnstead works", "Every feature in a few words, and the first steps again.", Kind.TUTOR, R.drawable.art_spark)
        SecondButton("Open the guide", onClick = onHelp)
    }
    Panel {
        PanelHead(
            if (isPro) "Learnstead Pro is active" else "Learnstead Pro",
            if (isPro) "See what is included or manage your plan." else "More sets, tutor replies and practice exams, and no ads.",
            Kind.CARDS,
            R.drawable.art_crown,
        )
        SecondButton(if (isPro) "Your plan" else "See Pro", onClick = onUpgrade)
    }
    accountPanel()
    Panel {
        PanelHead(
            "Your data",
            if (signedIn) "Your sets and results are kept on this phone and saved in your account." else "Your sets and results are kept on this phone, and in your Google backup if you use one.", Kind.TUTOR, R.drawable.art_cloud,
        )
        SecondButton("Export my data") { save.launch("learnstead-export.json") }
        TextButton({ delete = true }) { Text("Delete everything", color = androidx.compose.material3.MaterialTheme.colorScheme.error) }
        if (privacyUrl.isNotEmpty()) {
            TextButton({ runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, privacyUrl.toUri())) } }) { Text("Privacy policy") }
        }
        if (ads != null && activity != null && ads.hasPrivacyChoices) {
            TextButton({ ads.showPrivacyChoices(activity) }) { Text("Ad privacy choices") }
        }
    }
    testPanel()
    message?.let { Hint(it) }

    if (pickTime) {
        val state = rememberTimePickerState(profile.reminderHour, profile.reminderMinute, DateFormat.is24HourFormat(context))
        AlertDialog(
            onDismissRequest = { pickTime = false },
            confirmButton = {
                TextButton({
                    onChange(profile.copy(reminderHour = state.hour, reminderMinute = state.minute))
                    pickTime = false
                }) { Text("Set time") }
            },
            dismissButton = { TextButton({ pickTime = false }) { Text("Cancel") } },
            text = { TimePicker(state) },
        )
    }
    if (delete) {
        ConfirmDialog(
            "Delete everything?",
            "All sets, progress and settings will be removed from this phone" + (if (signedIn) ", and your saved progress from your account" else "") + ". This can't be undone.",
            "Delete", onDeleteAll,
        ) { delete = false }
    }
}

@Composable
private fun SwitchRow(title: String, text: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange),
    Arrangement.spacedBy(12.dp),
    Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(title)
        Hint(text)
    }
    Switch(on, onCheckedChange = null)
}
