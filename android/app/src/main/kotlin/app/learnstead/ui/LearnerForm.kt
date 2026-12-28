package app.learnstead.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.unit.dp
import app.learnstead.core.Learner
import app.learnstead.core.Skill
import app.learnstead.core.StudyAim
import app.learnstead.core.StudyLevel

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

private val StudyAim.label
    get() = when (this) {
        StudyAim.PASS -> "Pass the exam"
        StudyAim.TOP_GRADE -> "Get a top grade"
    }

val FirstLearner = Learner(StudyLevel.COLLEGE, Skill.INTERMEDIATE, StudyAim.PASS)

val LearnerSaver = listSaver<Learner, String>(
    save = { listOf(it.level.name, it.skill.name, it.aim.name) },
    restore = { Learner(StudyLevel.valueOf(it[0]), Skill.valueOf(it[1]), StudyAim.valueOf(it[2])) },
)

/** The three choices that new material is written for. */
@Composable
fun LearnerForm(learner: Learner, skillHint: String, onChange: (Learner) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    LevelChoice(learner, onChange)
    SkillChoice(learner, onChange)
    Hint(skillHint)
    AimChoice(learner, onChange)
}

@Composable
fun LevelChoice(learner: Learner, onChange: (Learner) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    PanelTitle("Study level")
    Choices(StudyLevel.entries, learner.level, { it.label }) { onChange(learner.copy(level = it)) }
}

@Composable
fun SkillChoice(learner: Learner, onChange: (Learner) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    PanelTitle("Your skill in this subject")
    Choices(Skill.entries, learner.skill, { it.label }) { onChange(learner.copy(skill = it)) }
}

@Composable
fun AimChoice(learner: Learner, onChange: (Learner) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    PanelTitle("Your aim")
    Choices(StudyAim.entries, learner.aim, { it.label }) { onChange(learner.copy(aim = it)) }
}

@Composable
private fun <T> Choices(all: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(label(it)) }) }
    }
