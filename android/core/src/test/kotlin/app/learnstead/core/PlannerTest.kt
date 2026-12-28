package app.learnstead.core

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PlannerTest {
    private val start = LocalDate.of(2026, 12, 28)
    private fun goal(exam: LocalDate?, minutes: Int = 25) = StudyGoal("Biology", exam, minutes, start)
    private fun topics(n: Int, covered: Int = 0) = (1..n).map { Topic("t$it", "Topic $it", it <= covered) }

    @Test
    fun examIsMarkedOnTheExamDate() {
        val exam = LocalDate.of(2027, 1, 7)
        val plan = Planner.plan(goal(exam), topics(4), start)
        assertEquals(exam, plan.days.single { it.phase == DayPhase.EXAM }.date)
        assertEquals(start, plan.days.first().date)
        assertEquals(2, plan.days.count { it.phase == DayPhase.REVIEW })
        assertEquals(8, plan.days.count { it.phase == DayPhase.LEARN })
        assertEquals(0, plan.extraMinutesNeededPerDay)
    }

    @Test
    fun farExamIsPlannedToTheEnd() {
        val exam = LocalDate.of(2027, 4, 28)
        val plan = Planner.plan(goal(exam), topics(10), start)
        assertEquals(exam, plan.days.last().date)
        assertEquals(122, plan.days.size)
        assertEquals(25, plan.days.count { it.phase == DayPhase.REVIEW })
    }

    @Test
    fun everyOpenTopicIsPlannedAndSpreadEvenly() {
        val plan = Planner.plan(goal(LocalDate.of(2027, 1, 7)), topics(8), start)
        val learn = plan.days.filter { it.phase == DayPhase.LEARN }
        assertEquals((1..8).map { listOf("t$it") }, learn.map { it.topicIds })
        val three = Planner.plan(goal(LocalDate.of(2027, 1, 7)), topics(3), start)
        assertEquals(setOf("t1", "t2", "t3"), three.days.flatMap { it.topicIds }.toSet())
        assertTrue(three.days.filter { it.phase == DayPhase.LEARN }.all { it.topicIds.isNotEmpty() })
    }

    @Test
    fun missedDaysSpreadOverTheRemainingDays() {
        val exam = LocalDate.of(2027, 1, 7)
        // Three days pass and nothing was covered: 8 topics now share 5 learning days.
        val plan = Planner.plan(goal(exam), topics(8), start.plusDays(3))
        assertEquals(5, plan.days.count { it.phase == DayPhase.LEARN })
        assertEquals(2, plan.days.count { it.phase == DayPhase.REVIEW })
        assertEquals((1..8).map { "t$it" }.toSet(), plan.days.flatMap { it.topicIds }.toSet())
        // The daily limit stays, and the shortfall is reported so that the app can ask.
        assertTrue(plan.days.all { it.minutes <= 25 })
        assertEquals(15, plan.extraMinutesNeededPerDay)
    }

    @Test
    fun coveredTopicsLeaveThePlan() {
        val plan = Planner.plan(goal(LocalDate.of(2027, 1, 7)), topics(4, covered = 3), start)
        assertEquals(setOf("t4"), plan.days.flatMap { it.topicIds }.toSet())
    }

    @Test
    fun edgeDates() {
        assertEquals(DayPhase.EXAM, Planner.plan(goal(start), topics(2), start).days.single().phase)
        assertTrue(Planner.plan(goal(start.minusDays(1)), topics(2), start).days.isEmpty())
        val tomorrow = Planner.plan(goal(start.plusDays(1)), topics(1), start)
        assertEquals(listOf(DayPhase.LEARN, DayPhase.EXAM), tomorrow.days.map { it.phase })
        val open = Planner.plan(goal(null), topics(2), start)
        assertEquals(14, open.days.size)
        assertTrue(open.days.all { it.phase == DayPhase.LEARN })
    }
}
