package app.learnstead.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.learnstead.R
import app.learnstead.core.FREE_SUBJECTS

@Composable
fun SubjectsScreen(state: StudyState, model: StudyViewModel, onAdd: () -> Unit, onUpgrade: (UpgradeReason) -> Unit, onRecord: (String) -> Unit, onBack: () -> Unit) =
    SubPage("Subjects", onBack) {
        var delete by rememberSaveable { mutableStateOf<String?>(null) }
        val subjects = state.data.subjects

        subjects.forEach { subject ->
            Panel {
                val open = subject.id == state.subject.id
                val sets = count(state.data.setsOf(subject.id).size, "set")
                PickRow(subjectArt(subject.name), subject.name, hint = subject.examDate?.let { "Exam on ${it.pretty()}, $sets" } ?: sets, chosen = open) { model.selectSubject(subject.id); onBack() }
                val record = state.data.recordOf(subject)
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    TextButton({ onRecord(subject.id) }) { Text(record.rating?.let { "Rating: ${it.label}" + record.tier?.let { t -> ", ${t.label}" }.orEmpty() } ?: "Rating and badges") }
                    if (subjects.size > if (state.isPro) 1 else FREE_SUBJECTS) TextButton({ delete = subject.id }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        }

        val full = !state.isPro && subjects.size >= FREE_SUBJECTS
        if (newSubjects(state).isNotEmpty()) MainButton("Add a subject", icon = R.drawable.ic_add) { if (full) onUpgrade(UpgradeReason.SUBJECT) else onAdd() }
        if (!state.isPro) Hint(if (full) "Your $FREE_SUBJECTS free subjects stay the same. Pro opens all ${SUBJECTS.size}." else "The free version has $FREE_SUBJECTS subjects. Choose well, because you can't swap them later.")

        subjects.firstOrNull { it.id == delete }?.let { subject ->
            ConfirmDialog(
                "Delete ${subject.name}?",
                "Its study sets, practice exams, badges and chat will be removed from this phone.",
                "Delete",
                { model.deleteSubject(subject.id) },
            ) { delete = null }
        }
    }

