package app.exampace.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun SubjectsScreen(state: StudyState, model: StudyViewModel, onUpgrade: (UpgradeReason) -> Unit, onBack: () -> Unit) =
    SubPage("Subjects", onBack) {
        var delete by rememberSaveable { mutableStateOf<String?>(null) }
        var adding by rememberSaveable { mutableStateOf(false) }
        val subjects = state.data.subjects

        subjects.forEach { subject ->
            Panel {
                val open = subject.id == state.subject.id
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp)
                            .selectable(open, role = Role.RadioButton) { model.selectSubject(subject.id); onBack() },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(open, onClick = null)
                        Column {
                            Text(subject.name, fontWeight = FontWeight.SemiBold)
                            val sets = count(state.data.setsOf(subject.id).size, "set")
                            Hint(subject.examDate?.let { "Exam on ${it.pretty()}, $sets" } ?: sets)
                        }
                    }
                    if (subjects.size > 1) {
                        TextButton({ delete = subject.id }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }

        if (!adding) {
            MainButton("Add a subject") { if (state.isPro) adding = true else onUpgrade(UpgradeReason.SUBJECT) }
        } else {
            NewSubject(state) { name, date ->
                model.addSubject(name, date, state.subject.dailyMinutes)
                onBack()
            }
        }

        subjects.firstOrNull { it.id == delete }?.let { subject ->
            ConfirmDialog(
                "Delete ${subject.name}?",
                "Its study sets, practice exams and chat will be removed from this phone.",
                "Delete",
                { model.deleteSubject(subject.id) },
            ) { delete = null }
        }
    }

@Composable
private fun NewSubject(state: StudyState, onAdd: (String, LocalDate?) -> Unit) = Panel {
    var name by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var pick by rememberSaveable { mutableStateOf(false) }
    PanelTitle("New subject")
    OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Subject name") }, singleLine = true)
    SecondButton(date?.let { "Exam on ${it.pretty()}" } ?: "Choose exam date") { pick = true }
    MainButton("Save subject", enabled = name.isNotBlank()) { onAdd(name, date) }
    if (pick) ExamDateDialog(date, state.today, { date = it }) { pick = false }
}
