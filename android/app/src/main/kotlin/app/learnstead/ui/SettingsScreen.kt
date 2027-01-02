package app.learnstead.ui

import android.Manifest
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.learnstead.R
import app.learnstead.data.Profile
import app.learnstead.reminders.Reminders
import app.learnstead.sound.Sound
import app.learnstead.sound.whySilent
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the settings lead. */
class SettingsLinks(
    val teaching: () -> Unit,
    val data: () -> Unit,
    val help: () -> Unit,
    /** Null when this build cannot sign in. */
    val account: (() -> Unit)?,
)

/** What is set once and then left alone, in four groups. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    profile: Profile,
    privacyUrl: String,
    onChange: (Profile) -> Unit,
    /** The class and the style, in a few words. */
    teaching: String,
    /** The address of the account, when the student is signed in. */
    email: String?,
    links: SettingsLinks,
    testPanel: @Composable () -> Unit,
    onBack: () -> Unit,
) = SubPage("Settings", onBack) {
    val context = LocalContext.current
    val sounds = LocalSounds.current
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var refused by rememberSaveable { mutableStateOf(false) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (allowed) onChange(profile.copy(reminderOn = true))
        refused = !allowed
    }
    if (refused) ErrorText("Allow notifications for Learnstead in your phone's settings to get reminders.", Tone.CAREFUL)

    Group("Learning") {
        Entry(R.drawable.art_person, "How Pace teaches me", teaching, onClick = links.teaching)
        Line()
        val remind = { on: Boolean ->
            refused = false
            if (on && Build.VERSION.SDK_INT >= 33 && !Reminders.canNotify(context)) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else onChange(profile.copy(reminderOn = on))
        }
        if (profile.reminderOn) {
            val time = LocalTime.of(profile.reminderHour, profile.reminderMinute)
            val format = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a")
            // The row changes the time, and only the switch turns it off.
            Entry(R.drawable.art_clock, "Daily reminder", "At ${time.format(format)}. Tap to change", { Switch(true, remind, Modifier.semantics { contentDescription = "Daily reminder" }) }) { pickTime = true }
        } else {
            SwitchEntry(R.drawable.art_clock, "Daily reminder", "Off", false, remind)
        }
    }
    Group("App") {
        LightEntry()
        Line()
        SwitchEntry(R.drawable.art_podcast, "Sounds", "Off when your phone is on silent", profile.soundOn) { onChange(profile.copy(soundOn = it)) }
        if (profile.soundOn) {
            var silent by remember { mutableStateOf<String?>(null) }
            Column(Modifier.padding(start = 48.dp, end = 16.dp, bottom = 4.dp)) {
                SmallLink("Listen to one") {
                    silent = whySilent(context.getSystemService(AudioManager::class.java))
                    sounds.play(Sound.FINISH, 0)
                }
                silent?.let { Text(it, Modifier.padding(start = 8.dp, bottom = 8.dp), style = MaterialTheme.typography.bodySmall) }
            }
        }
        Line()
        SwitchEntry(R.drawable.art_bell, "Vibration", "When you answer or swipe a card", profile.vibrationOn) { onChange(profile.copy(vibrationOn = it)) }
    }
    Group("Account and data") {
        if (links.account != null) {
            Entry(R.drawable.art_cloud, "Save my progress", email ?: "Sign in with Google", onClick = links.account)
            Line()
        }
        Entry(R.drawable.art_folder, "My data", "Export or delete everything", onClick = links.data)
    }
    Group("Help") {
        Entry(R.drawable.art_lesson, "How Learnstead works", "Every feature in a few words", onClick = links.help)
        if (privacyUrl.isNotEmpty()) {
            Line()
            Entry(R.drawable.art_lock, "Privacy policy", null) { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, privacyUrl.toUri())) } }
        }
    }
    testPanel()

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
}

/** What is kept about the student, and how to take it along or delete it. */
@Composable
fun DataScreen(export: suspend () -> String, onDeleteAll: () -> Unit, signedIn: Boolean, onBack: () -> Unit) = SubPage("My data", onBack) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var delete by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            message = null
            val saved = runCatching {
                val text = export()
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }
            }
            message = if (saved.isSuccess) SAVED else FAILED
        }
    }

    message?.let { ErrorText(it, if (it == SAVED) Tone.INFO else Tone.WRONG) }
    Panel {
        PanelHead(
            "Your data",
            if (signedIn) "Your sets and results are kept on this phone and saved in your account." else "Your sets and results are kept on this phone, and in your Google backup if you use one.", Kind.TUTOR, R.drawable.art_cloud,
        )
        SecondButton("Export my data") { save.launch("learnstead-export.json") }
        TextButton({ delete = true }) { Text("Delete everything", color = MaterialTheme.colorScheme.error) }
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
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    GroupHead(title, null)
    Column(Modifier.fillMaxWidth().rise().card(18.dp).clip(RoundedCornerShape(18.dp)), content = content)
}

@Composable
private fun Line() = Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))

/** One line of a group. The whole line can be tapped. */
@Composable
private fun Entry(@DrawableRes art: Int, title: String, hint: String?, end: @Composable () -> Unit = { Icon(painterResource(R.drawable.ic_next), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }, onClick: () -> Unit) {
    val sounds = LocalSounds.current
    EntryRow(art, title, hint, Modifier.clickable(role = Role.Button) { sounds.play(Sound.TAP, 0); onClick() }, end)
}

@Composable
private fun SwitchEntry(@DrawableRes art: Int, title: String, hint: String, on: Boolean, onChange: (Boolean) -> Unit) =
    EntryRow(art, title, hint, Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange)) { Switch(on, onCheckedChange = null) }

@Composable
private fun EntryRow(@DrawableRes art: Int, title: String, hint: String?, action: Modifier, end: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().then(action).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Art(art, 26.dp)
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    end()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LightEntry() = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
    val light = LocalLight.current
    Art(R.drawable.art_moon, 26.dp)
    Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
        Text("Light or dark", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        // Three words in one bar need letters of a normal size.
        if (LocalDensity.current.fontScale > 1.15f) Choices(LightMode.entries, light.mode, { it.label }, light::choose)
        else SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            LightMode.entries.forEachIndexed { i, mode ->
                SegmentedButton(mode == light.mode, { light.choose(mode) }, SegmentedButtonDefaults.itemShape(i, LightMode.entries.size), icon = {}) { Text(mode.label, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

private const val SAVED = "Your data was saved."
private const val FAILED = "Your data couldn't be saved. Try another folder."
