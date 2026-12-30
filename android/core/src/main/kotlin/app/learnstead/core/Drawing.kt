package app.learnstead.core

/** The shapes that the board can draw. The AI only picks one and writes its words. */
enum class Shape { COMPARE, PARTS, STEPS, CYCLE, TIMELINE, GRAPH, FORMULA, TREE }

/** How one thing changes with another in a [Shape.GRAPH]. */
enum class Curve { RISE, FALL, PEAK, DIP, LEVEL_OFF, FASTER, LINE }

/**
 * One drawing on the board.
 * [labels] are the two sides, the whole, the two axes, the formula or the group, depending on the [shape].
 * [details] belong to the [items] one by one. In a comparison they are the rows of the second side.
 */
data class Drawing(val shape: Shape, val title: String, val labels: List<String>, val items: List<String>, val details: List<String> = emptyList()) {
    val curve: Curve? get() = items.firstOrNull()?.let { name -> Curve.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } }

    /** The words that the drawing shows, in reading order, for screen readers. */
    val inWords: String
        get() = when (shape) {
            Shape.COMPARE -> "$title. ${labels[0]}: ${items.joinToString()}. ${labels[1]}: ${details.joinToString()}."
            Shape.STEPS -> "$title. In order: ${items.joinToString()}."
            Shape.CYCLE -> "$title. In a circle: ${items.joinToString()}, and then again."
            Shape.GRAPH -> "$title. Sideways: ${labels[0]}. Upwards: ${labels[1]}. The curve: ${
                when (curve!!) {
                    Curve.RISE -> "rises"
                    Curve.FALL -> "falls"
                    Curve.PEAK -> "rises to a highest point and falls again"
                    Curve.DIP -> "falls to a lowest point and rises again"
                    Curve.LEVEL_OFF -> "rises and then stays the same"
                    Curve.FASTER -> "rises more and more steeply"
                    Curve.LINE -> "rises in a straight line"
                }
            }.${details.firstOrNull()?.let { " $it." }.orEmpty()}"
            Shape.FORMULA -> "$title. ${labels[0]}. ${items.joinToString(". ")}."
            Shape.PARTS, Shape.TIMELINE, Shape.TREE -> (listOf(title) + labels).joinToString(". ") + ". " + items.zip(details).joinToString(". ") { (item, detail) -> "$item: $detail" } + "."
        }

    companion object {
        private const val LONGEST = 64

        /** Null when the board could not draw this. The server checks the same rules. */
        fun of(shape: String, title: String, labels: List<String>, items: List<String>, details: List<String>): Drawing? {
            val known = Shape.entries.firstOrNull { it.name.equals(shape, ignoreCase = true) } ?: return null
            val drawing = Drawing(known, title.trim(), labels, items, details)
            val all = labels + items + details
            if (all.any { it.isBlank() || it.length > LONGEST }) return null
            val paired = items.size == details.size
            val fits = when (known) {
                Shape.COMPARE -> labels.size == 2 && items.size in 2..4 && paired
                Shape.PARTS, Shape.TREE -> labels.size == 1 && items.size in 2..4 && paired
                Shape.STEPS, Shape.CYCLE -> items.size in 3..5
                Shape.TIMELINE -> items.size in 3..5 && paired
                Shape.GRAPH -> labels.size == 2 && items.size == 1 && drawing.curve != null && details.size <= 1
                Shape.FORMULA -> labels.size == 1 && items.size in 1..4
            }
            return drawing.takeIf { fits }
        }
    }
}

/** What a teacher says and draws about one page. */
data class Board(val say: String, val simpler: String, val drawing: Drawing?)
