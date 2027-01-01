package app.learnstead.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val WIDE = 5.dp
private val SHORTEST = 36.dp

/** A page that scrolls up and down, with a bar at its right edge that shows how much there is and where the student is. */
@Composable
fun Modifier.scrolls(
    state: ScrollState = rememberScrollState(),
    /** From the right edge of the content. Less than zero stands in the margin next to it. */
    inset: Dp = 4.dp,
    top: Dp = 4.dp,
    onBoard: Boolean = false,
): Modifier {
    val ink = barColor(onBoard)
    return drawWithContent {
        drawContent()
        // Before the first layout the end is not known yet.
        if (state.maxValue in 1..<Int.MAX_VALUE) bar(ink, size.height / (size.height + state.maxValue), state.value.toFloat() / state.maxValue, inset, top)
    }.verticalScroll(state)
}

/** The same bar for a long list. Its rows differ in height, so the place is close and not exact. */
@Composable
fun Modifier.listBar(state: LazyListState, inset: Dp = (-9).dp): Modifier {
    val ink = barColor(false)
    return drawWithContent {
        drawContent()
        val shown = state.layoutInfo.visibleItemsInfo
        val all = state.layoutInfo.totalItemsCount
        if (shown.isEmpty() || !state.canScrollForward && !state.canScrollBackward) return@drawWithContent
        val first = shown.first()
        val rows = (size.height / shown.map { it.size }.average().toFloat().coerceAtLeast(1f)).coerceAtMost(all - 0.1f)
        val at = first.index + (state.layoutInfo.viewportStartOffset - first.offset).coerceAtLeast(0) / first.size.coerceAtLeast(1).toFloat()
        bar(ink, rows / all, if (!state.canScrollForward) 1f else (at / (all - rows)).coerceIn(0f, 1f), inset, 4.dp)
    }
}

@Composable
private fun barColor(onBoard: Boolean) = if (onBoard) ChalkWhite.copy(alpha = 0.75f) else if (isDark()) Color(0xFF8CC9B2) else Color(0xFF2E7D63)

private fun DrawScope.bar(ink: Color, part: Float, at: Float, inset: Dp, top: Dp) {
    val wide = WIDE.toPx()
    val x = size.width - wide - inset.toPx()
    val high = size.height - top.toPx() - 4.dp.toPx()
    val thumb = (high * part).coerceAtLeast(SHORTEST.toPx())
    if (thumb >= high) return
    val round = CornerRadius(wide / 2)
    drawRoundRect(ink, Offset(x, top.toPx()), Size(wide, high), round, alpha = 0.16f * ink.alpha)
    drawRoundRect(ink, Offset(x, top.toPx() + (high - thumb) * at), Size(wide, thumb), round)
}
