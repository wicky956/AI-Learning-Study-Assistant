package app.learnstead.focus

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.learnstead.MainActivity
import app.learnstead.R
import app.learnstead.reminders.Reminders

/** Shows the time that is left while the student is outside the app, and says when it is over. */
object FocusNotice {
    private const val RUNNING = "focus"
    private const val DONE = "focus-done"
    private const val ID = 2

    fun leave(context: Context, focus: Focus) {
        val end = focus.endsAt ?: return
        if (!focus.active || end <= System.currentTimeMillis() || !Reminders.canNotify(context)) return
        val resting = focus.phase == Phase.BREAK
        show(context, RUNNING, if (resting) "Break" else "Focus time", if (resting) "Rest a little." else "Stay with your material.") {
            setWhen(end).setUsesChronometer(true).setChronometerCountDown(true).setOngoing(true).setTimeoutAfter(end - System.currentTimeMillis())
        }
        // Android may hold it back for a few minutes to save battery. An exact alarm needs a permission meant for alarm clocks.
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, alarm(context, resting))
    }

    fun back(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(alarm(context, false))
        NotificationManagerCompat.from(context).cancel(ID)
    }

    fun over(context: Context, resting: Boolean) {
        if (!Reminders.canNotify(context)) return
        show(context, DONE, if (resting) "Your break is over" else "Focus time is over", if (resting) "Ready for the next round?" else "Well done. Now take a short break.") { setAutoCancel(true) }
    }

    // The extra is not part of what makes two of them equal, so there is only one alarm at a time.
    private fun alarm(context: Context, resting: Boolean) = PendingIntent.getBroadcast(
        context, 0, Intent(context, FocusReceiver::class.java).putExtra("resting", resting), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun show(context: Context, channel: String, title: String, text: String, more: NotificationCompat.Builder.() -> Unit) {
        val name = if (channel == RUNNING) "Focus timer" else "End of focus time"
        val weight = if (channel == RUNNING) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_HIGH
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(channel, name, weight))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notice = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title).setContentText(text).setContentIntent(open).apply(more).build()
        @Suppress("MissingPermission") // Both callers checked it.
        NotificationManagerCompat.from(context).notify(ID, notice)
    }
}

class FocusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = FocusNotice.over(context, intent.getBooleanExtra("resting", false))
}
