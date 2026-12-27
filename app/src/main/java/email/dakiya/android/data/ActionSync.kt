package email.dakiya.android.data

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import email.dakiya.android.DakiyaApp
import java.util.concurrent.TimeUnit

/**
 * Makes what was done to mail while Dakiya could not be reached, once there is a connection; tried again, a little
 * later each time, while Dakiya still cannot be reached (away from where it is served, say).
 */
class ActionSync(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as DakiyaApp
        if (!app.api.hasSession) return Result.success()
        return if (app.mail.actions.flush()) {
            app.mail.changed()
            Result.success()
        } else {
            Result.retry()
        }
    }

    companion object {
        private const val NAME = "waiting-actions"

        fun wake(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                NAME, ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<ActionSync>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build(),
            )
        }

        fun stop(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(NAME)
    }
}
