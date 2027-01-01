package app.learnstead.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import app.learnstead.MainActivity
import app.learnstead.R
import app.learnstead.reminders.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What is being made right now, in the words of a notification. */
enum class Busy(val doing: String, val done: String) {
    TOPICS("Planning your topics", "Your topics are ready"),
    TEST("Making your questions", "Your questions are ready"),
    LESSON("Writing your lesson", "Your lesson is ready"),
    PAGES("Reading your pages", "Your pages are read"),
    LECTURE("Writing down your lecture", "Your lecture is written down"),
    EXAM("Making your practice exam", "Your practice exam is ready"),
    SOLUTION("Working out your question", "Your solution is ready"),
    WRITTEN("Working on your written test", "Your written test is ready"),
    PAPER("Grading your paper", "Your paper is graded"),
    PODCAST("Writing your podcast", "Your podcast is ready"),
    ANSWER("Pace is writing an answer", "Pace has answered"),
}

/**
 * Lets work go on while the student is in another app. Android soon pauses an app that is not on the screen, and a paused app
 * loses its connection to the server. A short service tells Android that the student is waiting for something.
 */
class KeepGoing(private val context: Context, private val scope: CoroutineScope, private val work: StateFlow<Busy?>, private val failed: (Busy) -> Boolean) {
    private var watch: Job? = null
    private var away = false

    /** The app is about to leave the screen. Later Android would refuse the service. */
    fun leaving() {
        val now = work.value ?: return
        watch?.cancel()
        // Not startForegroundService, because that one crashes the app when the student is back before the service has begun.
        runCatching { context.startService(Intent(context, WorkService::class.java).putExtra(WorkService.DOING, now.doing)) }
        watch = scope.launch {
            work.first { it == null }
            context.stopService(Intent(context, WorkService::class.java))
            if (away) tell(now)
        }
    }

    /** The app is not visible anymore. */
    fun gone() { away = true }

    fun back() {
        away = false
        watch?.cancel()
        watch = null
        context.stopService(Intent(context, WorkService::class.java))
        NotificationManagerCompat.from(context).cancel(ID)
    }

    private fun tell(what: Busy) {
        if (!Reminders.canNotify(context)) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Something is ready", NotificationManager.IMPORTANCE_DEFAULT))
        val wrong = failed(what)
        val notice = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (wrong) "That didn't work" else what.done).setContentText(if (wrong) "Open Learnstead to try again." else "Tap to go on.")
            .setContentIntent(openApp(context)).setAutoCancel(true).build()
        @Suppress("MissingPermission") // It was checked above.
        NotificationManagerCompat.from(context).notify(ID, notice)
    }

    companion object {
        private const val CHANNEL = "ready"
        const val ID = 5
    }
}

private fun openApp(context: Context) = PendingIntent.getActivity(
    context, 0, Intent(context, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PendingIntent.FLAG_IMMUTABLE,
)

/** Runs only while the app is away and something is being made. It does no work itself. */
class WorkService : Service() {
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, "Working for you", NotificationManager.IMPORTANCE_LOW))
        val notice = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(intent?.getStringExtra(DOING) ?: Busy.LESSON.doing).setContentText("You can use other apps in the meantime.")
            .setContentIntent(openApp(this)).setOngoing(true).setProgress(0, 0, true).build()
        try {
            ServiceCompat.startForeground(this, ID, notice, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE else 0)
            // The screen can go off while the server is writing.
            if (awake == null) awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "learnstead:work").apply { acquire(LONGEST) }
        } catch (_: Exception) {
            // Without the service the work goes on for as long as Android lets it.
            stopSelf()
        }
        return START_NOT_STICKY
    }

    /** Android gives it about three minutes. */
    override fun onTimeout(startId: Int) = stopSelf()
    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()

    override fun onDestroy() {
        awake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        const val DOING = "doing"
        private const val CHANNEL = "work"
        const val ID = 4
        private const val LONGEST = 3 * 60_000L
    }
}
