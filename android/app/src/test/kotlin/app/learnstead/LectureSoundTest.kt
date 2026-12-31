package app.learnstead

import android.content.Context
import android.media.MediaCodec
import android.media.MediaFormat
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import app.learnstead.lecture.Listener
import app.learnstead.lecture.SoundFile
import app.learnstead.lecture.SpeechModel
import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowMediaCodec
import org.robolectric.shadows.ShadowMediaExtractor
import org.robolectric.shadows.util.DataSource

@RunWith(RobolectricTestRunner::class)
class LectureSoundTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** The decoder of the test gives back what goes in, so the "file" holds plain samples. */
    @Test
    fun aStereoFileBecomesOneVoice() = runBlocking {
        val seconds = 3
        val data = ByteBuffer.allocate(44_100 * seconds * 4).order(ByteOrder.nativeOrder())
        repeat(44_100 * seconds) {
            val tone = sin(2 * PI * 300 * it / 44_100)
            data.putShort((tone * 20_000).toInt().toShort()).putShort((tone * 10_000).toInt().toShort())
        }
        val format = MediaFormat.createAudioFormat("audio/mp4a-latm", 44_100, 2)
        ShadowMediaCodec.addDecoder("audio/mp4a-latm", ShadowMediaCodec.CodecConfig(8_192, 8_192) { from, to -> to.put(from) })
        val audio = Uri.parse("content://test/lecture.m4a")
        ShadowMediaExtractor.addTrack(DataSource.toDataSource(context, audio, null), format, data.array())
        val heard = mutableListOf<Float>()
        SoundFile.read(context, audio) { samples, _ -> heard += samples.asList() }
        assertTrue("${heard.size}", heard.size in Listener.RATE * seconds - 50..Listener.RATE * seconds)
        assertTrue((100 until heard.size - 100).all { abs(heard[it] - 15_000 / 32_768f * sin(2 * PI * 300 * it / Listener.RATE)) < 0.01 })
    }

    @Test
    fun aFileWithoutSoundIsRefused() {
        assertThrows(IOException::class.java) { runBlocking { SoundFile.read(context, Uri.parse("content://test/nothing")) { _, _ -> } } }
    }

    @Test
    fun aWrongDownloadIsNeverUsed() {
        val folder = Files.createTempDirectory("model").toFile()
        assertThrows(IOException::class.java) { SpeechModel.ENGLISH.unpack(ByteArrayInputStream("<html>Sign in to the Wi-Fi</html>".toByteArray()), folder, { true }) {} }
        assertThrows(IOException::class.java) { SpeechModel.ENGLISH.unpack(ByteArrayInputStream(ByteArray(10)), folder, { false }) {} }
        assertEquals(105, app.learnstead.lecture.PhoneTranscriber(context).download(app.learnstead.lecture.Spoken.ENGLISH))
    }
}
