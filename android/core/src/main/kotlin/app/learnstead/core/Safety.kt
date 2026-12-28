package app.learnstead.core

/** Finds messages in which students write about hurting themselves. The server checks again in more depth. */
object Safety {
    // Only first-person words, so that questions about history or medicine still reach the tutor.
    private val danger = Regex(
        """\b(kill(ing)?|hurt(ing)?|harm(ing)?|cut(ting)?) myself\b|\bend(ing)? (my life|it all)\b|\b(want|wanna|going) (to )?die\b""" +
            """|\bi('m| am| feel) suicidal\b|\bno reason to live\b|\bbetter off dead\b""",
        RegexOption.IGNORE_CASE,
    )

    fun mentionsDanger(text: String) = danger.containsMatchIn(text.replace('’', '\''))
}
