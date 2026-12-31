package app.learnstead.lecture

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import app.learnstead.BuildConfig
import app.learnstead.core.SourcePage
import app.learnstead.data.StudyException
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** What the phone can write down. English works best. */
enum class Spoken(val label: String, val tag: String) {
    ENGLISH("English", "en"), GERMAN("German", "de"), SPANISH("Spanish", "es"), FRENCH("French", "fr"), HINDI("Hindi", "hi"),
    ITALIAN("Italian", "it"), JAPANESE("Japanese", "ja"), KOREAN("Korean", "ko"), POLISH("Polish", "pl"),
    PORTUGUESE("Portuguese", "pt"), RUSSIAN("Russian", "ru"), TURKISH("Turkish", "tr"), VIETNAMESE("Vietnamese", "vi");

    val model get() = if (this == ENGLISH) SpeechModel.ENGLISH else SpeechModel.OTHERS
}

sealed interface Heard {
    /** The phone gets the language once. [part] goes from 0 to 1. */
    data class Downloading(val part: Float) : Heard

    /** The recording is read up to [millis]. [text] is empty where nobody speaks. */
    data class Words(val text: String, val millis: Long = 0) : Heard
}

interface Transcriber {
    val works: Boolean

    /** The megabytes that must be downloaded first, or 0. */
    fun download(language: Spoken): Int

    /** How long it is, or 0 when the file cannot be read. */
    fun millis(audio: Uri): Long
    fun write(audio: Uri, language: Spoken): Flow<Heard>
}

/** Turns speech into text on the phone, so the recording is never sent anywhere. */
class PhoneTranscriber(private val context: Context) : Transcriber {
    // It needs about 500 MB of memory while it works.
    override val works = ActivityManager.MemoryInfo().also(context.getSystemService(ActivityManager::class.java)::getMemoryInfo).totalMem > LEAST_MEMORY
    override fun millis(audio: Uri) = length(context, audio)
    override fun download(language: Spoken) = language.model.let { if (it.isThere(context)) 0 else (it.bytes / 1_000_000).toInt() + 1 }

    override fun write(audio: Uri, language: Spoken): Flow<Heard> = channelFlow {
        val model = language.model
        val scope = this
        if (!model.isThere(context)) {
            send(Heard.Downloading(0f))
            withContext(Dispatchers.IO) { model.load(context, BuildConfig.SPEECH_URL, { scope.isActive }) { trySend(Heard.Downloading(it)) } }
        }
        try {
            val threads = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)
            send(Heard.Words(""))
            Listener(model.folder(context), model, language.tag, threads, context.assets, "vad.onnx").use { listener ->
                var last = 0L
                SoundFile.read(context, audio) { samples, millis ->
                    currentCoroutineContext().ensureActive()
                    val texts = listener.hear(samples)
                    if (texts.isNotEmpty() || millis - last > 5_000) {
                        last = millis
                        send(Heard.Words(texts.joinToString(" "), millis))
                    }
                }
                listener.finish().forEach { send(Heard.Words(it, last)) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw StudyException("The recording couldn't be written down. Choose an MP3, M4A or WAV file.", e)
        }
    }.flowOn(Dispatchers.Default)

    private companion object {
        const val LEAST_MEMORY = 2_700_000_000L
    }
}

object Lecture {
    private const val PAGE = 4_400

    /** Speech has no pages, so it is cut between sentences. 90 minutes still fit into one study set. */
    fun pages(parts: List<String>): List<SourcePage> {
        val pages = mutableListOf(StringBuilder())
        parts.flatMap { it.trim().split(Regex("(?<=[.!?।。])\\s+")) }.flatMap { it.chunked(PAGE) }.filter { it.isNotBlank() }.forEach { sentence ->
            if (pages.last().isNotEmpty() && pages.last().length + sentence.length >= PAGE) pages += StringBuilder()
            pages.last().run { if (isNotEmpty()) append(' '); append(sentence) }
        }
        return pages.filter { it.isNotEmpty() }.mapIndexed { i, page -> SourcePage(i + 1, page.toString()) }
    }
}
