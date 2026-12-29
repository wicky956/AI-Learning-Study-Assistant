package app.learnstead.core

/** One topic of the AI Study Path as far as the order of learning needs it. */
data class PathStep(val id: String, val made: Boolean, /** From the start test. Null when it asked nothing about this topic. */ val known: Boolean?)

object StudyPath {
    const val MAX_TOPICS = 40

    /**
     * What to learn next. Topics the student got wrong in the start test come first and known ones last.
     * Inside each group the order of the course stays, because later topics build on earlier ones.
     */
    fun order(steps: List<PathStep>): List<PathStep> = steps.filterNot { it.made }.sortedBy {
        when (it.known) {
            false -> 0
            null -> 1
            true -> 2
        }
    }
}
