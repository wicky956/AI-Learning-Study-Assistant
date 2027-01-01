package app.learnstead.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import app.learnstead.R
import app.learnstead.data.PhotoPage

/**
 * Shows what the phone read in the photos, because nothing that comes later can be better than this text. Words that were put right and words
 * to look at are marked, and everything can be changed.
 */
@Composable
fun PageCheck(pages: List<PhotoPage>, enabled: Boolean, onChange: (Int, String) -> Unit) = Panel {
    val unsure = pages.sumOf { open(it).size }
    PanelHead(
        "Is this what your page says?",
        if (unsure == 0) "Read it once. A wrong word here would be wrong in your cards too." else "${count(unsure, "word")} to check. Tap the text to change it.",
        Kind.CARDS, R.drawable.art_text,
    )
    var shown by rememberSaveable { mutableIntStateOf((pages.firstOrNull { open(it).isNotEmpty() } ?: pages.first()).page.pageNumber) }
    pages.forEach { one ->
        val number = one.page.pageNumber
        if (pages.size > 1) {
            val left = open(one).size
            PickRow(null, "Page $number", hint = if (left == 0) "Looks right" else "${count(left, "word")} to check", chosen = shown == number, enabled = enabled) { shown = number }
        }
        if (shown != number) return@forEach
        val left = open(one)
        if (left.isNotEmpty()) Text("Look at: " + left.take(MOST_FIXES).joinToString(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        val marked = MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        val fixed = MaterialTheme.colorScheme.primary
        OutlinedTextField(
            one.page.text, { onChange(number, it) }, Modifier.fillMaxWidth(), enabled = enabled, minLines = 3, maxLines = 9, label = { Text(if (pages.size > 1) "Text of page $number" else "Text of your page") },
            shape = MaterialTheme.shapes.medium, visualTransformation = { mark(it.text, one, marked, fixed) },
        )
        val fixes = one.fixes.filter { it.now in one.page.text }
        if (fixes.isNotEmpty()) Hint("Put right by your phone: " + fixes.take(MOST_FIXES).joinToString { "${it.read} → ${it.now}" } + if (fixes.size > MOST_FIXES) " and ${fixes.size - MOST_FIXES} more" else "")
    }
}

/** The words that are still on the page as they were read. */
private fun open(one: PhotoPage) = one.unsure.filter { whole(it).containsMatchIn(one.page.text) }

private fun whole(word: String) = Regex("""(?<![\p{L}\d])${Regex.escape(word)}(?![\p{L}\d])""")

private fun mark(text: String, one: PhotoPage, marked: Pair<Color, Color>, fixed: Color) = TransformedText(
    buildAnnotatedString {
        append(text)
        for (fix in one.fixes) for (at in whole(fix.now).findAll(text)) addStyle(SpanStyle(color = fixed, fontWeight = FontWeight.SemiBold), at.range.first, at.range.last + 1)
        for (word in one.unsure) for (at in whole(word).findAll(text)) addStyle(SpanStyle(background = marked.first, color = marked.second, fontWeight = FontWeight.SemiBold), at.range.first, at.range.last + 1)
    },
    OffsetMapping.Identity,
)

private const val MOST_FIXES = 6
