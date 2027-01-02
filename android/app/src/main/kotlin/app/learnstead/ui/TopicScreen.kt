package app.learnstead.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.learnstead.R
import app.learnstead.data.FullSet
import app.learnstead.data.LessonStep
import app.learnstead.data.Page
import app.learnstead.data.Term
import app.learnstead.data.lessonOf
import app.learnstead.data.wordsOf
import app.learnstead.sound.Sound
import kotlinx.coroutines.delay

/** The parts of a topic, in the order in which they are learned. */
enum class TopicTab(val label: String, @param:DrawableRes val art: Int) {
    LEARN("Learn", R.drawable.art_lesson), WORDS("Words", R.drawable.art_language), CARDS("Cards", R.drawable.art_cards), QUIZ("Quiz", R.drawable.art_quiz), NOTES("Notes", R.drawable.art_notes)
}

/** A page that does not scroll as a whole, so that its buttons are always in the same place. */
@Composable
fun FixedPage(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) = StarPage {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding().imePadding(), Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 620.dp).fillMaxSize().padding(horizontal = 14.dp).padding(bottom = 10.dp), Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
                IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back") }
                Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                trailing()
            }
            content()
        }
    }
}

/** The tabs of a topic in one bar. The white mark slides to the open one. */
private val TAB_HEIGHT = 52.dp

@Composable
private fun TopicTabs(open: TopicTab, onOpen: (TopicTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    BoxWithConstraints(Modifier.fillMaxWidth().background(colors.surfaceVariant, RoundedCornerShape(13.dp)).padding(3.dp)) {
        val wide = maxWidth / TopicTab.entries.size
        val x by animateDpAsState(wide * open.ordinal, spring(0.72f, Spring.StiffnessMediumLow), label = "tab")
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(x.roundToPx(), 0) }.size(wide, TAB_HEIGHT).background(colors.surfaceContainerLow, RoundedCornerShape(10.dp)))
        Row {
            TopicTab.entries.forEach { tab ->
                val on = tab == open
                val ink by animateColorAsState(if (on) colors.onSurface else colors.primary, label = "tab ink")
                val shown by animateFloatAsState(if (on) 1f else 0f, spring(0.6f, Spring.StiffnessMediumLow), label = "tab picture")
                Column(Modifier.width(wide).height(TAB_HEIGHT).clip(RoundedCornerShape(10.dp)).selectable(on, role = Role.Tab) { sounds.play(Sound.TAP, 0); onOpen(tab) }, Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    Art(tab.art, 23.dp, Modifier.graphicsLayer { alpha = 0.78f + 0.22f * shown; val s = 0.92f + 0.13f * shown; scaleX = s; scaleY = s })
                    Text(tab.label, style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = ink, maxLines = 1)
                }
            }
        }
    }
}

/** Where a topic leads. */
class TopicLinks(
    /** Asks the tutor about the open page. */
    val ask: (String, Page?) -> Unit,
    val edit: () -> Unit,
    /** The whole text of an AI lesson. Null for the student's own pages, which "edit" shows. */
    val read: (() -> Unit)?,
    val listen: () -> Unit,
    val ownPages: () -> Unit,
    /** Null for a set that is in no topic list. */
    val matchBook: (() -> Unit)?,
    val games: () -> Unit,
    val home: () -> Unit,
    val profile: () -> Unit,
    val mistakes: () -> Unit,
    val report: (Page) -> Unit,
    val why: Explainer,
    /** Makes an AI lesson from the pages of this practice, or opens Pro. */
    val lesson: () -> Unit,
)

/** Everything about one topic on one page. */
@Composable
fun TopicScreen(state: StudyState, full: FullSet, firstTab: TopicTab, firstPage: Int, isNew: Boolean, model: StudyViewModel, cards: CardSession?, quiz: QuizSession?, links: TopicLinks, onBack: () -> Unit) {
    val steps = remember(full.pages, full.notes, full.set) { lessonOf(full) }
    var tab by rememberSaveable { mutableStateOf(firstTab) }
    var step by rememberSaveable { mutableIntStateOf(
        // Without a wish for a page the lesson goes on where the student left it.
        (if (firstPage == 0) steps.indices.firstOrNull { "$it" !in full.set.readSteps } ?: 0 else steps.indexOfFirst { it.page == firstPage }).coerceAtLeast(0),
    ) }
    // A new extra lesson can reach this page a moment after it opens. Then the page moves there once.
    val there = steps.indexOfFirst { it.page == firstPage }
    var found by rememberSaveable { mutableStateOf(there >= 0) }
    LaunchedEffect(there) {
        if (!found && there >= 0) {
            found = true
            if (step == 0) step = there
        }
    }
    var text by rememberSaveable { mutableStateOf("") }
    val sounds = LocalSounds.current
    var greeted by rememberSaveable { mutableStateOf(!isNew) }
    LaunchedEffect(Unit) { if (!greeted) { greeted = true; sounds.play(Sound.READY, 0) } }

    fun open(new: TopicTab) {
        tab = new
        if (new == TopicTab.CARDS && (cards?.setId != full.set.id || cards.card == null)) model.startCards(full)
        if (new == TopicTab.QUIZ && (quiz?.setId != full.set.id || quiz.retry || quiz.finished)) model.startQuiz(full)
    }
    // The first tab can need its session as well, also after the app was closed in between.
    LaunchedEffect(tab) {
        if (tab == TopicTab.CARDS && cards?.setId != full.set.id) model.startCards(full)
        if (tab == TopicTab.QUIZ && quiz?.setId != full.set.id) model.startQuiz(full)
    }
    val session = quiz?.takeIf { it.setId == full.set.id }
    val deck = cards?.takeIf { it.setId == full.set.id }
    val counter = when (tab) {
        TopicTab.LEARN -> if (steps.isEmpty()) "" else "${step + 1} of ${steps.size}"
        TopicTab.CARDS -> if (deck?.card == null) "" else "Card ${deck.remembered + 1} of ${deck.total}"
        TopicTab.QUIZ -> if (session?.question == null) "" else "Question ${session.index + 1} of ${session.questions.size}"
        else -> state.path.indexOfFirst { it.setId == full.set.id }.let { if (it < 0) "" else "Topic ${it + 1} of ${state.path.size}" }
    }
    // The page that the student is looking at, for a question to the tutor.
    val here = when (tab) {
        TopicTab.LEARN -> steps.getOrNull(step)?.page
        TopicTab.CARDS -> deck?.card?.sourcePage
        TopicTab.QUIZ -> session?.question?.sourcePage
        else -> null
    }?.let { number -> full.pages.firstOrNull { it.number == number } } ?: full.pages.minByOrNull { it.number }

    FixedPage(topicName(state, full), onBack, { Text(counter, Modifier.padding(end = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }) {
        TopicTabs(tab, ::open)
        AnimatedContent(
            tab, Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val side = if (targetState > initialState) 1 else -1
                (slideInHorizontally(arrival()) { side * it / 4 } + fadeIn(tween(200, 50))) togetherWith (slideOutHorizontally(tween(170)) { -side * it / 5 } + fadeOut(tween(130))) using null // The page always fills the same place.
            },
            label = "topic",
        ) { shown ->
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
                when (shown) {
                    TopicTab.LEARN -> LearnPane(full, steps, step.coerceIn(0, (steps.size - 1).coerceAtLeast(0)), { model.readStep(full.set.id, it) }, { step = it }, links.report) { open(if (wordsOf(full).isEmpty()) TopicTab.CARDS else TopicTab.WORDS) }
                    TopicTab.WORDS -> WordsPane(remember(full.words, full.cards) { wordsOf(full) }, if (full.cards.isEmpty()) "Take the quiz" else "Practise with cards", { model.sawWords(full.set.id, it) }) { open(if (full.cards.isEmpty()) TopicTab.QUIZ else TopicTab.CARDS) }
                    TopicTab.CARDS -> CardsPane(deck, state.sets, model::flip, model::rate, if (full.usableQuestions.isEmpty()) null else ({ open(TopicTab.QUIZ) }), { model.startCards(full) })
                    TopicTab.QUIZ -> if (session?.finished == true || session?.questions?.isEmpty() == true) {
                        GradePane(state, session, topicName(state, full), links.home, links.profile, links.mistakes, { model.startQuiz(full) }) {
                            val offer by model.lessonOffer.collectAsStateWithLifecycle()
                            if (session != null && offer?.setId == session.setId) LessonOffer(session.answered - session.correct, state.setsLeft, state.isPro, links.lesson, model::closeOffer)
                        }
                    } else {
                        QuizPane(session, state.sets, model::answer, model::nextQuestion, model::reportQuestion, links.why) { links.ask("Explain this question: ${it.question}", here) }
                    }
                    TopicTab.NOTES -> NotesPane(full, state.isPro, links)
                }
            }
        }
        // While an answer is explained, its panel takes this place.
        if (tab != TopicTab.QUIZ || session?.chosen == null && session?.finished != true) {
            AskField(text, "Ask about this", true, { text = it.take(MAX_QUESTION) }, { links.ask(text.trim(), here); text = "" })
        }
    }
}

private const val MAX_QUESTION = 500

/** Pace at the board: one idea at a time. */
@Composable
private fun ColumnScope.LearnPane(full: FullSet, steps: List<LessonStep>, at: Int, onRead: (Int) -> Unit, onStep: (Int) -> Unit, onReport: (Page) -> Unit, onDone: () -> Unit) {
    val step = steps.getOrNull(at)
    if (step == null) {
        Column(Modifier.weight(1f)) { Hint("These pages have no short lesson. Go on with the cards or the quiz.") }
        MainButton("Next", onClick = onDone, icon = R.drawable.ic_next)
        return
    }
    var easy by rememberSaveable(at) { mutableStateOf(false) }
    val adult = !LocalLook.current.showsPace
    val stars = LocalStars.current
    val button = remember { Spot() }
    StarBar((at + 1f) / steps.size)
    // On a small phone with large letters the page scrolls, so that the drawing keeps its size.
    BoxWithConstraints(Modifier.weight(1f)) {
        val tight = maxHeight < 380.dp
        Column(if (tight) Modifier.scrolls(inset = (-9).dp, more = More.ARROW) else Modifier.fillMaxHeight(), Arrangement.spacedBy(10.dp)) {
            StepBoard(step, if (tight) Modifier.height(250.dp) else Modifier.weight(1f, fill = false).heightIn(max = 460.dp).fillMaxHeight(), if (at > 0) ({ onStep(at - 1) }) else null)
            Say(if (easy) step.simpler ?: step.say else step.say, Modifier.heightIn(max = if (tight) 600.dp else 190.dp))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                var reported by rememberSaveable(at) { mutableStateOf(false) }
                if (full.set.aiWritten) {
                    Text("Written by AI", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val page = full.pages.firstOrNull { it.number == step.page }
                    if (reported) Text("Thank you, we will check it.", style = MaterialTheme.typography.bodySmall)
                    else if (page != null) SmallLink("Report a mistake") { reported = true; onReport(page) }
                } else {
                    SourceButton(full, step.page)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        if (step.simpler != null) SecondButton(if (easy) "Back" else "Simpler", modifier = Modifier.weight(0.4f), icon = if (easy) R.drawable.ic_back else R.drawable.ic_bulb) { easy = !easy }
        MainButton(if (at == steps.lastIndex) (if (remember(full) { wordsOf(full).isEmpty() }) "Now the cards" else "Now the words") else if (adult) "Next" else "I get it", modifier = Modifier.weight(0.6f).spot(button), icon = if (adult || at == steps.lastIndex) R.drawable.ic_next else R.drawable.ic_check) {
            onRead(at)
            if (at == steps.lastIndex) onDone() else { button.center()?.let(stars::send); onStep(at + 1) }
        }
    }
}

/** A link that is small on purpose, but large enough for a finger. */
@Composable
fun SmallLink(text: String, onClick: () -> Unit) = Box(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 8.dp), Alignment.Center) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
}

/** One idea on the board: its title and the drawing, or a few lines when there is none. A tap draws it again. */
@Composable
fun StepBoard(step: LessonStep, modifier: Modifier = Modifier, onBefore: (() -> Unit)? = null) = Board(modifier.fillMaxWidth()) {
    Wiped(step, Modifier.fillMaxSize()) { shown ->
        var again by rememberSaveable { mutableIntStateOf(0) }
        Column(Modifier.fillMaxSize().clickable(onClickLabel = "Draw it again", role = Role.Button) { again++ }.padding(horizontal = 14.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Chalk(shown.title, 28f, Modifier.weight(1f).semantics { heading() }, wait = 60, lines = 2)
                if (onBefore != null) IconButton(onBefore, Modifier.size(36.dp)) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Board before", Modifier.size(18.dp), tint = ChalkWhite.copy(alpha = 0.7f)) }
            }
            if (shown.drawing != null) {
                DrawingView(shown.drawing, Modifier.weight(1f).fillMaxWidth(), again, wait = 120 + writingTime(shown.title))
            } else {
                Column(Modifier.weight(1f).scrolls(inset = (-9).dp, onBoard = true, more = More.FADE).padding(end = 6.dp), Arrangement.spacedBy(12.dp)) {
                    var wait = 120 + writingTime(shown.title)
                    shown.lines.forEachIndexed { i, line ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Chalk("${i + 1}", 23f, color = CHALKS[i % CHALKS.size], wait = wait)
                            Chalk(line, 23f, Modifier.weight(1f), wait = wait)
                        }
                        wait += writingTime(line)
                    }
                }
            }
        }
    }
}

/** What Pace says next to the board. */
@Composable
fun Say(text: String, modifier: Modifier = Modifier, mood: Mood = Mood.TEACH) = Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    if (LocalLook.current.showsPace) Pace(mood, 84.dp, scene = text)
    val bubble = if (LocalLook.current.showsPace) Modifier.padding(top = 4.dp).background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(5.dp, 18.dp, 18.dp, 18.dp)) else Modifier
    AnimatedContent(text, Modifier.weight(1f).then(bubble).scrolls(inset = 3.dp, top = 8.dp, more = More.FADE).padding(if (LocalLook.current.showsPace) 12.dp else 0.dp), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "say") {
        SpokenText(it, true, MaterialTheme.colorScheme.onSurface)
    }
}

/** The terms, written one after the other. */
@Composable
fun ColumnScope.WordsPane(words: List<Term>, button: String?, /** How many words have been on the board so far. */ onSeen: (Int) -> Unit, onDone: () -> Unit) {
    var seen by remember { mutableIntStateOf(0) }
    LaunchedEffect(seen) {
        // Someone who only passes by has not seen them.
        delay(SEEN_AFTER)
        if (seen > 0) onSeen(seen)
    }
    Board(Modifier.weight(1f).fillMaxWidth()) {
        if (words.isEmpty()) {
            Chalk("There are no words here yet.", 24f, Modifier.padding(18.dp), wait = 60)
        } else Column(Modifier.fillMaxSize().scrolls(top = 10.dp, onBoard = true, more = More.FADE).padding(horizontal = 18.dp, vertical = 14.dp)) {
            words.forEachIndexed { i, term ->
                if (i > 0) Box(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp).height(2.dp).drawBehind {
                        drawLine(ChalkWhite.copy(alpha = 0.35f), Offset.Zero, Offset(size.width, 0f), 1.5.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx())))
                    },
                )
                // Words below the edge are there already, so nobody waits for them.
                val wait = if (i < 6) 80 + i * 420 else null
                Chalk(term.word, 27f, Modifier.onGloballyPositioned { if (i >= seen && it.isAttached && it.boundsInWindow().height >= it.size.height * 0.8f) seen = i + 1 }, color = CHALKS[i % CHALKS.size], wait = wait)
                Chalk(term.meaning, 21f, wait = wait?.plus(200))
            }
        }
    }
    if (button != null) MainButton(button, onClick = onDone)
}

private const val SEEN_AFTER = 1_000L

/** What belongs to a topic besides the lesson. */
@Composable
private fun ColumnScope.NotesPane(full: FullSet, pro: Boolean, links: TopicLinks) = Column(Modifier.weight(1f).scrolls(inset = (-9).dp, more = More.ARROW), Arrangement.spacedBy(14.dp)) {
    WayList(
        listOfNotNull(
            Way(R.drawable.art_notes, "Notes, cards and questions", "${count(full.notes.size, "note")}, ${count(full.cards.size, "card")}. Read and change them", onClick = links.edit),
            links.read?.let { Way(R.drawable.art_lesson, "The whole lesson as text", count(full.pages.size, "page"), onClick = it) },
            Way(R.drawable.art_podcast, "Listen", "Two voices talk about it", onClick = links.listen),
            Way(R.drawable.art_match, "Games and tests", "Fill the blank, match, written test", onClick = links.games),
            Way(R.drawable.art_camera, "My own pages", "Add photos from my book", onClick = links.ownPages),
        ),
    )
    links.matchBook?.let { match ->
        Panel {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Art(R.drawable.art_library, 36.dp)
                Text("Take a photo of your book's contents page. The topics then follow your book.", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
            SecondButton(if (pro) "Match my book" else "Match my book (Pro)", icon = if (pro) R.drawable.ic_camera else R.drawable.ic_crown, onClick = match)
        }
    }
}
