package app.learnstead.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.learnstead.R
import app.learnstead.data.StudyException

// Messages about what went wrong. They have a fixed place below the title of the page, so nobody has to scroll to find them.

/** One failure. Two with the same words are still two, so a message that was closed comes back when it fails again. */
class Problem(val text: String)

fun StudyException.problem() = Problem(message.orEmpty())

enum class Tone { WRONG, CAREFUL, INFO }

private class Notice(val text: String, val tone: Tone)

/** What the page has to say right now. */
class Notices {
    private val all = mutableStateListOf<Notice>()

    /** The worst one first, and of those the newest. */
    private val now get() = all.minByOrNull { it.tone }?.tone?.let { worst -> all.last { it.tone == worst } }

    /** Anywhere on a page, also far below: shows [text] at the fixed place as long as this is part of the page. */
    @Composable
    fun Tell(key: Any, text: String, tone: Tone) = DisposableEffect(key, tone) {
        val one = Notice(text, tone)
        all += one
        onDispose { all -= one }
    }

    @Composable
    fun Place(modifier: Modifier = Modifier) {
        val now = now
        var last by remember { mutableStateOf(now) }
        if (now != null) last = now
        AnimatedVisibility(now != null, modifier, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            last?.let { shown -> NoticeCard(shown.text, shown.tone, Modifier.padding(vertical = 8.dp)) { all -= shown } }
        }
    }
}

/** Null where a message is always in sight anyway, as in a dialog. */
val LocalNotices = staticCompositionLocalOf<Notices?> { null }

/** The fixed place for messages, and below it the [content] that scrolls. */
@Composable
fun WithNotices(modifier: Modifier = Modifier, side: androidx.compose.ui.unit.Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    val notices = remember { Notices() }
    notices.Place(Modifier.widthIn(max = 600.dp).padding(horizontal = side))
    CompositionLocalProvider(LocalNotices provides notices) { content() }
}

@Composable
fun ErrorText(problem: Problem) = Tell(problem, problem.text, Tone.WRONG)

@Composable
fun ErrorText(text: String, tone: Tone = Tone.WRONG) = Tell(text, text, tone)

@Composable
private fun Tell(key: Any, text: String, tone: Tone) {
    val notices = LocalNotices.current
    if (notices == null) NoticeCard(text, tone, onClose = null) else notices.Tell(key, text, tone)
}

@Composable
private fun NoticeCard(text: String, tone: Tone, modifier: Modifier = Modifier, onClose: (() -> Unit)?) {
    val dark = isDark()
    val back = when (tone) {
        Tone.WRONG -> if (dark) Color(0xFF3A1B18) else Color(0xFFFFE9E5)
        Tone.CAREFUL -> if (dark) Color(0xFF352809) else Color(0xFFFFF1CF)
        Tone.INFO -> if (dark) Color(0xFF15302A) else Color(0xFFDDF0E6)
    }
    val ink = when (tone) {
        Tone.WRONG -> if (dark) Color(0xFFFFDAD4) else Color(0xFF6B1710)
        Tone.CAREFUL -> if (dark) Color(0xFFFFE6A8) else Color(0xFF553A00)
        Tone.INFO -> if (dark) Color(0xFFCDEBDD) else Color(0xFF123F30)
    }
    val mark = when (tone) {
        Tone.WRONG -> if (dark) Color(0xFFFF8A7A) else Color(0xFFC6362B)
        Tone.CAREFUL -> if (dark) Color(0xFFFFC53D) else Color(0xFF9A6700)
        Tone.INFO -> if (dark) Color(0xFF8CC9B2) else Color(0xFF2E7D63)
    }
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.fillMaxWidth().background(back, shape).border(1.5.dp, mark.copy(alpha = 0.55f), shape).padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp).background(mark, CircleShape).clearAndSetSemantics { }, Alignment.Center) {
            Text(if (tone == Tone.INFO) "i" else "!", color = if (dark) back else Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        // Even very large letters leave room for the page.
        Text(
            text, Modifier.weight(1f).heightIn(max = 150.dp).scrolls(inset = (-8).dp, top = 0.dp).padding(vertical = 4.dp).semantics { liveRegion = if (tone == Tone.WRONG) LiveRegionMode.Assertive else LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = ink,
        )
        if (onClose != null) IconButton(onClose) { Icon(painterResource(R.drawable.ic_close), "Close this message", Modifier.size(20.dp), tint = ink) } else Spacer(Modifier.width(8.dp))
    }
}
