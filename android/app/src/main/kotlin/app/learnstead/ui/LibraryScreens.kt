package app.learnstead.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.learnstead.data.FullSet
import app.learnstead.data.Question
import app.learnstead.sound.Sound
import kotlin.math.roundToInt

@Composable
fun LibraryScreen(state: StudyState, onOpen: (String) -> Unit, onAdd: () -> Unit, onPath: () -> Unit) = TabPage("Library") {
    if (state.sets.isEmpty()) Hint("Your study sets will be here.")
    state.sets.forEachIndexed { i, full ->
        val kind = Kind.entries[i % Kind.entries.size]
        val source = remember { MutableInteractionSource() }
        Card(
            onClick = { onOpen(full.set.id) },
            modifier = Modifier.fillMaxWidth().rise().press(source),
            interactionSource = source,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        ) {
            Row(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Ring((state.mastery.getValue(full.set.id) * 100).roundToInt(), kind.bright, 58.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    PanelTitle(full.set.title)
                    Hint("${count(full.cards.size, "card")}, ${count(full.usableQuestions.size, "question")}" + (if (full.set.covered) ". Covered." else "") + if (full.set.aiWritten) " Written by AI." else "")
                }
            }
        }
    }
    MainButton("Add material", onClick = onAdd)
    SecondButton("AI Study Path", onClick = onPath)
}

@Composable
fun SetScreen(full: FullSet, isNew: Boolean, model: StudyViewModel, onLearn: () -> Unit, onLesson: () -> Unit, onQuiz: () -> Unit, onBack: () -> Unit) = SubPage(full.set.title, onBack) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var delete by rememberSaveable { mutableStateOf(false) }
    if (isNew) {
        Celebration(confetti = true) {
            Pace(Mood.CHEER, 104.dp)
            Text("Your study set is ready", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Applause(Sound.READY)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Amount(full.notes.size, "Notes", Kind.TUTOR, 0)
        Amount(full.cards.size, "Cards", Kind.CARDS, 1)
        Amount(full.usableQuestions.size, "Questions", Kind.QUIZ, 2)
    }
    if (tab == 0 && full.notes.any { it.bullets.isNotEmpty() }) TipCard(Tip.NEW_SET)
    if (full.set.aiWritten) SecondButton("Read the lesson", onClick = onLesson)
    PrimaryTabRow(tab) {
        listOf("Notes", "Cards", "Quiz").forEachIndexed { i, name -> Tab(tab == i, { tab = i }, text = { Text(name) }) }
    }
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
            if (full.cards.isEmpty()) Hint("This set has no cards.")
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
            if (full.usableQuestions.isEmpty()) Hint("This set has no questions.") else MainButton("Start quiz", onClick = onQuiz)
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
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("I have covered this topic", fontWeight = FontWeight.SemiBold)
            Hint("A finished quiz also marks it.")
        }
        Switch(full.set.covered, { model.setCovered(full.set.id, it) })
    }
    TextButton({ delete = true }) { Text("Delete this set", color = MaterialTheme.colorScheme.error) }
    if (delete) {
        ConfirmDialog("Delete this set?", "Its notes, cards and questions will be removed from this phone.", "Delete", {
            onBack()
            model.deleteSet(full.set.id)
        }) { delete = false }
    }
}

/** How much of one thing the set has. */
@Composable
private fun RowScope.Amount(n: Int, name: String, kind: Kind, position: Int) {
    val shown by grow(n.toFloat(), wait = 200 + position * 120)
    Column(
        Modifier.weight(1f).pop(position * 90).background(kind.wash, RoundedCornerShape(20.dp)).padding(vertical = 12.dp)
            .clearAndSetSemantics { contentDescription = "$n $name" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("${shown.roundToInt()}", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = kind.text)
        Text(name, style = MaterialTheme.typography.labelMedium)
    }
}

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
