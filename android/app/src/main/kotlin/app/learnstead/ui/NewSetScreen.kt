package app.learnstead.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.learnstead.R
import app.learnstead.core.MAX_PAGES_PER_SET
import app.learnstead.core.Material
import app.learnstead.data.PageReader
import java.io.File

@Composable
fun NewSetScreen(form: NewSet, setsLeft: Int, model: StudyViewModel, onUpgrade: (() -> Unit)?, onBack: () -> Unit, onPath: () -> Unit) = SubPage("Add material", onBack) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var notes by rememberSaveable { mutableStateOf("") }
    var cameraFile by rememberSaveable { mutableStateOf<Uri?>(null) }

    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(model::readPdf) }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PAGES_PER_SET)) { uris ->
        if (uris.isNotEmpty()) model.readPhotos(uris)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = cameraFile
        if (taken && uri != null) model.readPhotos(listOf(uri))
    }

    if (setsLeft == 0) {
        Panel {
            PanelTitle("No new sets left this month")
            Hint("New sets start again on the 1st. You can still study all the sets you have.")
        }
        if (onUpgrade != null) MainButton("See Pro", onClick = onUpgrade)
        return@SubPage
    }
    Hint("${count(setsLeft, "new set")} left this month")

    var title by rememberSaveable(form.sourceName) { mutableStateOf(form.title) }
    var part by rememberSaveable(form.sourceName) { mutableIntStateOf(0) }
    if (form.creating) {
        PanelHead("Making your study set", "This can take a minute.", Kind.CARDS)
        MakingScene(Kind.CARDS)
        Waiting("Every card and question will name the page it comes from.", "You can edit or delete anything in the set later.", "Once the set is made, it works without the internet.")
        return@SubPage
    }

    when (tab) {
        0 -> PanelHead("From a PDF", "Lecture notes, slides saved as PDF, or a book chapter.", Kind.QUIZ, R.drawable.ic_pdf)
        1 -> PanelHead("From photos", "Take a clear picture of each page.", Kind.TUTOR, R.drawable.ic_camera)
        else -> PanelHead("From your notes", "Paste text or type it here.", Kind.CARDS, R.drawable.ic_notes)
    }
    PrimaryTabRow(tab) {
        listOf("PDF", "Photo", "Notes").forEachIndexed { i, name ->
            Tab(tab == i, { if (tab != i) { tab = i; model.resetNewSet() } }, text = { Text(name) })
        }
    }

    val busy = form.reading
    when (tab) {
        0 -> SecondButton(if (form.pages.isEmpty()) "Choose a PDF" else "Choose another PDF", !busy) { pdf.launch(arrayOf("application/pdf")) }
        1 -> {
            SecondButton("Take a photo", !busy) {
                val uri = newPhotoFile(context)
                cameraFile = uri
                camera.launch(uri)
            }
            SecondButton("Choose photos", !busy) {
                photos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
        2 -> OutlinedTextField(
            notes, { notes = it }, Modifier.fillMaxWidth().heightIn(min = 180.dp),
            enabled = !busy, label = { Text("Paste or type your notes") },
        )
    }
    if (form.reading) {
        MakingScene(Kind.TUTOR)
        Hint("Reading the pages on your phone")
    }

    val pages = if (tab == 2) remember(notes) { PageReader.pagesFromNotes(notes) } else form.pages
    val hasText = pages.any { it.text.length >= PageReader.MIN_PAGE_TEXT }
    if (hasText) {
        val parts = remember(pages) { Material.split(pages) }
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), enabled = !busy, label = { Text("Topic name") }, singleLine = true)
        if (parts.size > 1) {
            PanelTitle("Choose one part")
            parts.forEachIndexed { i, p ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(part == i, enabled = !busy, role = Role.RadioButton) { part = i },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(part == i, onClick = null)
                    Text("  ${p.label} (${if (p.firstPage == p.lastPage) "page ${p.firstPage}" else "pages ${p.firstPage} to ${p.lastPage}"})")
                }
            }
        }
        Hint("Only the text of these pages is sent to make your set. The file stays on your phone.")
        MainButton("Make study set") {
            val chosen = parts[part.coerceAtMost(parts.lastIndex)]
            model.createSet(
                title,
                if (tab == 2) "Typed notes" else form.sourceName,
                pages.filter { it.pageNumber in chosen.firstPage..chosen.lastPage },
            )
        }
    }
    form.error?.let { ErrorText(it) }
    if (!hasText && !busy) TextButton(onPath) { Text("No material? Let the AI write it") }
}

internal fun newPhotoFile(context: Context): Uri {
    val folder = File(context.cacheDir, "photos").apply { mkdirs() }
    // Older photos have been read already.
    folder.listFiles()?.forEach { it.delete() }
    return FileProvider.getUriForFile(context, "${context.packageName}.files", File(folder, "${System.currentTimeMillis()}.jpg"))
}
