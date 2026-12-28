package app.learnstead.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class DayPhase { LEARN, REVIEW, EXAM }

data class PlanDay(val date: LocalDate, val phase: DayPhase, val topicIds: List<String>, val minutes: Int)

data class StudyPlan(
    val days: List<PlanDay>,
    /** Above zero when the topics left do not fit. The app must ask before using more time. */
    val extraMinutesNeededPerDay: Int,
)

/**
 * Builds the plan again from what is still not covered. Because of that, work from a missed
 * day spreads over the days that are left, without a separate repair step.
 */
object Planner {
    private const val OPEN_ENDED_DAYS = 14
    private const val REVIEW_TOPICS_PER_DAY = 2

    fun plan(goal: StudyGoal, topics: List<Topic>, today: LocalDate): StudyPlan {
        val open = topics.filterNot { it.covered }
        val exam = goal.examDate
        if (exam != null && !exam.isAfter(today)) {
            val days = if (exam == today) listOf(PlanDay(exam, DayPhase.EXAM, emptyList(), 0)) else emptyList()
            return StudyPlan(days, 0)
        }
        val end = exam ?: today.plusDays(OPEN_ENDED_DAYS.toLong())
        val studyDays = ChronoUnit.DAYS.between(today, end).toInt()
        val learnDays = if (exam == null) studyDays else learnDaysLeft(goal.startedOn, today, exam, studyDays)

        val total = open.sumOf { it.studyMinutes }
        val capacity = learnDays * goal.dailyMinutes
        val extra = when {
            total <= capacity -> 0
            learnDays == 0 -> ceil(total.toDouble() / studyDays).toInt()
            else -> ceil((total - capacity).toDouble() / learnDays).toInt()
        }

        val days = (0 until studyDays).map { i ->
            val date = today.plusDays(i.toLong())
            if (i < learnDays) {
                PlanDay(date, DayPhase.LEARN, topicsFor(i, learnDays, open, total), goal.dailyMinutes)
            } else {
                PlanDay(date, DayPhase.REVIEW, emptyList(), goal.dailyMinutes)
            }
        }
        return StudyPlan(if (exam == null) days else days + PlanDay(exam, DayPhase.EXAM, emptyList(), 0), extra)
    }

    /**
     * The personal plan: weak topics come first and get more time, and review days name the
     * topics that need it most. [mastery] goes from 0 to 1 for each topic id.
     */
    fun personalPlan(goal: StudyGoal, topics: List<Topic>, mastery: Map<String, Double>, today: LocalDate): StudyPlan {
        fun known(topic: Topic) = mastery[topic.id] ?: 0.0
        val weakestFirst = topics.sortedBy(::known)
        val weighted = weakestFirst.map { it.copy(studyMinutes = (it.studyMinutes * (1.5 - known(it))).roundToInt()) }
        val plan = plan(goal, weighted, today)
        val toReview = weakestFirst.filter { known(it) < StudyRules.MASTERED }.map { it.id }
        if (toReview.isEmpty()) return plan
        var next = 0
        val days = plan.days.map { day ->
            if (day.phase == DayPhase.EXAM || day.topicIds.isNotEmpty()) return@map day
            val picked = List(minOf(REVIEW_TOPICS_PER_DAY, toReview.size)) { toReview[next++ % toReview.size] }
            day.copy(topicIds = picked)
        }
        return plan.copy(days = days)
    }

    /** The last 20% of the whole period, counted from the day the goal was set, is for review. */
    private fun learnDaysLeft(start: LocalDate, today: LocalDate, exam: LocalDate, studyDays: Int): Int {
        val whole = ChronoUnit.DAYS.between(minOf(start, today), exam).toInt()
        val review = if (whole <= 1) 0 else ceil(whole * 0.2).toInt()
        return (studyDays - review).coerceAtLeast(0)
    }

    /** Topics are laid end to end over the learning days, so each day gets an equal share. */
    private fun topicsFor(day: Int, learnDays: Int, topics: List<Topic>, total: Int): List<String> {
        if (total == 0) return emptyList()
        // Whole numbers scaled by learnDays avoid rounding gaps between days.
        val from = day.toLong() * total
        val to = (day + 1L) * total
        var start = 0L
        return topics.filter { topic ->
            val end = start + topic.studyMinutes.toLong() * learnDays
            val overlaps = start < to && end > from
            start = end
            overlaps
        }.map { it.id }
    }
}
