package email.dakiya.android.data

import android.content.Context
import android.net.ConnectivityManager
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import email.dakiya.android.DakiyaApp
import email.dakiya.android.api.EmailListResponse
import email.dakiya.android.api.EmailSummary
import email.dakiya.android.api.UnreachableException
import okhttp3.Request
import java.time.Instant
import java.util.concurrent.TimeUnit

/**
 * Keeps the days of every inbox chosen under Settings, Reading offline, on the phone: about once an hour in the
 * background, when the app opens, and when the choice changes; on Wi-Fi unless mobile data is allowed, and not
 * on a low battery. Newest first, until the days are covered or the space chosen is nearly full.
 */
class OfflineSync(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as DakiyaApp
        fill(app)
        return Result.success()
    }

    companion object {
        private const val PERIODIC = "offline-sync"
        private const val NOW = "offline-sync-now"
        /** However many days are chosen, a list is read no further than this. */
        private const val MAX_MESSAGES = 5000
        private const val STATUS = "offline-status"

        /** Whether fetching for offline may happen now, by the choices made and the connection there is. */
        fun mayFetch(context: Context, prefs: AppPrefs): Boolean {
            if (prefs.offlineDays == 0) return false
            val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return false
            if (connectivity.activeNetwork == null) return false
            return prefs.offlineOnMobile || !connectivity.isActiveNetworkMetered
        }

        private fun constraints(prefs: AppPrefs) = Constraints.Builder()
            .setRequiredNetworkType(if (prefs.offlineOnMobile) NetworkType.CONNECTED else NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()

        /** Sets the hourly fill going, or stops it when reading offline is off; and runs one now. */
        fun schedule(context: Context, prefs: AppPrefs) {
            val work = WorkManager.getInstance(context)
            if (prefs.offlineDays == 0) {
                work.cancelUniqueWork(PERIODIC)
                work.cancelUniqueWork(NOW)
                return
            }
            work.enqueueUniquePeriodicWork(
                PERIODIC, ExistingPeriodicWorkPolicy.UPDATE,
                PeriodicWorkRequestBuilder<OfflineSync>(1, TimeUnit.HOURS).setConstraints(constraints(prefs)).build(),
            )
            work.enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<OfflineSync>().setConstraints(constraints(prefs)).build())
        }

        /** Signing out: nothing more is fetched for whoever was signed in. */
        fun stop(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
            WorkManager.getInstance(context).cancelUniqueWork(NOW)
        }

        /** When the mail kept offline was last brought up to date, and how many messages it covered; null before the first time. */
        fun lastFilled(context: Context): Pair<Long, Int>? {
            val p = context.getSharedPreferences(STATUS, Context.MODE_PRIVATE)
            val at = p.getLong("at", 0L).takeIf { it > 0 } ?: return null
            return at to p.getInt("count", 0)
        }

        /** Brings the kept mail up to date. Quietly stops when Dakiya cannot be reached or the space is nearly full. */
        suspend fun fill(app: DakiyaApp) {
            val prefs = app.prefs.value.value
            val kept = app.mail.kept ?: return
            if (!app.api.hasSession || prefs.offlineDays == 0) return
            val cutoff = Instant.now().minusSeconds(prefs.offlineDays * 86_400L)
            try {
                // Every inbox's mail within the days, newest first, as the unified inbox lists it.
                val rows = mutableListOf<EmailSummary>()
                var before: String? = null
                var last: EmailListResponse
                do {
                    last = app.api.emails("inbox", before = before)
                    rows += last.emails.filter { runCatching { Instant.parse(it.receivedAt) >= cutoff }.getOrDefault(true) }
                    before = last.nextBefore
                    val older = last.emails.lastOrNull()?.receivedAt?.let { runCatching { Instant.parse(it) < cutoff }.getOrDefault(false) } ?: true
                } while (before != null && !older && rows.size < MAX_MESSAGES)
                // The list itself is kept too, so all of it shows offline, not only its first page.
                if (rows.isNotEmpty()) app.lists.write("view:inbox", EmailListResponse(rows, nextBefore = last.nextBefore))

                for (row in rows) {
                    if (kept.nearlyFull()) break
                    val message = if (kept.has(row.id)) kept.read(row.id) else runCatching { app.mail.message(row.id) }.getOrNull()
                    if (message == null || !prefs.offlineAttachments) continue
                    for (file in message.email.attachments) {
                        if (file.inline || file.size > OFFLINE_ATTACHMENT_MB * 1024L * 1024) continue
                        val target = kept.attachment(row.id, file.filename) ?: continue
                        if (target.exists() && target.length() == file.size) continue
                        kept.keepAttachment(row.id, file.filename) { out ->
                            app.api.http.newCall(Request.Builder().url(app.api.attachmentUrl(row.id, file.index)).build()).execute().use { r ->
                                if (!r.isSuccessful) error("HTTP ${r.code}")
                                out.outputStream().use { r.body!!.byteStream().copyTo(it) }
                            }
                        }
                    }
                }
                app.getSharedPreferences(STATUS, Context.MODE_PRIVATE).edit().putLong("at", System.currentTimeMillis()).putInt("count", rows.size).apply()
            } catch (_: UnreachableException) {
                // Away from where Dakiya is served: tried again within the hour.
            }
        }
    }
}
