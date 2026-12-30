package app.learnstead.lecture

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import app.learnstead.core.SourcePage
import app.learnstead.data.StudyException
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.audio.AudioSource
import com.google.mlkit.genai.speechrecognition.SpeechRecognition
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.SpeechRecognizerResponse
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerRequest
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** What the phone can write down. English works best. Google tests the others. */
enum class Spoken(val label: String, val tag: String) {
    ENGLISH("English", "en-US"), GERMAN("German", "de-DE"), SPANISH("Spanish", "es-ES"), FRENCH("French", "fr-FR"), HINDI("Hindi", "hi-IN"),
    ITALIAN("Italian", "it-IT"), JAPANESE("Japanese", "ja-JP"), KOREAN("Korean", "ko-KR"), POLISH("Polish", "pl-PL"),
    PORTUGUESE("Portuguese", "pt-BR"), RUSSIAN("Russian", "ru-RU"), TURKISH("Turkish", "tr-TR"), VIETNAMESE("Vietnamese", "vi-VN"),
}

sealed interface Heard {
    /** The phone gets the language once. */
    data object Downloading : Heard
    data class Words(val text: String) : Heard
}

interface Transcriber {
    val works: Boolean

    /** How long it is, or 0 when the file cannot be read. */
    fun millis(audio: Uri): Long
    fun write(audio: Uri, language: Spoken): Flow<Heard>
}

/** Turns speech into text on the phone, so the recording is never sent anywhere. */
class PhoneTranscriber(private val context: Context) : Transcriber {
    override val works = Build.VERSION.SDK_INT >= 31
    override fun millis(audio: Uri) = length(context, audio)

    override fun write(audio: Uri, language: Spoken): Flow<Heard> = if (Build.VERSION.SDK_INT >= 31) listen(audio, language) else flow { throw StudyException("This needs Android 12 or newer.") }

    @RequiresApi(31)
    private fun listen(audio: Uri, language: Spoken): Flow<Heard> = flow {
        val recognizer = SpeechRecognition.getClient(
            speechRecognizerOptions {
                locale = Locale.forLanguageTag(language.tag)
                preferredMode = SpeechRecognizerOptions.Mode.MODE_BASIC
            },
        )
        try {
            when (recognizer.checkStatus()) {
                FeatureStatus.UNAVAILABLE -> throw StudyException("This phone can't write down ${language.label} speech.")
                FeatureStatus.AVAILABLE -> Unit
                else -> {
                    emit(Heard.Downloading)
                    recognizer.download().collect {
                        if (it is DownloadStatus.DownloadFailed) throw StudyException("The language couldn't be downloaded. Check your internet connection and try again.", it.e)
                    }
                }
            }
            recognizer.startRecognition(speechRecognizerRequest { audioSource = AudioSource.fromUri(context, audio) }).collect {
                when (it) {
                    is SpeechRecognizerResponse.FinalTextResponse -> emit(Heard.Words(it.text))
                    is SpeechRecognizerResponse.ErrorResponse -> throw StudyException("The recording couldn't be written down. Try again.", it.e)
                    else -> Unit
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: StudyException) {
            throw e
        } catch (e: Exception) {
            throw StudyException("The recording couldn't be written down. Try again.", e)
        } finally {
            recognizer.close()
        }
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
