package app.learnstead.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.learnstead.R
import app.learnstead.ads.Ads
import app.learnstead.core.BONUS_REPLIES
import app.learnstead.data.Message
import app.learnstead.data.MistakeTopic
import app.learnstead.data.Page
import app.learnstead.data.StudyException
import app.learnstead.data.StudyRepository
import app.learnstead.data.TutorMode
import app.learnstead.sound.Sound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TutorState(
    val draft: String = "",
    val deep: Boolean = false,
    val waiting: Boolean = false,
    val error: String? = null,
    /** The panel with missed questions is open below the chat. */
    val mistakesOpen: Boolean = false,
    /** Key of the chosen [MistakeTopic]. */
    val topic: String? = null,
    /** Key of the topic that the tutor has just explained. */
    val explained: String? = null,
    /** The page that the student was looking at. It goes with the next questions. */
    val here: Page? = null,
)

/** The chat with the tutor. The messages themselves are saved with the subject. */
class TutorSession(private val repository: StudyRepository, private val scope: CoroutineScope) {
    val state = MutableStateFlow(TutorState())

    fun write(text: String) = state.update { it.copy(draft = text) }
    /** A question from a topic page. The chat then opens with its answer. */
    fun askAbout(text: String, page: Page?) {
        state.update { it.copy(here = page, mistakesOpen = false) }
        ask(text, TutorMode.GUIDE)
    }
    fun leavePage() = state.update { it.copy(here = null) }

    fun setDeep(deep: Boolean) = state.update { it.copy(deep = deep) }

    fun send() = ask(state.value.draft.trim(), TutorMode.GUIDE)
    fun followUp(mode: TutorMode) = ask(StudyRepository.FOLLOW_UPS.getValue(mode), mode)

    fun showMistakes(topic: MistakeTopic?) = state.update { it.copy(mistakesOpen = true, topic = topic?.key, explained = null) }
    fun hideMistakes() = state.update { it.copy(mistakesOpen = false) }

    fun explain(topic: MistakeTopic) = ask("Help me with my mistakes in ${topic.title}.", TutorMode.MISTAKES, topic)

    private fun ask(text: String, mode: TutorMode, topic: MistakeTopic? = null) {
        if (text.isEmpty() || state.value.waiting) return
        val draft = state.value.draft
        state.update { it.copy(draft = if (mode == TutorMode.GUIDE) "" else draft, waiting = true, error = null) }
        scope.launch {
            try {
                repository.askTutor(text, mode, state.value.deep, topic, state.value.here)
                state.update {
                    if (topic == null) it.copy(waiting = false)
                    else it.copy(waiting = false, mistakesOpen = true, topic = topic.key, explained = topic.key)
                }
            } catch (e: StudyException) {
                state.update { it.copy(draft = draft, waiting = false, error = e.message) }
            }
        }
    }

    fun report(message: Message) = scope.launch { repository.reportMessage(message) }
    fun clear() = scope.launch { repository.clearChat() }

    /** Plays an ad and then adds the extra replies. */
    fun earnReplies(showAd: suspend () -> Boolean) = scope.launch {
        state.update { it.copy(waiting = true, error = null) }
        val error = try {
            if (showAd()) {
                repository.addBonusReplies()
                null
            } else {
                "No video was finished, so no replies were added. Try again later."
            }
        } catch (e: StudyException) {
            e.message
        }
        state.update { it.copy(waiting = false, error = error) }
    }
}

@Composable
fun TutorScreen(
    state: StudyState,
    session: TutorSession,
    ads: Ads?,
    onAdd: () -> Unit,
    onUpgrade: (UpgradeReason) -> Unit,
    onRetry: (MistakeTopic) -> Unit,
    onExtra: (MistakeTopic) -> Unit,
    onSolve: () -> Unit,
    onPaper: () -> Unit,
    /** Set when the chat was opened from a question and not from its tab. */
    onBack: (() -> Unit)? = null,
) {
    val chat by session.state.collectAsStateWithLifecycle()
    var clear by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current
    val list = rememberLazyListState()
    // Only replies that arrive while the chat is open are spoken.
    val oldest = rememberSaveable { state.messages.maxOfOrNull { it.id } ?: 0L }
    val showMistakes = state.mistakes.isNotEmpty() && !chat.waiting && (state.messages.isEmpty() || chat.mistakesOpen)
    LaunchedEffect(state.messages.size, chat.waiting, showMistakes) {
        val last = list.layoutInfo.totalItemsCount - 1
        // After an explanation the student reads from its start, with the button below it.
        val target = if (chat.explained != null && showMistakes) last - 1 else last
        if (state.messages.isNotEmpty() && target >= 0) list.animateScrollToItem(target)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back") }
            if (LocalLook.current.showsPace) Box(Modifier.size(46.dp).background(Kind.TUTOR.wash, CircleShape), Alignment.Center) { PaceFace(46.dp, back = Color.Transparent, mood = if (chat.waiting) Mood.THINK else Mood.CALM) }
            Column(Modifier.weight(1f).padding(start = if (LocalLook.current.showsPace) 12.dp else 0.dp)) {
                Text("Ask Pace", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("${state.subject.name}, ${state.stageText}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (state.messages.isNotEmpty()) TextButton({ clear = true }) { Text("Clear chat") }
        }
        if (onBack == null) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
                Tool(R.drawable.art_solve, "Solve photo", onSolve)
                Tool(R.drawable.art_grade, "Check work", onPaper)
            }
        }
        LazyColumn(Modifier.weight(1f), list, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Hint(
                    if (state.sets.isEmpty()) {
                        "I explain what is in your class. Open your first topic, or add your own pages."
                    } else {
                        "Ask about anything in your ${state.subject.name} material. The tutor is an AI and can be wrong, so check the page it names."
                    },
                    Modifier.padding(vertical = 8.dp),
                )
            }
            items(state.messages, key = { it.id }) { message ->
                Bubble(message, state, speak = message.id > oldest, Modifier.animateItem()) { session.report(message) }
            }
            if (chat.waiting) {
                item {
                    Row(Modifier.animateItem(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Pace(Mood.THINK, 72.dp)
                        Surface(shape = RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp), color = Kind.TUTOR.wash) {
                            Box(Modifier.padding(horizontal = 8.dp, vertical = 10.dp)) { Typing() }
                        }
                    }
                }
            }
            if (state.messages.isEmpty() && state.sets.isNotEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                        Pace(if (state.mistakes.isEmpty()) Mood.HAPPY else Mood.TEACH, if (state.mistakes.isEmpty()) 132.dp else 88.dp, Modifier.pop())
                        PanelTitle(if (state.mistakes.isEmpty()) "What should we look at?" else "Let's start with what you missed")
                        val topic = (state.weakestSet ?: state.sets.first()).set.title
                        if (state.mistakes.isEmpty()) listOf(
                            R.drawable.art_lesson to "Explain the main idea of $topic", R.drawable.art_target to "What should I remember about $topic?", R.drawable.art_text to "Compare the key terms in $topic",
                        ).forEachIndexed { i, (art, idea) -> PickRow(art, idea, Modifier.arrive(200 + i * 110)) { session.write(idea) } }
                    }
                }
            }
            if (showMistakes) {
                item(key = "mistakes") {
                    val topic = state.mistakes.firstOrNull { it.key == chat.topic } ?: state.mistakes.first()
                    MistakePanel(
                        topic,
                        others = state.mistakes - topic,
                        explained = chat.explained == topic.key,
                        canExplain = state.repliesLeft > 0,
                        onExplain = { session.explain(topic) },
                        onRetry = { onRetry(topic) },
                        onExtra = if (state.sets.any { it.set.id == topic.setId && it.set.aiWritten }) ({ onExtra(topic) }) else null,
                        isPro = state.isPro,
                        onPick = session::showMistakes,
                    )
                }
            }
            chat.error?.let { item { ErrorText(it) } }
        }

        if (state.sets.isEmpty()) {
            MainButton("Add my own pages", modifier = Modifier.padding(bottom = 12.dp), onClick = onAdd, icon = R.drawable.ic_add)
            return@Column
        }
        if (state.repliesLeft == 0) {
            Hint("You have used this month's replies. You get more on the 1st.", Modifier.padding(vertical = 8.dp))
            if (!state.isPro) {
                if (ads != null && activity != null && state.canGetBonus) {
                    SecondButton("Watch an ad for $BONUS_REPLIES more replies", !chat.waiting) {
                        session.earnReplies { ads.showRewarded(activity) }
                    }
                }
                MainButton("See Pro", icon = R.drawable.ic_crown) { onUpgrade(UpgradeReason.REPLIES) }
            }
            return@Column
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.mistakes.isNotEmpty() && state.messages.isNotEmpty()) {
                FilterChip(
                    chat.mistakesOpen,
                    { if (chat.mistakesOpen) session.hideMistakes() else session.showMistakes(null) },
                    { Text("My mistakes (${state.mistakes.sumOf { it.questions.size }})") },
                    enabled = !chat.waiting,
                )
            }
            if (state.messages.any { !it.fromStudent && !it.safety }) {
                AssistChip({ session.followUp(TutorMode.SIMPLER) }, { Text("Simpler") }, enabled = !chat.waiting)
                AssistChip({ session.followUp(TutorMode.EXAMPLE) }, { Text("Example") }, enabled = !chat.waiting)
                AssistChip({ session.followUp(TutorMode.QUIZ) }, { Text("Quiz me") }, enabled = !chat.waiting)
            }
            FilterChip(
                chat.deep && state.isPro,
                { if (state.isPro) session.setDeep(!chat.deep) else onUpgrade(UpgradeReason.MENU) },
                { Text(if (state.isPro) "Deeper answers" else "Deeper answers (Pro)") },
            )
        }
        Text(
            count(state.repliesLeft, if (state.isPro) "question" else "free question") + " left this month",
            Modifier.fillMaxWidth().padding(vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        AskField(chat.draft, "Ask about ${state.subject.name}", !chat.waiting, session::write, { session.send() }, lines = 4)
        Box(Modifier.size(8.dp))
    }
    if (clear) ConfirmDialog("Clear this chat?", "All messages in this subject will be removed.", "Clear", { session.clear() }) { clear = false }
}

@Composable
private fun RowScope.Tool(art: Int, name: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Push(onClick, Modifier.weight(1f), edge = colors.outlineVariant.darker(0.06f), line = colors.outlineVariant, radius = 14.dp) {
        Row(Modifier.heightIn(min = 46.dp).padding(horizontal = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Art(art, 25.dp)
            Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** The missed questions of one topic: first the tutor explains them, then the student tries them again. */
@Composable
private fun MistakePanel(
    topic: MistakeTopic,
    others: List<MistakeTopic>,
    explained: Boolean,
    canExplain: Boolean,
    onExplain: () -> Unit,
    onRetry: () -> Unit,
    /** Writes a short extra lesson. Null for the student's own material, which the AI must not add to. */
    onExtra: (() -> Unit)?,
    isPro: Boolean,
    onPick: (MistakeTopic) -> Unit,
) = Panel(Modifier.padding(bottom = 8.dp)) {
    if (explained) {
        PanelHead("Got it now?", "A right answer takes a question off your list.", Kind.TUTOR, R.drawable.art_target)
        MainButton("Try these questions again", onClick = onRetry, icon = R.drawable.ic_again)
    } else {
        PanelHead(topic.title, "You missed ${count(topic.questions.size, "question")} here.", Kind.QUIZ, R.drawable.art_target)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            topic.questions.take(2).forEach { Hint("• ${it.question}") }
            if (topic.questions.size > 2) Hint("and ${topic.questions.size - 2} more")
        }
        if (canExplain) {
            MainButton("Explain my mistakes", onClick = onExplain, icon = R.drawable.ic_bulb)
            SecondButton("Try these questions again", onClick = onRetry, icon = R.drawable.ic_again)
        } else {
            MainButton("Try these questions again", onClick = onRetry, icon = R.drawable.ic_again)
        }
    }
    if (onExtra != null) TextButton(onExtra) { Text(if (isPro) "Write me an extra lesson on this" else "Extra lesson on this (Pro)") }
    if (others.isNotEmpty()) {
        Hint("Other topics to fix")
        Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            others.take(6).forEach { other -> SuggestionChip({ onPick(other) }, { Text("${other.title} (${other.questions.size})") }) }
        }
    }
}

@Composable
private fun Bubble(message: Message, state: StudyState, speak: Boolean, modifier: Modifier, onReport: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    var heard by rememberSaveable { mutableStateOf(!speak || message.fromStudent) }
    LaunchedEffect(Unit) { if (!heard) { heard = true; sounds.play(Sound.POP, 0) } }
    Column(modifier.fillMaxWidth(), horizontalAlignment = if (message.fromStudent) Alignment.End else Alignment.Start) {
        Surface(
            Modifier.widthIn(max = 320.dp),
            shape = if (message.fromStudent) RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp) else RoundedCornerShape(6.dp, 20.dp, 20.dp, 20.dp),
            color = if (message.fromStudent) LocalLook.current.board else colors.surfaceContainerLow,
            contentColor = if (message.fromStudent) Color.White else colors.onSurface,
        ) {
            val space = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            when {
                message.fromStudent -> Text(message.text, space)
                message.safety -> Text(SAFETY_TEXT, space)
                message.reported -> Text("You reported this reply. Thank you, we will check it.", space)
                else -> SpokenText(message.text, speak, colors.onSurface, space)
            }
        }
        if (!message.fromStudent && !message.safety && !message.reported) {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                message.sources.forEach { source ->
                    val (number, setId) = source.split(":", limit = 2)
                    SourceButton(state.sets.firstOrNull { it.set.id == setId }, number.toInt())
                }
                TextButton(onReport) { Text("Report") }
            }
        }
    }
}

/** Fixed words, never written by the AI. The numbers are for the four launch countries. */
const val SAFETY_TEXT = """It sounds like you're going through something very hard. You matter more than any exam. This app can't give you the help you deserve, but these people can, right now and for free:

US and Canada: call or text 988
UK: call 116 123 (Samaritans) or 111
Australia: call 13 11 14 (Lifeline)

If you are in danger, call 911, 999 or 000. It can also help to tell someone you trust how you feel."""
