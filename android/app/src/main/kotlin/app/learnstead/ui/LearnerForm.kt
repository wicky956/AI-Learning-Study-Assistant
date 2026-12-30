package app.learnstead.ui

import app.learnstead.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import app.learnstead.core.Learner
import app.learnstead.core.Skill
import app.learnstead.core.StudyAim
import app.learnstead.core.Stage
import app.learnstead.core.StudyLevel
import app.learnstead.core.TeachStyle

val StudyLevel.label
    get() = when (this) {
        StudyLevel.SCHOOL -> "School"
        StudyLevel.COLLEGE -> "College"
        StudyLevel.UNIVERSITY -> "University"
        StudyLevel.MASTERS -> "Master's or higher"
    }

val Skill.label
    get() = when (this) {
        Skill.BEGINNER -> "Beginner"
        Skill.INTERMEDIATE -> "Intermediate"
        Skill.ADVANCED -> "Advanced"
    }

val StudyAim.label
    get() = when (this) {
        StudyAim.PASS -> "Pass the exam"
        StudyAim.TOP_GRADE -> "Get a top grade"
    }

val Stage.label
    get() = when (this) {
        Stage.CLASS_8 -> "Class 8"
        Stage.CLASS_9 -> "Class 9"
        Stage.CLASS_10 -> "Class 10"
        Stage.CLASS_11 -> "Class 11"
        Stage.CLASS_12 -> "Class 12"
        Stage.COLLEGE -> "College"
        Stage.UNIVERSITY -> "University"
        Stage.MASTERS -> "Master's or higher"
        Stage.WORK -> "For my work"
        Stage.EXAM -> "For an exam"
        Stage.MYSELF -> "For myself"
    }

val TeachStyle.label
    get() = when (this) {
        TeachStyle.YOUNG -> "School"
        TeachStyle.STUDENT -> "Student"
        TeachStyle.ADULT -> "Adult"
    }

val TeachStyle.hint
    get() = when (this) {
        TeachStyle.YOUNG -> "Easy words, short steps and examples from everyday life"
        TeachStyle.STUDENT -> "The words of the subject, with a little more depth"
        TeachStyle.ADULT -> "Straight to the point, with examples from work and life"
    }

val Skill.art
    get() = when (this) {
        Skill.BEGINNER -> R.drawable.art_seed
        Skill.INTERMEDIATE -> R.drawable.art_bars
        Skill.ADVANCED -> R.drawable.art_rocket
    }

val Skill.hint
    get() = when (this) {
        Skill.BEGINNER -> "It is new to me."
        Skill.INTERMEDIATE -> "I know the basics."
        Skill.ADVANCED -> "I want the hard questions."
    }

val StudyAim.art
    get() = if (this == StudyAim.PASS) R.drawable.art_done else R.drawable.art_medal

val StudyAim.hint
    get() = if (this == StudyAim.PASS) "The topics that matter most." else "Everything, and harder questions."

/** The three choices that new material is written for. */
@Composable
fun LearnerForm(learner: Learner, skillHint: String, onChange: (Learner) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    PanelTitle("I am in")
    Choices(Stage.entries, learner.stage ?: Stage.of(learner.level), { it.label }) { onChange(learner.copy(stage = it, level = it.level)) }
    PanelTitle("Your skill in this subject")
    Choices(Skill.entries, learner.skill, { it.label }) { onChange(learner.copy(skill = it)) }
    Hint(skillHint)
    PanelTitle("Your aim")
    Choices(StudyAim.entries, learner.aim, { it.label }) { onChange(learner.copy(aim = it)) }
}

@Composable
fun <T> Choices(all: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(label(it)) }) }
    }
