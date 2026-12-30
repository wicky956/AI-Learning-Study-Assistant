package app.learnstead.core

/** What costs money each time. The server counts too, and its answer is final. */
enum class Use(val free: Int, val pro: Int) {
    SETS(free = 3, pro = 20),
    REPLIES(free = 10, pro = 200),

    /** The free practice exam is a single sample. The Pro ones come back each month. */
    EXAMS(free = 1, pro = 20),

    // The AI Study Path. The free ones come once, and the free lesson is also one of the free sets.
    /** The second free list is for the topics of the student's own book. */
    PATHS(free = 2, pro = 10),
    START_TESTS(free = 0, pro = 10),
    TOPICS(free = 1, pro = 30),
    EXTRAS(free = 0, pro = 30),

    SOLVES(free = 3, pro = 100),

    /** Written tests and the student's own papers together. */
    PAPERS(free = 2, pro = 40),

    /** The free one comes once. */
    PODCASTS(free = 1, pro = 20),

    /** The set made from a recording also counts as one of [SETS]. The free one comes once. */
    LECTURES(free = 1, pro = 20),
    ;

    fun limit(isPro: Boolean) = if (isPro) pro else free
}

/** Replies that a rewarded ad adds, once a day. */
const val BONUS_REPLIES = 5

/** The longest recording of a lecture, in minutes. */
const val FREE_LECTURE_MINUTES = 10
const val PRO_LECTURE_MINUTES = 90
