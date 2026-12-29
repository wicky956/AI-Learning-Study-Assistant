package app.learnstead.account

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.learnstead.LearnsteadApp

/** Saves the progress after the student leaves the app, as soon as there is a connection. */
class SaveWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val accounts = (applicationContext as LearnsteadApp).accounts ?: return Result.success()
        return if (accounts.save()) Result.success() else Result.retry()
    }

    companion object {
        fun schedule(context: Context) {
            val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork("save-progress", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<SaveWorker>().setConstraints(connected).build())
        }
    }
}
