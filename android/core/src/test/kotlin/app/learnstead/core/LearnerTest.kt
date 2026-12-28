package app.learnstead.core

import kotlin.test.Test
import kotlin.test.assertEquals

class LearnerTest {
    private val start = SkillCheck(Skill.INTERMEDIATE)

    @Test
    fun waitsForEnoughAnswers() = assertEquals(start.add(7, 7), start.add(7, 7).evaluate())

    @Test
    fun theFirstQuizCorrectsWhatTheStudentSaid() {
        assertEquals(SkillCheck(Skill.ADVANCED, checked = true), start.add(10, 9).evaluate())
        assertEquals(SkillCheck(Skill.INTERMEDIATE, checked = true), start.add(10, 6).evaluate())
        assertEquals(SkillCheck(Skill.BEGINNER, checked = true), start.add(10, 4).evaluate())
    }

    @Test
    fun laterChecksNeedMoreAnswers() {
        val checked = start.copy(checked = true)
        assertEquals(checked.add(19, 19), checked.add(19, 19).evaluate())
        assertEquals(Skill.ADVANCED, checked.add(20, 17).evaluate().skill)
    }

    @Test
    fun staysWithinTheLowestAndTheHighestSkill() {
        assertEquals(Skill.ADVANCED, SkillCheck(Skill.ADVANCED).add(10, 10).evaluate().skill)
        assertEquals(Skill.BEGINNER, SkillCheck(Skill.BEGINNER).add(10, 0).evaluate().skill)
    }
}
