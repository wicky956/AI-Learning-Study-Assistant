package app.learnstead.lecture

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineNemoEncDecCtcModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.File

/** Finds the speech in a sound and writes it down, a few sentences at a time. */
class Listener(folder: File, model: SpeechModel, language: String, threads: Int, assets: AssetManager?, findsSpeech: String) : AutoCloseable {
    private val writer = OfflineRecognizer(
        null,
        OfflineRecognizerConfig(
            modelConfig = OfflineModelConfig(
                nemo = OfflineNemoEncDecCtcModelConfig(if (model == SpeechModel.ENGLISH) File(folder, MODEL).path else ""),
                whisper = if (model == SpeechModel.ENGLISH) OfflineWhisperModelConfig() else OfflineWhisperModelConfig(File(folder, ENCODER).path, File(folder, DECODER).path, language),
                tokens = File(folder, TOKENS).path,
                numThreads = threads,
            ),
        ),
    )
    private val speech = Vad(assets, VadModelConfig(SileroVadModelConfig(findsSpeech, threshold = 0.4f, minSilenceDuration = 0.35f, maxSpeechDuration = 15f), sampleRate = RATE))
    private var waiting = FloatArray(0)
    private val said = mutableListOf<FloatArray>()

    /** Takes sound with [RATE] samples a second and gives back what is written down by now. */
    fun hear(samples: FloatArray): List<String> {
        waiting += samples
        val whole = waiting.size / WINDOW * WINDOW
        val written = mutableListOf<String>()
        for (from in 0 until whole step WINDOW) {
            speech.acceptWaveform(waiting.copyOfRange(from, from + WINDOW))
            written += collect()
        }
        waiting = waiting.copyOfRange(whole, waiting.size)
        return written
    }

    fun finish(): List<String> {
        val written = hear(FloatArray(WINDOW * 2))
        speech.flush()
        return written + collect() + listOfNotNull(write())
    }

    /** Pieces that belong together are written down together, because then the full stops are in the right places. */
    private fun collect(): List<String> {
        val written = mutableListOf<String>()
        while (!speech.empty()) {
            val piece = speech.front().samples
            speech.pop()
            if (said.sumOf { it.size } + piece.size > AT_ONCE) write()?.let(written::add)
            said += piece
            said += FloatArray(RATE / 4)
        }
        return written
    }

    private fun write(): String? {
        if (said.isEmpty()) return null
        val all = FloatArray(said.sumOf { it.size })
        var at = 0
        for (piece in said) {
            piece.copyInto(all, at)
            at += piece.size
        }
        said.clear()
        val stream = writer.createStream()
        return try {
            stream.acceptWaveform(all, RATE)
            writer.decode(stream)
            writer.getResult(stream).text.trim().ifEmpty { null }
        } finally {
            stream.release()
        }
    }

    override fun close() {
        writer.release()
        speech.release()
    }

    companion object {
        const val RATE = 16_000
        private const val WINDOW = 512
        private const val AT_ONCE = 20 * RATE
    }
}
