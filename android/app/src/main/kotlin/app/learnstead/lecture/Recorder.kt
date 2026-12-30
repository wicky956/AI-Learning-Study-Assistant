package app.learnstead.lecture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.learnstead.MainActivity
import app.learnstead.R
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

enum class Tape { EMPTY, RUNNING, PAUSED, FULL }

/** [since] is null while nothing is recorded, and [millis] is what was recorded before it. */
data class Recording(val tape: Tape = Tape.EMPTY, val millis: Long = 0, val since: Long? = null, val problem: String? = null) {
    val active get() = tape == Tape.RUNNING || tape == Tape.PAUSED
    fun length(now: Long): Long = millis + (since?.let { now - it } ?: 0)
}

interface Recorder {
    val state: StateFlow<Recording>
    fun now(): Long
    fun start(maxMinutes: Int)
    fun pause()
    fun resume()
    fun stop()
    fun discard()

    /** How loud it is right now, from 0 to 1. */
    fun loudness(): Float

    /** The finished recording. */
    val audio: Uri
}

/** Records speech with the phone's microphone. The recording stays on the phone until its study set is made. */
class PhoneRecorder(private val context: Context) : Recorder {
    // The folder without backup, because a lecture must never leave the phone.
    private val file = File(context.noBackupFilesDir, "lecture.m4a")
    override val state = MutableStateFlow(found())
    override val audio: Uri get() = Uri.fromFile(file)
    private var recorder: MediaRecorder? = null

    override fun now() = SystemClock.elapsedRealtime()

    /** A recording from before the app was closed. One that was cut off in the middle cannot be read. */
    private fun found(): Recording {
        val millis = if (file.exists()) length(context, Uri.fromFile(file)) else 0
        if (millis == 0L) file.delete()
        return if (millis > 0) Recording(Tape.FULL, millis) else Recording()
    }

    override fun start(maxMinutes: Int) {
        if (state.value.active) return
        @Suppress("DEPRECATION")
        val new = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        try {
            new.setAudioSource(MediaRecorder.AudioSource.MIC)
            new.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            new.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            new.setAudioChannels(1)
            new.setAudioSamplingRate(RATE)
            new.setAudioEncodingBitRate(BITS)
            new.setMaxDuration(maxMinutes * 60_000)
            new.setOutputFile(file)
            new.setOnInfoListener { _, what, _ -> if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) stop() }
            new.setOnErrorListener { _, _, _ -> stop() }
            new.prepare()
            new.start()
        } catch (_: Exception) {
            // Another app may be using the microphone, or the storage is full.
            new.release()
            file.delete()
            state.value = Recording(problem = "The recording couldn't start. Close other apps that use the microphone and try again.")
            return
        }
        recorder = new
        state.value = Recording(Tape.RUNNING, since = now())
        // It keeps the microphone open while the screen is off.
        runCatching { ContextCompat.startForegroundService(context, Intent(context, LectureService::class.java)) }
    }

    override fun pause() {
        if (state.value.tape != Tape.RUNNING || runCatching { recorder?.pause() }.isFailure) return
        state.update { Recording(Tape.PAUSED, it.length(now())) }
    }

    override fun resume() {
        if (state.value.tape != Tape.PAUSED || runCatching { recorder?.resume() }.isFailure) return
        state.update { Recording(Tape.RUNNING, it.millis, now()) }
    }

    override fun stop() {
        val old = recorder ?: return
        recorder = null
        // It fails when nothing was recorded yet.
        val saved = runCatching { old.stop() }.isSuccess
        old.release()
        context.stopService(Intent(context, LectureService::class.java))
        state.value = if (saved) found() else Recording().also { file.delete() }
    }

    override fun discard() {
        stop()
        file.delete()
        state.value = Recording()
    }

    override fun loudness(): Float {
        val peak = runCatching { recorder?.maxAmplitude }.getOrNull() ?: 0
        return if (state.value.tape == Tape.RUNNING) kotlin.math.sqrt(peak / 32_767f).coerceIn(0f, 1f) else 0f
    }

    private companion object {
        const val RATE = 16_000
        const val BITS = 48_000
    }
}

/** In milliseconds, or 0 when the file cannot be read. */
fun length(context: Context, audio: Uri): Long = runCatching {
    val reader = MediaMetadataRetriever()
    try {
        reader.setDataSource(context, audio)
        reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0
    } finally {
        reader.release()
    }
}.getOrDefault(0)

/** Tells Android and the student that a recording is running while the app is not on the screen. */
class LectureService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val channel = NotificationChannel(CHANNEL, "Lecture recording", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notice: Notification = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Recording your lecture").setContentText("Open Learnstead to pause or finish it.")
            .setContentIntent(open).setOngoing(true).setUsesChronometer(false).build()
        try {
            ServiceCompat.startForeground(this, ID, notice, if (Build.VERSION.SDK_INT >= 30) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0)
        } catch (_: Exception) {
            // Without the service the recording still runs while the app is open.
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private companion object {
        const val CHANNEL = "lecture"
        const val ID = 3
    }
}
