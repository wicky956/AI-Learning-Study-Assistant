package app.learnstead.data

/** The sample chapters in assets/samples. Each one is written by hand, so trying the app costs nothing. */
object Samples {
    private const val GENERAL = "general"

    /** Every file and the words in a subject's name that it fits. The first match counts. */
    private val files = listOf(
        "biology" to listOf("bio", "botan", "zoolog", "medic", "nurs", "anatom", "physiolog"),
        // A subject with a word of another group in its name.
        GENERAL to listOf("physical ed"),
        "computer_science" to listOf("comput", "program", "coding", "software", "algorithm", "informat", "data s"),
        "chemistry" to listOf("chem", "pharma"),
        "maths" to listOf("math", "algebra", "calcul", "statist", "geometr", "trigono"),
        "physics" to listOf("physic", "mechanic"),
        "history" to listOf("histor"),
        "geography" to listOf("geogr", "geolog", "earth sci"),
        "economics" to listOf("econ", "commerc", "business"),
        "english" to listOf("english"),
    )

    val all: List<String> = files.map { it.first }.distinct()

    /** A subject without a sample of its own gets one about learning itself, never one of another subject. */
    fun fileFor(subject: String): String {
        val name = subject.lowercase().trim()
        if (name in listOf("cs", "ict", "it")) return "computer_science"
        return files.firstOrNull { (_, words) -> words.any { it in name } }?.first ?: GENERAL
    }
}
