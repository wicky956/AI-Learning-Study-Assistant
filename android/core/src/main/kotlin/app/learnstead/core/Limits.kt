package app.learnstead.core

/** What costs money each time. The server counts too, and its answer is final. */
enum class Use(val free: Int, val pro: Int) {
    SETS(free = 3, pro = 20),
    REPLIES(free = 10, pro = 200),

    /** The free practice exam is a single sample. The Pro ones come back each month. */
    EXAMS(free = 1, pro = 20),
    ;

    fun limit(isPro: Boolean) = if (isPro) pro else free
}

/** Replies that a rewarded ad adds, once a day. */
const val BONUS_REPLIES = 5
