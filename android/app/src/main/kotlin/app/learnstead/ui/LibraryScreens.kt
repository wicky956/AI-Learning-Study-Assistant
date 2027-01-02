package app.learnstead.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.core.KeyTerms
import app.learnstead.core.StudyRules
import app.learnstead.data.FullSet
import app.learnstead.data.Note
import app.learnstead.data.Question
import app.learnstead.data.SetProgress
import app.learnstead.sound.Sound

/** The student's own pages. They stay apart from the class, and the tutor and the quizzes know them too. */
@Composable
fun NotesScreen(state: StudyState, onAdd: (AddWay) -> Unit, onOpen: (FullSet, TopicTab) -> Unit, onSample: () -> Unit) = TabPage("My notes", "Your own pages become a lesson and a quiz") {
    AddWay.entries.filter { it != AddWay.PHOTOS }.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().rise(), Arrangement.spacedBy(10.dp)) { pair.forEach { AddTile(it) { onAdd(it) } } }
    }
    Hint("Quick practice has no limit. ${left(state.setsLeft)}.")
    val own = state.ownSets
    GroupHead("Made from my pages", if (own.isEmpty()) null else "${own.size}")
    if (own.isEmpty()) {
        PaceSays("Bring a page from your book. I turn it into a lesson, cards and a quiz.", Mood.HAPPY)
        WayList(listOf(Way(R.drawable.art_lesson, "See a sample chapter", "It shows what your pages turn into", onClick = onSample)))
        return@TabPage
    }
    var search by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(SetOrder.NEWEST) }
    var folder by rememberSaveable { mutableStateOf("") }
    // A folder without sets is gone.
    val open = folder.takeIf { it in state.folders }.orEmpty()
    if (own.size > 4) {
        OutlinedTextField(
            search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Search your sets") }, singleLine = true, shape = MaterialTheme.shapes.medium,
            trailingIcon = if (search.isEmpty()) null else ({ TextButton({ search = "" }) { Text("Clear") } }),
        )
        Chips(SetOrder.entries.map { it.label }, order.ordinal) { order = SetOrder.entries[it] }
    }
    if (state.folders.isNotEmpty()) {
        Chips(listOf("All") + state.folders, state.folders.indexOf(open) + 1, { if (it == 0) null else R.drawable.art_folder }) { folder = if (it == 0) "" else state.folders[it - 1] }
    }
    val shown = findSets(own, search, open, order, state.mastery)
    if (shown.isEmpty()) Hint("No set has \"${search.trim()}\" in it.")
    // The first one is open until the student picks another. Empty when all are closed.
    var unfolded by rememberSaveable { mutableStateOf<String?>(null) }
    val now = unfolded ?: shown.firstOrNull()?.set?.id
    shown.forEach { full ->
        val isOpen = full.set.id == now
        androidx.compose.runtime.key(full.set.id) { SetCard(full, state.progress.getValue(full.set.id), isOpen, { unfolded = if (isOpen) "" else full.set.id }) { onOpen(full, it) } }
    }
}

/** A set of the student's own pages. Closed it is one line, open it shows the same bars as a topic of the class. */
@Composable
private fun SetCard(full: FullSet, progress: SetProgress, open: Boolean, onUnfold: () -> Unit, onOpen: (TopicTab) -> Unit) {
    val sounds = LocalSounds.current
    Column(Modifier.fillMaxWidth().rise().card(18.dp).clip(RoundedCornerShape(18.dp))) {
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Close" else "Show the progress", role = Role.Button) { sounds.play(Sound.TAP, 0); onUnfold() }
                .semantics { stateDescription = if (open) "Open" else "Closed" }.padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Art(if (full.set.covered) R.drawable.art_done else subjectArt(full.set.title), 30.dp)
            Column(Modifier.weight(1f), Arrangement.spacedBy(7.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(full.set.title, style = if (open && full.set.title.length <= 14) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (full.set.folder.isNotEmpty()) Text("In ${full.set.folder}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (open) PercentRing(progress.percent) else Percent(progress.percent)
                }
                if (!open) PartBar(progress.part)
            }
            Arrow(open)
        }
        AnimatedVisibility(open, enter = expandVertically(tween(280)) + fadeIn(tween(280)), exit = shrinkVertically(tween(220)) + fadeOut(tween(140))) {
            Column {
                ProgressBars(progress.parts(), onOpen)
                if (full.cards.isNotEmpty()) LevelCounts(levelsOf(full.cards), Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 14.dp))
            }
        }
    }
}

@Composable
private fun RowScope.AddTile(way: AddWay, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Push(onClick, Modifier.weight(1f).semantics { contentDescription = way.title }, edge = colors.outlineVariant.darker(0.06f), line = colors.outlineVariant, radius = 14.dp, align = Alignment.CenterStart, sound = Sound.POP) {
        Row(Modifier.heightIn(min = 58.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Art(way.art, 28.dp)
            Text(way.short, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
    }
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

/** The notes, cards and questions of a set, where all of them can be changed. */
@Composable
fun SetScreen(full: FullSet, model: StudyViewModel, onCards: () -> Unit, onQuiz: () -> Unit, folders: List<String>, onBack: () -> Unit, onDeleted: () -> Unit) = SubPage(
    full.set.title, onBack,
    actions = { SetMenu(full, folders, model, onDeleted) },
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    if (full.cards.any { it.lastReview != null }) {
        Panel {
            PanelTitle("How well you know the cards")
            LevelBar(levelsOf(full.cards))
            Hint(levelsOf(full.cards).filterValues { it > 0 }.entries.joinToString { "${it.value} ${it.key.label.lowercase()}" })
        }
    }
    ArtTabs(listOf("Notes" to R.drawable.art_notes, "Cards" to R.drawable.art_cards, "Quiz" to R.drawable.art_quiz), tab) { tab = it }
    when (tab) {
        0 -> {
            if (full.notes.none { it.bullets.isNotEmpty() }) Hint("This set has no short notes.")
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
            if (full.usableQuestions.isEmpty()) Hint("This set has no questions.") else MainButton("Start quiz", shine = true, onClick = onQuiz, icon = R.drawable.ic_play)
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
            Column(Modifier.heightIn(max = 420.dp).scrolls(inset = (-12).dp, more = More.ARROW), Arrangement.spacedBy(10.dp)) {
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
        Column(Modifier.heightIn(max = 480.dp).scrolls(inset = (-12).dp, more = More.ARROW), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
    },
    confirmButton = { TextButton(enabled = valid, onClick = { onSave(); onClose() }) { Text("Save") } },
    dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
)

/** One line of a note with its important words marked. */
@Composable
fun Point(text: String, note: Note, full: FullSet, kind: Kind, number: Int, wait: Int, big: Boolean = false) {
    val places = remember(text, note.heading, full.cards) { KeyTerms.find(text, note.heading, full.cards.map { it.back }) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(if (big) 28.dp else 24.dp).background(kind.bright, CircleShape), Alignment.Center) {
            Text("$number", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
        }
        MarkedText(
            text,
            places,
            kind.bright.copy(alpha = if (big) 0.42f else 0.3f),
            Modifier.weight(1f),
            if (big) MaterialTheme.typography.bodyLarge.run { copy(fontSize = fontSize * 1.12f, lineHeight = lineHeight * 1.15f) } else MaterialTheme.typography.bodyLarge,
            wait,
        )
    }
}
