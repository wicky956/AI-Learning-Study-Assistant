package app.learnstead.core

/** The course the student is on. It sets the words and the depth of new material. */
enum class StudyLevel { SCHOOL, COLLEGE, UNIVERSITY, MASTERS }

/** What the student is in. It decides what to teach. The app is for people from 13, so classes start at 8. */
enum class Stage(val level: StudyLevel) {
    CLASS_8(StudyLevel.SCHOOL),
    CLASS_9(StudyLevel.SCHOOL),
    CLASS_10(StudyLevel.SCHOOL),
    CLASS_11(StudyLevel.COLLEGE),
    CLASS_12(StudyLevel.COLLEGE),
    COLLEGE(StudyLevel.COLLEGE),
    UNIVERSITY(StudyLevel.UNIVERSITY),
    MASTERS(StudyLevel.MASTERS),

    // Not in school: the reason takes the place of the class.
    WORK(StudyLevel.COLLEGE),
    EXAM(StudyLevel.COLLEGE),
    MYSELF(StudyLevel.COLLEGE),
    ;

    val inSchool get() = this < WORK

    companion object {
        /** For subjects from before 0.17.0, which only have a level. */
        fun of(level: StudyLevel) = when (level) {
            StudyLevel.SCHOOL -> CLASS_9
            StudyLevel.COLLEGE -> COLLEGE
            StudyLevel.UNIVERSITY -> UNIVERSITY
            StudyLevel.MASTERS -> MASTERS
        }
    }
}

/** How Pace explains, in words and in looks. There are only these three, so everyone of one age sees the same. */
enum class TeachStyle {
    YOUNG, STUDENT, ADULT;

    companion object {
        /** The age decides, and someone who learns outside of school is taught as an adult. */
        fun of(age: Int, stage: Stage?) = when {
            age < 16 -> YOUNG
            age >= 25 || stage?.inSchool == false -> ADULT
            else -> STUDENT
        }
    }
}

/** How well the student knows one subject. The app keeps it up to date from the answers. */
enum class Skill {
    BEGINNER, INTERMEDIATE, ADVANCED;

    val up get() = entries[(ordinal + 1).coerceAtMost(entries.lastIndex)]
    val down get() = entries[(ordinal - 1).coerceAtLeast(0)]
}

enum class StudyAim { PASS, TOP_GRADE }

/** What new sets, practice exams and the tutor adjust to. */
data class Learner(val level: StudyLevel, val skill: Skill, val aim: StudyAim, val stage: Stage? = null, val style: TeachStyle? = null)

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
