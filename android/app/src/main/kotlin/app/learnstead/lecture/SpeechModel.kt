package app.learnstead.lecture

import android.content.Context
import app.learnstead.data.StudyException
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

/** What the phone needs to understand speech. It is too large for the app itself, so it is loaded once. */
enum class SpeechModel(val file: String, val bytes: Long, private val sha256: String, /** The names in the archive and on the phone. */ private val parts: Map<String, String>, private val unpacked: Long) {
    /** The best small one for English in a noisy room. */
    ENGLISH(
        "sherpa-onnx-nemo-parakeet_tdt_ctc_110m-en-36000-int8.tar.bz2", 104_337_827, "17f945007b52ccd8b7200ffc7c5652e9e8e961dfdf479cefcabd06cf5703630b",
        mapOf("model.int8.onnx" to MODEL, "tokens.txt" to TOKENS), 135_000_000,
    ),
    OTHERS(
        "sherpa-onnx-whisper-base.tar.bz2", 207_557_382, "911b2083efd7c0dca2ac3b358b75222660dc09fb716d64fbfc417ba6c99ff3de",
        mapOf("base-encoder.int8.onnx" to ENCODER, "base-decoder.int8.onnx" to DECODER, "base-tokens.txt" to TOKENS), 165_000_000,
    );

    // The folder without backup, because everybody can load it again.
    fun folder(context: Context) = File(context.noBackupFilesDir, "speech-${name.lowercase()}")
    fun isThere(context: Context) = folder(context).exists()

    /** Unpacks while it loads. The folder gets its name at the very end, so half a model is never used. */
    fun load(context: Context, from: String, isActive: () -> Boolean, onPart: (Float) -> Unit): Unit = synchronized(ONE_AT_A_TIME) {
        // Somebody who stopped and started again can have it by now.
        if (isThere(context)) return
        val made = File(context.noBackupFilesDir, "speech-part")
        made.deleteRecursively()
        made.mkdirs()
        if (made.usableSpace < unpacked + SPARE) throw StudyException("Your phone needs ${(unpacked + SPARE) / 1_000_000} MB of free storage for this. Free some space and try again.")
        try {
            val connection = URL("$from/$file").openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            try {
                if (connection.responseCode != 200) throw IOException("Answer ${connection.responseCode}")
                unpack(connection.inputStream, made, isActive, onPart)
            } finally {
                connection.disconnect()
            }
            if (!made.renameTo(folder(context))) throw IOException("No folder")
        } catch (e: IOException) {
            throw StudyException("The language couldn't be downloaded. Check your internet connection and try again.", e)
        } finally {
            made.deleteRecursively()
        }
    }

    internal fun unpack(from: InputStream, into: File, isActive: () -> Boolean, onPart: (Float) -> Unit) {
        val digest = MessageDigest.getInstance("SHA-256")
        val counted = object : FilterInputStream(from) {
            var done = 0L
            override fun read(): Int = ByteArray(1).let { if (read(it, 0, 1) < 0) -1 else it[0].toInt() and 255 }
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (!isActive()) throw IOException("Stopped")
                return super.read(b, off, len).also {
                    if (it > 0) {
                        digest.update(b, off, it)
                        val before = done * 100 / bytes
                        done += it
                        if (done * 100 / bytes != before) onPart(done.toFloat() / bytes)
                    }
                }
            }
        }
        counted.buffered(1 shl 16).let { input ->
            val tar = TarArchiveInputStream(BZip2CompressorInputStream(input))
            val missing = parts.toMutableMap()
            while (true) {
                val entry = tar.nextEntry ?: break
                val name = missing.remove(entry.name.substringAfterLast('/')) ?: continue
                File(into, name).outputStream().use { tar.copyTo(it, 1 shl 16) }
            }
            // The check covers every byte, so the rest is read too.
            val rest = ByteArray(1 shl 16)
            while (input.read(rest) >= 0) Unit
            if (missing.isNotEmpty() || digest.digest().joinToString("") { "%02x".format(it) } != sha256) throw IOException("Not the right file")
        }
    }

    companion object {
        private const val SPARE = 100_000_000L
        private val ONE_AT_A_TIME = Any()
    }
}

internal const val MODEL = "model.onnx"
internal const val TOKENS = "tokens.txt"
internal const val ENCODER = "encoder.onnx"
internal const val DECODER = "decoder.onnx"
