package app.learnstead.lecture

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import app.learnstead.core.Resampler
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Reads MP3, M4A, WAV and other sound files with the phone's own decoders, piece by piece, so that 90 minutes fit too. */
object SoundFile {
    /** Gives [onPiece] one voice with [Listener.RATE] samples a second, and how many milliseconds of the file are read. */
    suspend fun read(context: Context, audio: Uri, onPiece: suspend (FloatArray, Long) -> Unit) {
        val file = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            file.setDataSource(context, audio, null)
            val track = (0 until file.trackCount).firstOrNull { file.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: throw IOException("No sound")
            file.selectTrack(track)
            var format = file.getTrackFormat(track)
            decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            var resampler: Resampler? = null
            var allIn = false
            while (true) {
                if (!allIn) {
                    val slot = decoder.dequeueInputBuffer(WAIT)
                    if (slot >= 0) {
                        val size = file.readSampleData(decoder.getInputBuffer(slot)!!, 0)
                        allIn = size < 0
                        decoder.queueInputBuffer(slot, 0, maxOf(size, 0), maxOf(file.sampleTime, 0), if (allIn) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                        if (!allIn) file.advance()
                    }
                }
                val slot = decoder.dequeueOutputBuffer(info, WAIT)
                if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    format = decoder.outputFormat
                    resampler = null
                }
                if (slot < 0) continue
                val voice = if (info.size > 0) oneVoice(decoder.getOutputBuffer(slot)!!, info, format) else FloatArray(0)
                decoder.releaseOutputBuffer(slot, false)
                if (voice.isNotEmpty()) {
                    val rate = resampler ?: Resampler(format.getInteger(MediaFormat.KEY_SAMPLE_RATE), Listener.RATE).also { resampler = it }
                    onPiece(rate.next(voice), info.presentationTimeUs / 1_000)
                }
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        } catch (e: IllegalStateException) {
            throw IOException(e)
        } catch (e: IllegalArgumentException) {
            throw IOException(e)
        } finally {
            runCatching { decoder?.stop() }
            decoder?.release()
            file.release()
        }
    }

    private fun oneVoice(buffer: ByteBuffer, info: MediaCodec.BufferInfo, format: MediaFormat): FloatArray {
        val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        buffer.position(info.offset).limit(info.offset + info.size)
        val data = buffer.slice().order(ByteOrder.nativeOrder())
        // Phones may give out decimal numbers instead of whole ones.
        return if (format.containsKey(MediaFormat.KEY_PCM_ENCODING) && format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT) {
            val all = data.asFloatBuffer()
            FloatArray(all.remaining() / channels) { i -> (0 until channels).sumOf { all[i * channels + it].toDouble() }.toFloat() / channels }
        } else {
            val all = data.asShortBuffer()
            FloatArray(all.remaining() / channels) { i -> (0 until channels).sumOf { all[i * channels + it].toInt() } / (32_768f * channels) }
        }
    }

    private const val WAIT = 10_000L
}
