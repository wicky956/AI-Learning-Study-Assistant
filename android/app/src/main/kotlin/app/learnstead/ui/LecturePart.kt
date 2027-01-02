package app.learnstead.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.learnstead.R
import app.learnstead.core.Use
import app.learnstead.lecture.Recorder
import app.learnstead.lecture.Recording
import app.learnstead.lecture.Spoken
import app.learnstead.lecture.Tape
import kotlinx.coroutines.delay

/** Records a lecture or takes a sound file, and has it written down on the phone. The words then become a study set. */
@Composable
fun LecturePart(form: NewSet, model: StudyViewModel, left: Int, minutes: Int, isPro: Boolean, onUpgrade: () -> Unit) {
    val recorder = model.recorder
    if (recorder == null || model.transcriber?.works != true) {
        Panel { PanelHead("This needs a phone with more memory", "Writing down speech takes at least 3 GB. Take photos of your lecture notes instead.", Kind.QUIZ, R.drawable.art_lecture) }
        return
    }
    val recording by recorder.state.collectAsStateWithLifecycle()
    // A recording that is running or waiting comes first, also when nothing is left.
    if (left == 0 && recording.tape == Tape.EMPTY && form.pages.isEmpty()) {
        NothingLeft(
            if (isPro) "You have used this month's lectures" else "You have used your free lecture",
            "Pro turns up to ${Use.LECTURES.pro} lectures a month into study sets, each up to ${app.learnstead.core.PRO_LECTURE_MINUTES} minutes long.", isPro, Kind.QUIZ, R.drawable.art_lecture, onUpgrade,
        )
        return
    }
    var language by rememberSaveable { mutableIntStateOf(0) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { yes -> refused = !yes; if (yes) recorder.start(minutes) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { model.writeLecture(it, Spoken.entries[language], minutes) } }

    fun record() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) recorder.start(minutes) else ask.launch(Manifest.permission.RECORD_AUDIO)
    }

    when {
        form.reading -> {
            // Otherwise the screen goes off after a moment, and the phone may stop the app.
            val view = LocalView.current
            DisposableEffect(view) {
                view.keepScreenOn = true
                onDispose { view.keepScreenOn = false }
            }
            Panel {
                PanelHead(if (form.downloading) "Getting ${Spoken.entries[language].label}" else "Writing down the words", if (form.downloading) "This happens only once. Later it works without internet." else "Keep the app open until this is done. Nothing is sent, your phone does it by itself.", Kind.TUTOR, R.drawable.art_lecture)
                Bar(form.part, Kind.TUTOR.bright, Modifier.semantics { contentDescription = "${(form.part * 100).toInt()} percent done" }, wait = 0)
                if (form.heard.isNotBlank()) Text("…${form.heard.takeLast(160)}", style = MaterialTheme.typography.bodyLarge)
            }
            MakingScene(Making.LECTURE, loading = false)
            TextButton({ model.resetNewSet() }) { Text("Stop") }
        }
        form.pages.isNotEmpty() -> Panel {
            PanelHead("${form.pages.sumOf { it.text.split(' ').size }} words written down", "This is how it starts. Names and special words can be wrong.", Kind.TUTOR, R.drawable.art_done)
            Hint(form.pages.first().text.short(260))
        }
        recording.active -> Running(recorder, recording, minutes)
        recording.tape == Tape.FULL -> {
            Panel {
                PanelHead("Your recording is ready", "${spoken(recording.millis)} long. It stays on your phone.", Kind.TUTOR, R.drawable.art_done)
                Language(model, language) { language = it }
                MainButton("Write it down", shine = true) { model.writeLecture(recorder.audio, Spoken.entries[language], minutes) }
                Delete(recorder)
            }
        }
        else -> {
            PaceSays("Put your phone near the teacher. I write down what is said, and you get notes, cards and a quiz.", Mood.LISTEN)
            Language(model, language) { language = it }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).rise(), Arrangement.spacedBy(12.dp)) {
                PickTile(R.drawable.art_lecture, "Record now", "Up to $minutes minutes") { record() }
                PickTile(R.drawable.art_folder, "Choose a recording", "MP3, M4A or WAV") { pick.launch(arrayOf("audio/*")) }
            }
            recording.problem?.let { ErrorText(it) }
            if (refused) {
                ErrorText("Learnstead needs the microphone to record your lecture.")
                SecondButton("Open the phone's settings") {
                    runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
                }
            }
            Hint("Ask your teacher first. The recording stays on your phone and is deleted when your study set is ready." + if (isPro) "" else " The free version includes one lecture.")
        }
    }
}

@Composable
private fun Language(model: StudyViewModel, chosen: Int, onPick: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    PanelTitle("Language of the lecture")
    Chips(Spoken.entries.map { it.label }, chosen, onPick = onPick)
    val size = remember(chosen) { model.transcriber?.download(Spoken.entries[chosen]) ?: 0 }
    if (size > 0) Hint("The first time, your phone downloads $size MB for this. Use Wi-Fi if you can.")
}

@Composable
private fun Delete(recorder: Recorder) {
    var sure by rememberSaveable { mutableStateOf(false) }
    TextButton({ sure = true }) { Text("Delete the recording") }
    if (sure) ConfirmDialog("Delete the recording?", "You can't get it back.", "Delete", recorder::discard) { sure = false }
}

fun clock(millis: Long): String = "%d:%02d".format(millis / 60_000, millis / 1_000 % 60)
private fun spoken(millis: Long) = if (millis < 60_000) count((millis / 1_000).toInt(), "second") else count(((millis + 30_000) / 60_000).toInt(), "minute")

/** The bars show how loud it really is, so the student sees that the teacher is heard. */
@Composable
private fun Running(recorder: Recorder, recording: Recording, minutes: Int) = Panel {
    val on = recording.tape == Tape.RUNNING
    var length by remember { mutableLongStateOf(recording.length(recorder.now())) }
    val bars = remember { mutableStateListOf<Float>().apply { repeat(BARS) { add(0f) } } }
    LaunchedEffect(recording) {
        length = recording.length(recorder.now())
        while (on) {
            delay(120)
            length = recording.length(recorder.now())
            bars.removeAt(0)
            bars += recorder.loudness()
        }
    }
    PanelHead(if (on) "Recording" else "Paused", "Stops by itself after $minutes minutes.", Kind.QUIZ, R.drawable.art_lecture)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(clock(length), Modifier.clearAndSetSemantics { contentDescription = "${spoken(length)} recorded" }, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
    }
    val color = if (on) Kind.QUIZ.bright else MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(72.dp)) {
            val gap = size.width / BARS
            bars.forEachIndexed { i, loud ->
                val half = (3.dp.toPx() + loud * (size.height / 2 - 3.dp.toPx())) / 1f
                val x = gap * (i + 0.5f)
                drawLine(color, Offset(x, center.y - half), Offset(x, center.y + half), gap * 0.55f, StrokeCap.Round)
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
        SecondButton(if (on) "Pause" else "Go on", modifier = Modifier.weight(1f)) { if (on) recorder.pause() else recorder.resume() }
        MainButton("Finish", modifier = Modifier.weight(1f), icon = R.drawable.ic_check) { recorder.stop() }
    }
    Hint("You can turn off the screen or use another app. The recording goes on.")
}

private const val BARS = 40
