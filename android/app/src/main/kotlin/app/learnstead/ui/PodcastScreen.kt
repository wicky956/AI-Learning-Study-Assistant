package app.learnstead.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.textclassifier.TextClassificationManager
import android.view.textclassifier.TextLanguage
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.learnstead.R
import app.learnstead.data.FullSet
import app.learnstead.data.Podcast
import app.learnstead.data.PodcastLine
import app.learnstead.data.WorkKind
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

data class Play(val line: Int = 0, val playing: Boolean = false, val finished: Boolean = false, val problem: String? = null)

/** Reads a podcast aloud with two of the phone's own voices, one line after the other. */
class PodcastPlayer(private val context: Context, private val lines: List<PodcastLine>, start: Int = 0) {
    val state = MutableStateFlow(Play(start))
    private val audio = context.getSystemService(AudioManager::class.java)
    private val about = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(about)
        .setOnAudioFocusChangeListener { if (it <= AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause() }.build()
    private var speech: TextToSpeech? = null

    /** The voice reports from its own thread. */
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var speed = 1f
    private var voices: List<Voice> = emptyList()

    /** Lines from before a pause or a jump end late, and must not move the podcast on. */
    private var round = 0

    private var language: Locale? = null

    fun open(language: Locale) {
        this.language = language
        speech = TextToSpeech(context) { status -> if (status == TextToSpeech.SUCCESS) prepare(language) else fail() }
    }

    private fun prepare(language: Locale) {
        val engine = speech ?: return
        if (engine.setLanguage(language) < TextToSpeech.LANG_AVAILABLE) {
            // The English voice is there on almost every phone, but it cannot read other languages well.
            state.update { it.copy(playing = false, problem = "Your phone has no voice for ${language.displayLanguage} yet. Add it in the phone's settings under \"Text-to-speech\". You can read the podcast below.") }
            return
        }
        engine.setAudioAttributes(about)
        voices = runCatching {
            engine.voices.orEmpty().filter {
                it.locale.language == language.language && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
            }.sortedWith(compareByDescending<Voice> { it.locale.country == engine.voice?.locale?.country }.thenByDescending { it.quality }.thenBy { it.name })
        }.getOrDefault(emptyList())
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit
            override fun onDone(id: String) { main.post { next(id) } }
            @Deprecated("Deprecated in Java") override fun onError(id: String) { main.post { next(id) } }
        })
        ready = true
        if (state.value.playing) say()
    }

    private fun fail() = state.update { it.copy(playing = false, problem = "Your phone's voice couldn't start. You can read the podcast below.") }

    private fun next(id: String) {
        if (id != "$round") return
        val at = state.value.line + 1
        if (at >= lines.size) {
            audio.abandonAudioFocusRequest(request)
            state.value = Play(finished = true)
        } else {
            state.update { it.copy(line = at) }
            say()
        }
    }

    private fun say() {
        val engine = speech ?: return
        val line = lines.getOrNull(state.value.line) ?: return
        round++
        // Two voices when the phone has them. Without a second one, a higher tone sets the two apart.
        val second = voices.getOrNull(1)
        voices.getOrNull(line.speaker)?.let { engine.voice = it }
        engine.setPitch(if (line.speaker == 0) (if (second == null) 0.92f else 1f) else if (second == null) 1.25f else 1.06f)
        engine.setSpeechRate(speed)
        if (engine.speak(line.text, TextToSpeech.QUEUE_FLUSH, null, "$round") == TextToSpeech.ERROR) fail()
    }

    fun play(line: Int = state.value.line) {
        if (state.value.problem != null) return
        audio.requestAudioFocus(request)
        state.value = Play(line.coerceIn(lines.indices), playing = true)
        if (ready) say()
    }

    fun pause() {
        round++
        speech?.stop()
        state.update { it.copy(playing = false) }
        audio.abandonAudioFocusRequest(request)
    }

    fun jump(line: Int) {
        if (state.value.playing) play(line) else state.update { it.copy(line = line.coerceIn(lines.indices), finished = false) }
    }

    fun setSpeed(new: Float) {
        speed = new
        if (state.value.playing && ready) say()
    }

    fun close() {
        pause()
        speech?.shutdown()
        speech = null
        ready = false
    }
}

/** The language of the script, worked out on the phone. */
private suspend fun languageOf(context: Context, text: String): Locale = withContext(Dispatchers.Default) {
    runCatching {
        val found = context.getSystemService(TextClassificationManager::class.java).textClassifier.detectLanguage(TextLanguage.Request.Builder(text.take(600)).build())
        found.takeIf { it.localeHypothesisCount > 0 }?.getLocale(0)?.toLocale()?.takeIf { it.language.length in 2..3 && it.language != "und" }
    }.getOrNull()?.let { found ->
        // The phone's own country decides the accent.
        if (found.language == Locale.getDefault().language) Locale.getDefault() else Locale.forLanguageTag(found.language)
    } ?: Locale.ENGLISH
}

@Composable
fun PodcastScreen(state: StudyState, full: FullSet, now: ToolState, tool: Tool, model: StudyViewModel, onUpgrade: () -> Unit, onBack: () -> Unit) {
    val works = state.worksOf(WorkKind.PODCAST).filter { it.setId == full.set.id }
    val work = works.firstOrNull { it.id == now.opened }
    val leave = { if (now.opened != null) tool.reset() else onBack() }
    BackHandler(now.opened != null) { leave() }
    SubPage("Podcast", leave) {
        when {
            now.busy -> {
                PanelHead("Writing your podcast", "This can take a minute.", Kind.STREAK, R.drawable.art_podcast)
                MakingScene()
                Waiting("One voice explains and the other one asks.", "Listen on the way to school, then take the quiz.")
            }
            now.opened != null -> if (work != null) {
                val podcast = remember(work.id) { work.podcast }
                key(work.id) { Player(work.title, podcast) }
                WorkActions(work, model::reportWork) { tool.reset(); model.deleteWork(it.id) }
            }
            else -> {
                if (state.podcastsLeft == 0) {
                    NothingLeft(
                        if (state.isPro) "You have used this month's podcasts" else "You have used your free podcast",
                        "Pro makes up to ${app.learnstead.core.Use.PODCASTS.pro} podcasts a month.", state.isPro, Kind.STREAK, R.drawable.art_podcast, onUpgrade,
                    )
                } else {
                    Panel {
                        PanelHead("Listen to ${full.set.title}", "Two voices talk about your own pages for a few minutes.", Kind.STREAK, R.drawable.art_podcast)
                        now.error?.let { ErrorText(it) }
                        MainButton("Make a podcast", shine = true, icon = R.drawable.ic_spark) { model.makePodcast(full.set.id) }
                        Hint(if (state.isPro) "${count(state.podcastsLeft, "podcast")} left this month" else "The free version includes one podcast.")
                    }
                }
                Earlier("Your podcasts", works, R.drawable.art_podcast, { "About ${count(it.podcast.minutes, "minute")}" }) { tool.open(it.id) }
            }
        }
    }
}

@Composable
private fun Player(title: String, podcast: Podcast) {
    val context = LocalContext.current
    val view = LocalView.current
    var line by rememberSaveable { mutableIntStateOf(0) }
    var speed by rememberSaveable { mutableIntStateOf(1) }
    val player = remember { PodcastPlayer(context.applicationContext, podcast.lines, line) }
    val play by player.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        player.setSpeed(SPEEDS[speed].second)
        player.open(languageOf(context, podcast.lines.take(6).joinToString(" ") { it.text }))
    }
    DisposableEffect(Unit) { onDispose { player.close() } }
    LifecycleStartEffect(Unit) { onStopOrDispose { player.pause() } }
    DisposableEffect(play.playing) {
        view.keepScreenOn = play.playing
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(play.line) { line = play.line }

    Hero {
        Row(verticalAlignment = Alignment.Bottom) {
            Pace(if (play.playing) Mood.CHEER else Mood.CALM, 108.dp)
            Art(R.drawable.art_podcast, 64.dp, Modifier.pop(150))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(if (play.finished) "That was all. Now take the quiz." else "Part ${play.line + 1} of ${podcast.lines.size}, about ${count(podcast.minutes, "minute")} in all", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
            Control("Back one part", 52, play.line > 0, Shape.BACK) { player.jump(play.line - 1) }
            Control(if (play.playing) "Pause" else "Play", 72, play.problem == null, if (play.playing) Shape.PAUSE else Shape.PLAY) { if (play.playing) player.pause() else player.play() }
            Control("Next part", 52, play.line < podcast.lines.lastIndex, Shape.NEXT) { player.jump(play.line + 1) }
        }
    }
    RunBar(if (play.finished) 1f else play.line.toFloat() / podcast.lines.size, Kind.STREAK.bright)
    play.problem?.let { ErrorText(it) }
    Chips(SPEEDS.map { it.first }, speed) { speed = it; player.setSpeed(SPEEDS[it].second) }
    podcast.lines.forEachIndexed { i, said -> key(i) { Line(said, i == play.line && !play.finished, play.playing) { player.jump(i) } } }
    Hint("It plays while this page is open. The words are written by AI from your pages and can be wrong. The voices come from your phone.")
}

private val SPEEDS = listOf("Slower" to 0.8f, "Normal" to 1f, "Faster" to 1.25f)

private enum class Shape { PLAY, PAUSE, BACK, NEXT }

@Composable
private fun Control(name: String, size: Int, enabled: Boolean, shape: Shape, onClick: () -> Unit) {
    val ink = LocalLook.current.board
    Push(
        onClick, Modifier.size(size.dp, (size + 5).dp).semantics { contentDescription = name }, Color.White, Color(0xFFC9D3CF), enabled = enabled,
        radius = (size / 2).dp, lip = 5.dp, sound = null,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size((size * 0.42f).dp)) {
            val w = this.size.width
            val h = this.size.height
            val color = ink.copy(alpha = if (enabled) 1f else 0.35f)
            val round = CornerRadius(w * 0.08f)
            fun triangle(from: Float, to: Float) = drawPath(Path().apply { moveTo(from, h * 0.06f); lineTo(to, h / 2); lineTo(from, h * 0.94f); close() }, color)
            when (shape) {
                Shape.PLAY -> triangle(w * 0.2f, w * 0.95f)
                Shape.PAUSE -> listOf(0.14f, 0.58f).forEach { drawRoundRect(color, Offset(w * it, h * 0.06f), Size(w * 0.28f, h * 0.88f), round) }
                Shape.NEXT -> { triangle(w * 0.1f, w * 0.74f); drawRoundRect(color, Offset(w * 0.76f, h * 0.06f), Size(w * 0.16f, h * 0.88f), round) }
                Shape.BACK -> { triangle(w * 0.9f, w * 0.26f); drawRoundRect(color, Offset(w * 0.08f, h * 0.06f), Size(w * 0.16f, h * 0.88f), round) }
            }
        }
    }
}

/** What one of the two says. The line that is read right now stands out and stays on the screen. */
@Composable
private fun Line(line: PodcastLine, now: Boolean, playing: Boolean, onClick: () -> Unit) {
    val kind = if (line.speaker == 0) Kind.CARDS else Kind.TUTOR
    val colors = MaterialTheme.colorScheme
    val back by animateColorAsState(if (now) kind.wash else colors.surfaceContainerLow, label = "line")
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(now && playing) { if (now && playing) view.bringIntoView() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(view), horizontalAlignment = if (line.speaker == 0) Alignment.Start else Alignment.End) {
        Row(
            Modifier.widthIn(max = 330.dp).clip(RoundedCornerShape(18.dp)).background(back).clickable(onClickLabel = "Go to this part", onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
            Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.padding(top = 6.dp).size(10.dp).background(kind.bright, CircleShape))
            Text(line.text, style = MaterialTheme.typography.bodyLarge, fontWeight = if (now) FontWeight.SemiBold else FontWeight.Normal)
        }
    }
}
