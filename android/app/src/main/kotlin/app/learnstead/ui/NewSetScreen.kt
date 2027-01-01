package app.learnstead.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.FREE_LECTURE_MINUTES
import app.learnstead.core.MAX_PAGES_PER_SET
import app.learnstead.core.Material
import app.learnstead.core.PRO_LECTURE_MINUTES
import app.learnstead.core.Use
import app.learnstead.data.PageReader
import app.learnstead.data.PathTopic

private val FILE_TYPES = arrayOf(
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
    // The old formats can be picked too, and the app then says how to save them again.
    "application/msword", "application/vnd.ms-powerpoint",
)

/** How many lessons the AI can still write. */
fun left(sets: Int) = if (sets == 0) "No AI lessons left this month" else "${count(sets, "AI lesson")} left this month"

/** [first] was picked in the add menu, so its camera or file picker opens at once. */
@Composable
fun NewSetScreen(form: NewSet, first: AddWay?, /** A topic of the class that these pages teach. */ topic: PathTopic?, setsLeft: Int, lecturesLeft: Int, newHere: Boolean, model: StudyViewModel, onUpgrade: ((UpgradeReason) -> Unit)?, onBack: () -> Unit) {
    var way by rememberSaveable { mutableStateOf(first) }
    // Writing down a lecture can take long, so it has a button to stop it and the way back stays.
    val reading = form.reading && way != AddWay.LECTURE
    SubPage("Add my pages", onBack, busy = form.creating || reading) {
    var notes by rememberSaveable { mutableStateOf("") }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(model::readFile) }
    val photos = rememberPagePhotos(MAX_PAGES_PER_SET) { model.resetNewSet() }

    fun open(chosen: AddWay) = when (chosen) {
        AddWay.CAMERA -> photos.take()
        AddWay.PHOTOS -> photos.choose()
        AddWay.FILE -> file.launch(FILE_TYPES)
        AddWay.NOTES, AddWay.LECTURE -> Unit
    }

    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!opened) way?.let(::open)
        opened = true
    }

    var quick by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable(form.sourceName) { mutableStateOf(topic?.title ?: form.title) }
    var part by rememberSaveable(form.sourceName) { mutableIntStateOf(0) }
    if (form.creating) {
        PanelHead(if (quick) "Making your practice" else "Making your lesson", if (quick) "Your phone does this alone." else "This can take a minute.", Kind.CARDS)
        MakingScene(if (quick) Making.QUESTIONS else Making.LESSON, "Every card and question will name the page it comes from.", "You can edit or delete anything in the set later.", "Once the lesson is made, it works without the internet.")
        return@SubPage
    }

    if (reading) {
        PanelHead("Reading your pages", "Your phone does this alone.", Kind.TUTOR, R.drawable.art_camera)
        MakingScene(Making.READING, "I look for the lines that matter.", "You can check the words before they are used.")
        return@SubPage
    }

    val now = way
    if (now == null) {
        PaceSays("What do you have? I turn it into notes, flashcards and a quiz.")
        AddWay.entries.filter { it != AddWay.LECTURE }.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).rise(), Arrangement.spacedBy(12.dp)) {
                pair.forEach { PickTile(it.art, it.title, it.hint) { way = it; open(it) } }
            }
        }
        AddWay.LECTURE.let { PickRow(it.art, it.title, Modifier.rise(), it.hint) { way = it } }
        Hint("${left(setsLeft)}. Quick practice has no limit.")
        form.error?.let { ErrorText(it) }
        return@SubPage
    }

    if (setsLeft == 0 && now == AddWay.LECTURE) {
        PanelHead("A lecture becomes an AI lesson", "${left(0)}. New ones start on the 1st.", now.kind, now.art)
        if (onUpgrade != null) MainButton("See Pro", icon = R.drawable.ic_crown) { onUpgrade(UpgradeReason.LECTURE) }
        TextButton({ way = null }) { Text("Use something else") }
        return@SubPage
    }
    val busy = form.reading
    val photographed = now == AddWay.CAMERA || now == AddWay.PHOTOS
    PanelHead(
        if (photographed) "Your pages" else now.title,
        when {
            !photographed -> now.hint
            photos.pages.isEmpty() -> "Take a clear picture of each page. Up to $MAX_PAGES_PER_SET pages make one set."
            else -> "${count(photos.pages.size, "page")} of $MAX_PAGES_PER_SET. Add more, or read them now."
        },
        now.kind, now.art,
    )
    when (now) {
        AddWay.CAMERA, AddWay.PHOTOS -> {
            PageStrip(photos, !busy)
            if (photos.pages.isNotEmpty() && form.pages.isEmpty() && !busy) {
                MainButton("Read ${count(photos.pages.size, "page")}", shine = true) { model.readPhotos(photos.pages, topic?.title.orEmpty()) }
            }
            if (!photos.full) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                    SecondButton(if (photos.pages.isEmpty()) "Open the camera" else "Take another page", !busy, Modifier.weight(1f), R.drawable.ic_camera, photos.take)
                    SecondButton("From gallery", !busy, Modifier.weight(1f), R.drawable.ic_add, photos.choose)
                }
            }
        }
        AddWay.FILE -> SecondButton(if (form.pages.isEmpty()) "Choose a file" else "Choose another file", !busy) { open(now) }
        AddWay.LECTURE -> LecturePart(form, model, lecturesLeft, if (onUpgrade == null) PRO_LECTURE_MINUTES else FREE_LECTURE_MINUTES, onUpgrade == null) { onUpgrade?.invoke(UpgradeReason.LECTURE) }
        AddWay.NOTES -> OutlinedTextField(
            notes, { notes = it }, Modifier.fillMaxWidth().heightIn(min = 180.dp),
            enabled = !busy, label = { Text("Paste or type your notes") }, shape = androidx.compose.material3.MaterialTheme.shapes.medium,
        )
    }
    val pages = if (now == AddWay.NOTES) remember(notes) { PageReader.pagesFromNotes(notes) } else form.pages
    // It stays while the student changes the text, also when hardly anything is left of it.
    if (photographed && form.photographed.isNotEmpty()) PageCheck(form.photographed, !busy, model::changePage)
    val hasText = pages.any { it.text.length >= PageReader.MIN_PAGE_TEXT }
    if (hasText) {
        val parts = remember(pages) { Material.split(pages) }
        if (photographed) {
            // The student should know at once when a photo was too dark to read.
            val empty = pages.filter { it.text.length < PageReader.MIN_PAGE_TEXT }.map { it.pageNumber }
            Hint("Read ${count(pages.size - empty.size, "page")}." + if (empty.isEmpty()) "" else " No text was found on page ${empty.joinToString()}. Take it again in better light if you need it.")
        }
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Topic name") }, singleLine = true, shape = androidx.compose.material3.MaterialTheme.shapes.medium)
        if (title.isBlank()) Hint("Leave it empty and the app names it after what your pages are about.")
        if (parts.size > 1) {
            PanelTitle("Choose one part")
            parts.forEachIndexed { i, p ->
                PickRow(null, p.label, hint = if (p.firstPage == p.lastPage) "Page ${p.firstPage}" else "Pages ${p.firstPage} to ${p.lastPage}", chosen = part == i, enabled = !busy) { part = i }
            }
        }
        val chosen = parts[part.coerceAtMost(parts.lastIndex)].let { p -> pages.filter { it.pageNumber in p.firstPage..p.lastPage } }
        val source = if (now == AddWay.NOTES) "Typed notes" else form.sourceName
        val lecture = now == AddWay.LECTURE
        val makeLesson = {
            quick = false
            model.createSet(title, source, chosen, lecture, topic?.id)
        }
        if (!lecture) {
            TwoWays(setsLeft, onUpgrade == null, newHere, { if (setsLeft > 0) makeLesson() else onUpgrade?.invoke(UpgradeReason.SETS) }) { quick = true; model.createQuickSet(title, source, chosen, topic?.id) }
            Hint("For an AI lesson only the text of these pages is sent. Quick practice sends nothing.")
        } else if (setsLeft > 0) {
            MainButton("Make my lesson", shine = true, icon = R.drawable.ic_spark, onClick = makeLesson)
            Hint("The AI explains it. ${left(setsLeft)}. Only the text of the lecture is sent, and the recording stays on your phone.")
        }
    }
    if (setsLeft == 0) {
        Hint("${left(0)}. New ones start on the 1st.")
    }
    form.error?.let { ErrorText(it) }
    if (!busy) TextButton({ way = null; model.resetNewSet() }) { Text("Use something else") }
    }
}
