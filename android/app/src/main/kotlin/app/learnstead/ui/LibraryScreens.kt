package app.learnstead.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.CardLevel
import app.learnstead.core.StudyRules
import app.learnstead.data.FullSet
import app.learnstead.data.Question
import app.learnstead.sound.Sound
import kotlin.math.roundToInt

@Composable
fun LibraryScreen(state: StudyState, top: TopLinks, onOpen: (String) -> Unit, onCards: (FullSet) -> Unit, onQuiz: (FullSet) -> Unit, onTutor: (FullSet) -> Unit, onAdd: () -> Unit, onPath: () -> Unit) = TabPage(state, top) {
    Text("Your study sets", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    PathBanner(state, onPath)
    if (state.sets.isEmpty()) {
        Panel {
            PanelHead("Nothing here yet", "Photos of pages, a file or your notes become notes, flashcards and a quiz.", Kind.CARDS, R.drawable.art_library)
            MainButton("Add material", shine = true, onClick = onAdd)
        }
    }
    var search by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(SetOrder.NEWEST) }
    var folder by rememberSaveable { mutableStateOf("") }
    // A folder without sets is gone.
    val open = folder.takeIf { it in state.folders }.orEmpty()
    if (state.sets.size > 1) {
        OutlinedTextField(
            search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Search your sets") }, singleLine = true, shape = MaterialTheme.shapes.medium,
            trailingIcon = if (search.isEmpty()) null else ({ TextButton({ search = "" }) { Text("Clear") } }),
        )
        Chips(SetOrder.entries.map { it.label }, order.ordinal) { order = SetOrder.entries[it] }
    }
    if (state.folders.isNotEmpty()) {
        Chips(listOf("All") + state.folders, state.folders.indexOf(open) + 1, { if (it == 0) null else R.drawable.art_folder }) { folder = if (it == 0) "" else state.folders[it - 1] }
    }
    val shown = findSets(state.sets, search, open, order, state.mastery)
    if (shown.isEmpty() && state.sets.isNotEmpty()) Hint("No set has \"${search.trim()}\" in it.")
    shown.forEach { full -> key(full.set.id) { SetCard(full, { onOpen(full.set.id) }, { onCards(full) }, { onQuiz(full) }, { onTutor(full) }) } }
}

enum class SetOrder(val label: String) { NEWEST("Newest"), NAME("A to Z"), WEAKEST("Least known") }

/** Looks in the title, the folder, the headings and the cards. Every word has to be there. */
internal fun findSets(sets: List<FullSet>, search: String, folder: String, order: SetOrder, mastery: Map<String, Double>): List<FullSet> {
    val words = search.lowercase().split(' ').filter { it.isNotBlank() }
    return sets.filter { full ->
        (folder.isEmpty() || full.set.folder == folder) && (
            words.isEmpty() || (listOf(full.set.title, full.set.folder) + full.notes.map { it.heading } + full.cards.flatMap { listOf(it.front, it.back) })
                .joinToString("\n").lowercase().let { text -> words.all { it in text } }
            )
    }.let { found ->
        when (order) {
            SetOrder.NEWEST -> found.sortedByDescending { it.set.createdAt }
            SetOrder.NAME -> found.sortedBy { it.set.title.lowercase() }
            SetOrder.WEAKEST -> found.sortedBy { mastery[it.set.id] ?: 0.0 }
        }
    }
}

/** One set with how well its cards are known, and every way to study it. */
@Composable
private fun SetCard(full: FullSet, onOpen: () -> Unit, onCards: () -> Unit, onQuiz: () -> Unit, onTutor: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Push(onOpen, Modifier.fillMaxWidth().rise(), edge = colors.outlineVariant.darker(0.06f), line = colors.outlineVariant, radius = 24.dp, align = Alignment.CenterStart) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Art(if (full.set.aiWritten) R.drawable.art_spark else subjectArt(full.set.title), 36.dp)
                Column(Modifier.weight(1f)) {
                    PanelTitle(full.set.title)
                    if (full.set.folder.isNotEmpty()) Hint("In ${full.set.folder}")
                    Hint("${count(full.cards.size, "card")}, ${count(full.usableQuestions.size, "question")}" + if (full.set.aiWritten) ". Written by AI" else "")
                }
                if (full.set.covered) Art(R.drawable.art_done, 28.dp, Modifier.semantics { contentDescription = "Covered" })
            }
            if (full.cards.isNotEmpty()) LevelRows(levelsOf(full.cards))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                Way(R.drawable.art_notes, "Notes", onOpen)
                if (full.cards.isNotEmpty()) Way(R.drawable.art_cards, "Cards", onCards)
                if (full.usableQuestions.isNotEmpty()) Way(R.drawable.art_quiz, "Quiz", onQuiz)
                Way(R.drawable.art_tutor, "Tutor", onTutor)
            }
        }
    }
}

@Composable
private fun RowScope.Way(art: Int, name: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Push(onClick, Modifier.weight(1f), colors.background, colors.outlineVariant.darker(0.06f), radius = 14.dp, lip = 3.dp, line = colors.outlineVariant) {
        Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Art(art, 26.dp)
            Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/** Leads to the AI Study Path, with its progress once there is one. */
@Composable
private fun PathBanner(state: StudyState, onPath: () -> Unit) = PickRow(
    R.drawable.art_spark, "AI Study Path", Modifier.rise(),
    if (state.path.isEmpty()) "No material? The AI plans your course and writes the lessons." else pathProgress(state), onClick = onPath,
)

@Composable
fun SetScreen(full: FullSet, isNew: Boolean, model: StudyViewModel, onLearn: () -> Unit, onLesson: () -> Unit, onCards: () -> Unit, onQuiz: () -> Unit, onTutor: () -> Unit, onBlanks: () -> Unit, onMatch: () -> Unit, onWritten: () -> Unit, onPodcast: () -> Unit, folders: List<String>, onBack: () -> Unit) = SubPage(
    full.set.title, onBack,
    actions = { SetMenu(full, folders, model, onBack) },
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    if (isNew) {
        Celebration(confetti = true) {
            Pace(Mood.CHEER, 104.dp)
            Text("Your study set is ready", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Applause(Sound.READY)
        }
    }
    val levels = levelsOf(full.cards)
    if (full.cards.isNotEmpty()) {
        Panel {
            PanelTitle(if (levels.getValue(CardLevel.NEW) == full.cards.size) "${count(full.cards.size, "card")} to learn" else "How well you know this")
            if (levels.values.count { it > 0 } > 1) LevelBar(levels)
            LevelRows(levels)
        }
    }
    if (tab == 0 && full.notes.any { it.bullets.isNotEmpty() }) TipCard(Tip.NEW_SET)
    if (full.set.aiWritten) SecondButton("Read the lesson", onClick = onLesson)
    val hasBlanks = remember(full.notes, full.pages, full.cards) { blanksOf(full, kotlin.random.Random(1)).size >= 3 }
    val hasMatch = remember(full.cards) { MatchSession.fitting(full.cards).size >= MatchSession.FEWEST }
    if (hasBlanks || hasMatch) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).rise(), Arrangement.spacedBy(12.dp)) {
            if (hasBlanks) PickTile(R.drawable.art_blank, "Fill in the blank", "Find the missing word", onClick = onBlanks)
            if (hasMatch) PickTile(R.drawable.art_match, "Match", full.set.bestMatchSeconds?.let { "Best: ${count(it, "second")}" } ?: "Beat the clock", onClick = onMatch)
        }
    }
    if (full.pages.any { it.text.isNotBlank() }) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).rise(), Arrangement.spacedBy(12.dp)) {
            PickTile(R.drawable.art_written, "Written test", "Your own words, graded", onClick = onWritten)
            PickTile(R.drawable.art_podcast, "Podcast", "Two voices explain it", onClick = onPodcast)
        }
    }
    ArtTabs(listOf("Notes" to R.drawable.art_notes, "Cards" to R.drawable.art_cards, "Quiz" to R.drawable.art_quiz), tab) { tab = it }
    when (tab) {
        0 -> {
            if (full.notes.any { it.bullets.isNotEmpty() }) {
                MainButton("Learn step by step", shine = true, onClick = onLearn)
            } else {
                Hint("This set has no short notes.")
            }
            full.notes.sortedBy { it.position }.forEachIndexed { at, note ->
                key(note.id) {
                    Panel {
                        val kind = Kind.entries[at % Kind.entries.size]
                        PanelTitle(note.heading)
                        note.bullets.forEachIndexed { i, bullet -> Point(bullet, note, full, kind, number = i + 1, wait = 500 + at * 250 + i * 250) }
                        Row {
                            SourceButton(full, note.sourcePage)
                            EditButton(
                                "Edit note",
                                listOf("Heading" to note.heading, "Points, one on each line" to note.bullets.joinToString("\n")),
                            ) { (heading, points) ->
                                model.updateNote(note.copy(heading = heading, bullets = points.lines().map { it.trim() }.filter { it.isNotEmpty() }))
                            }
                        }
                    }
                }
            }
        }
        1 -> {
            if (full.cards.isEmpty()) Hint("This set has no cards.") else MainButton("Practise ${count(minOf(full.cards.size, StudyRules.MAX_SESSION_CARDS), "card")}", shine = true, onClick = onCards)
            EditButton("Add a card", listOf("Front" to "", "Back" to ""), label = "Add your own card") { (front, back) ->
                model.addCard(full.set.id, front, back)
            }
            full.cards.sortedBy { it.position }.forEach { card ->
                key(card.id) {
                    Panel {
                        PanelTitle(card.front)
                        Text(card.back)
                        Row {
                            EditButton("Edit card", listOf("Front" to card.front, "Back" to card.back)) { (front, back) ->
                                model.editCard(card.id, front, back)
                            }
                            TextButton({ model.deleteCard(card.id) }) { Text("Delete") }
                        }
                    }
                }
            }
        }
        2 -> {
            if (full.usableQuestions.isEmpty()) Hint("This set has no questions.") else MainButton("Start quiz", shine = true, onClick = onQuiz)
            full.usableQuestions.sortedBy { it.position }.forEach { question ->
                key(question.id) {
                    Panel {
                        PanelTitle(question.question)
                        Hint("Answer: ${question.choices[question.correctIndex]}")
                        Row {
                            EditQuestion(question) { model.updateQuestion(it) }
                            TextButton({ model.deleteQuestion(question.id) }) { Text("Delete") }
                        }
                    }
                }
            }
        }
    }
    PickRow(R.drawable.art_tutor, "Ask the tutor about this", hint = "It explains your own pages.", onClick = onTutor)
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("I have covered this topic", fontWeight = FontWeight.SemiBold)
                Hint("A finished quiz also marks it.")
            }
            Switch(full.set.covered, { model.setCovered(full.set.id, it) })
        }
    }
}

/** Things that are needed rarely stay out of the way. */
@Composable
private fun SetMenu(full: FullSet, folders: List<String>, model: StudyViewModel, onBack: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    var delete by rememberSaveable { mutableStateOf(false) }
    var move by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton({ open = true }) { Text("⋮", Modifier.clearAndSetSemantics { contentDescription = "More" }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text("Move to a folder") }, { open = false; move = true })
            DropdownMenuItem({ Text("Delete this set", color = MaterialTheme.colorScheme.error) }, { open = false; delete = true })
        }
    }
    if (move) FolderDialog(full.set.folder, folders, { model.setFolder(full.set.id, it) }) { move = false }
    if (delete) {
        ConfirmDialog("Delete this set?", "Its notes, cards and questions will be removed from this phone.", "Delete", {
            onBack()
            model.deleteSet(full.set.id)
        }) { delete = false }
    }
}

@Composable
private fun FolderDialog(now: String, folders: List<String>, onMove: (String) -> Unit, onClose: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Move to a folder") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
                folders.forEach { PickRow(R.drawable.art_folder, it, chosen = it == now) { onMove(it); onClose() } }
                if (now.isNotEmpty()) PickRow(null, "No folder") { onMove(""); onClose() }
                OutlinedTextField(name, { name = it.take(MAX_FOLDER_NAME) }, Modifier.fillMaxWidth(), label = { Text("New folder") }, singleLine = true)
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onMove(name); onClose() }) { Text("Move") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    )
}

private const val MAX_FOLDER_NAME = 30

@Composable
private fun EditButton(title: String, fields: List<Pair<String, String>>, label: String = "Edit", onSave: (List<String>) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton({ open = true }) { Text(label) }
    if (!open) return
    var values by rememberSaveable { mutableStateOf(fields.map { it.second }) }
    EditDialog(title, values.all { it.isNotBlank() }, { onSave(values.map { it.trim() }) }, { open = false }) {
        fields.forEachIndexed { i, (label, _) ->
            OutlinedTextField(values[i], { new -> values = values.toMutableList().also { it[i] = new } }, label = { Text(label) })
        }
    }
}

@Composable
private fun EditQuestion(question: Question, onSave: (Question) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton({ open = true }) { Text("Edit") }
    if (!open) return
    var text by rememberSaveable { mutableStateOf(question.question) }
    var choices by rememberSaveable { mutableStateOf(question.choices) }
    var correct by rememberSaveable { mutableIntStateOf(question.correctIndex) }
    var explanation by rememberSaveable { mutableStateOf(question.explanation) }
    val valid = text.isNotBlank() && choices.all { it.isNotBlank() }
    EditDialog(
        "Edit question",
        valid,
        { onSave(question.copy(question = text.trim(), choices = choices.map { it.trim() }, correctIndex = correct, explanation = explanation.trim())) },
        { open = false },
    ) {
        OutlinedTextField(text, { text = it }, label = { Text("Question") })
        Hint("Select the right answer.")
        choices.forEachIndexed { i, choice ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(correct == i, { correct = i })
                OutlinedTextField(choice, { new -> choices = choices.toMutableList().also { it[i] = new } }, label = { Text("Choice ${i + 1}") })
            }
        }
        OutlinedTextField(explanation, { explanation = it }, label = { Text("Explanation") })
    }
}

@Composable
private fun EditDialog(title: String, valid: Boolean, onSave: () -> Unit, onClose: () -> Unit, content: @Composable () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(title) },
    text = {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    },
    confirmButton = { TextButton(enabled = valid, onClick = { onSave(); onClose() }) { Text("Save") } },
    dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
)
