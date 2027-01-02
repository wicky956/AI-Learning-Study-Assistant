package app.learnstead.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private val WIDE = 5.dp
private val SHORTEST = 36.dp
private val ARROW = 13.dp

/** How a part of a page says that there is more of it below. */
enum class More {
    /** A whole page. The bar is enough. */
    BAR,

    /** Buttons stay below it, so an arrow points down as well. A tap on it goes on. */
    ARROW,

    /** A box with text: the last line also fades. Nothing in it may reach out of the box. */
    FADE,
}

/** A page that scrolls up and down, with a bar at its right edge that shows how much there is and where the student is. */
@Composable
fun Modifier.scrolls(
    state: ScrollState = rememberScrollState(),
    /** From the right edge of the content. Less than zero stands in the margin next to it. */
    inset: Dp = 4.dp,
    top: Dp = 4.dp,
    onBoard: Boolean = false,
    /** What shows that more follows below. The bar is always there. */
    more: More = More.BAR,
): Modifier {
    val ink = barColor(onBoard)
    val back = if (onBoard) Color(0xFF12332B) else MaterialTheme.colorScheme.surfaceContainerHigh
    val shown by animateFloatAsState(if (more != More.BAR && state.maxValue < Int.MAX_VALUE && state.canScrollForward) 1f else 0f, label = "more")
    val fades = if (more != More.FADE) Modifier else Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val high = 60.dp.toPx()
        // The line under the arrow is nearly gone, so the two do not get in each other's way.
        drawRect(Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black.copy(alpha = 1 - 0.88f * shown), 1f to Color.Black.copy(alpha = 1 - shown), startY = size.height - high, endY = size.height), Offset(0f, size.height - high), Size(size.width, high), blendMode = BlendMode.DstIn)
        val before = (state.value / 24.dp.toPx()).coerceAtMost(1f)
        drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 1 - before), Color.Black), 0f, 24.dp.toPx()), size = Size(size.width, 24.dp.toPx()), blendMode = BlendMode.DstIn)
    }
    val scope = rememberCoroutineScope()
    val tap = if (more == More.BAR) Modifier else Modifier.pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
            val reach = 24.dp.toPx()
            if (!state.canScrollForward || (down.position - Offset(size.width / 2f, size.height - ARROW.toPx())).getDistance() > reach) return@awaitEachGesture
            // Neither an answer under the arrow nor the board around it takes the tap. A drag from here still scrolls.
            waitForUpOrCancellation(PointerEventPass.Initial)?.let {
                it.consume()
                scope.launch { state.animateScrollBy(size.height * 0.7f) }
            }
        }
    }
    return then(tap).drawWithContent {
        drawContent()
        if (shown > 0f) {
            val r = ARROW.toPx()
            val at = Offset(size.width / 2, size.height - r - 2.dp.toPx())
            drawCircle(back, r, at, alpha = shown)
            drawCircle(ink, r, at, alpha = shown * 0.6f, style = Stroke(1.dp.toPx()))
            val a = 4.5.dp.toPx()
            listOf(-1, 1).forEach { drawLine(ink, at + Offset(it * a, -a / 2), at + Offset(0f, a / 2), 2.dp.toPx(), StrokeCap.Round, alpha = shown) }
        }
        // Before the first layout the end is not known yet.
        if (state.maxValue in 1..<Int.MAX_VALUE) bar(ink, size.height / (size.height + state.maxValue), state.value.toFloat() / state.maxValue, inset, top)
    }.then(fades).verticalScroll(state)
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
