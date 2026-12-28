package app.learnstead.core

/** The course the student is on. It sets the words and the depth of new material. */
enum class StudyLevel { SCHOOL, COLLEGE, UNIVERSITY, MASTERS }

/** How well the student knows one subject. The app keeps it up to date from the answers. */
enum class Skill {
    BEGINNER, INTERMEDIATE, ADVANCED;

    val up get() = entries[(ordinal + 1).coerceAtMost(entries.lastIndex)]
    val down get() = entries[(ordinal - 1).coerceAtLeast(0)]
}

enum class StudyAim { PASS, TOP_GRADE }

/** What new sets, practice exams and the tutor adjust to. */
data class Learner(val level: StudyLevel, val skill: Skill, val aim: StudyAim)

/**
 * Follows the skill in one subject. Only the first answer to a question counts, because a repeated
 * question shows memory of that question and not skill.
 */
data class SkillCheck(val skill: Skill, val answers: Int = 0, val right: Int = 0, val checked: Boolean = false) {
    fun add(answers: Int, right: Int) = copy(answers = this.answers + answers, right = this.right + right)

    /** The first check comes early and corrects what the student said about themselves. Later ones need more answers. */
    fun evaluate(): SkillCheck {
        if (answers < if (checked) LATER_ANSWERS else FIRST_ANSWERS) return this
        val share = right.toDouble() / answers
        return SkillCheck(if (share >= UP_FROM) skill.up else if (share < DOWN_BELOW) skill.down else skill, checked = true)
    }

    companion object {
        const val FIRST_ANSWERS = 8
        const val LATER_ANSWERS = 20
        const val UP_FROM = 0.85
        const val DOWN_BELOW = 0.5
    }
}
