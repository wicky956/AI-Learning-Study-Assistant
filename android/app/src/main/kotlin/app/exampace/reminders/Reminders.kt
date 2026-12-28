package app.exampace.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.exampace.ExamPaceApp
import app.exampace.MainActivity
import app.exampace.R
import app.exampace.data.Profile
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

/** One reminder a day at the time the student chose, and none once the day's plan is finished. */
object Reminders {
    private const val WORK = "daily-reminder"
    private const val CHANNEL = "reminders"
    private const val NOTIFICATION = 1

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun update(context: Context, profile: Profile?) = schedule(context, profile, ExistingWorkPolicy.REPLACE)

    internal fun scheduleNext(context: Context, profile: Profile) = schedule(context, profile, ExistingWorkPolicy.APPEND_OR_REPLACE)

    private fun schedule(context: Context, profile: Profile?, policy: ExistingWorkPolicy) {
        val work = WorkManager.getInstance(context)
        if (profile == null || !profile.reminderOn) {
            work.cancelUniqueWork(WORK)
            return
        }
        val delay = delayUntil(ZonedDateTime.now(), LocalTime.of(profile.reminderHour, profile.reminderMinute))
        work.enqueueUniqueWork(WORK, policy, OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(delay).build())
    }

    fun delayUntil(now: ZonedDateTime, time: LocalTime): Duration {
        val today = now.toLocalDate().atTime(time).atZone(now.zone)
        val next = if (today.isAfter(now)) today else now.toLocalDate().plusDays(1).atTime(time).atZone(now.zone)
        return Duration.between(now, next)
    }

    fun show(context: Context, text: String) {
        if (!canNotify(context)) return
        val channel = NotificationChannel(CHANNEL, "Daily study reminder", NotificationManager.IMPORTANCE_DEFAULT)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Time to study")
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission") // canNotify checked it above
        NotificationManagerCompat.from(context).notify(NOTIFICATION, notification)
    }
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repository = (applicationContext as ExamPaceApp).repository
        repository.startDay()
        val data = repository.data.first()
        val profile = data.profile ?: return Result.success()
        val day = data.days.firstOrNull { it.date == repository.today() }
        if (day != null && !day.finished && (day.cardTarget > 0 || day.quizNeeded)) {
            val left = (day.cardTarget - day.cardsReviewed).coerceAtLeast(0)
            Reminders.show(
                applicationContext,
                when (left) {
                    0 -> "Your short quiz is ready."
                    1 -> "1 card is due today."
                    else -> "$left cards are due today."
                },
            )
        }
        Reminders.scheduleNext(applicationContext, profile)
        return Result.success()
    }
}
