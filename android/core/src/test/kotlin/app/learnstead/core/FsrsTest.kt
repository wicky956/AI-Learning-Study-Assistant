package app.learnstead.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class FsrsTest {
    /** Rows: case, rating, reviewed at, next due, state, stability, difficulty (from py-fsrs 6.3.4). */
    @Test
    fun matchesReferenceImplementation() = compare("/fsrs_reference.csv", 320)

    /** Reviews with Hard, after a card was learned. */
    @Test
    fun hardMatchesReferenceImplementation() = compare("/fsrs_hard_reference.csv", 120)

    @Test
    fun aNewHardCardComesBackTomorrow() {
        val now = Instant.ofEpochSecond(1_798_804_800)
        val card = Fsrs().review(CardMemory(now), Rating.HARD, now)
        assertEquals(CardPhase.REVIEW to now.plusSeconds(86_400), card.phase to card.due)
    }

    private fun compare(file: String, size: Int) {
        val rows = javaClass.getResource(file)!!.readText().trim().lines().map { it.split(",") }
        assertEquals(size, rows.size)
        val fsrs = Fsrs()
        rows.groupBy { it[0] }.forEach { (case, reviews) ->
            var card = CardMemory(due = Instant.ofEpochSecond(reviews.first()[2].toLong()))
            reviews.forEachIndexed { i, r ->
                card = fsrs.review(card, Rating.valueOf(r[1]), Instant.ofEpochSecond(r[2].toLong()))
                val where = "case $case, review $i"
                assertEquals(r[3].toLong(), card.due.epochSecond, where)
                assertEquals(r[4], card.phase.name, where)
                assertEquals(r[5].toDouble(), card.stability!!, 1e-9, where)
                assertEquals(r[6].toDouble(), card.difficulty!!, 1e-9, where)
            }
        }
    }
}
