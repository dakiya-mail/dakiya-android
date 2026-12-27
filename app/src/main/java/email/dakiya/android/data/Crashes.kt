package email.dakiya.android.data

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import email.dakiya.android.BuildConfig
import java.io.File
import java.time.Instant

/** The app stopping by itself: when, and what is known of why, for whoever looks into it. */
data class Crash(val at: Instant, val details: String)

/**
 * What stopped the app last, kept on the phone only and sent nowhere: the person copies it from Settings if they choose.
 * The app writes down its own errors as they happen; those below it (the web engine, drawing) Android remembers, from
 * Android 11.
 */
object Crashes {
    private const val KEPT_DAYS = 14L

    private fun file(context: Context) = File(context.filesDir, "last-crash.txt")

    /** Writes an error down before Android closes the app for it, as it does all the same. */
    fun watch(context: Context) {
        val usual = Thread.getDefaultUncaughtExceptionHandler()
        val file = file(context)
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file.writeText("${Instant.now()}\n${about()}\nIn ${thread.name}:\n${error.stackTraceToString().take(12_000)}") }
            usual?.uncaughtException(thread, error)
        }
    }

    private fun about() = "Dakiya for Android ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}"

    /** The last crash of the past two weeks, or null. */
    fun last(context: Context): Crash? {
        val own = runCatching { file(context).takeIf { it.exists() }?.readText()?.let { Crash(Instant.parse(it.substringBefore('\n')), it) } }.getOrNull()
        val system = if (Build.VERSION.SDK_INT >= 30) runCatching { fromAndroid(context) }.getOrNull() else null
        // The same crash as both saw it: the app's own account of it says more.
        val latest = if (own != null && (system == null || system.at <= own.at.plusSeconds(10))) own else system
        return latest?.takeIf { it.at > Instant.now().minusSeconds(KEPT_DAYS * 86_400) }
    }

    @androidx.annotation.RequiresApi(30)
    private fun fromAndroid(context: Context): Crash? {
        val exits = context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 16)
            .filter { it.reason in listOf(ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR, ApplicationExitInfo.REASON_INITIALIZATION_FAILURE) }
        val last = exits.maxByOrNull { it.timestamp } ?: return null
        val each = exits.joinToString("\n") { exit ->
            val kind = when (exit.reason) {
                ApplicationExitInfo.REASON_CRASH -> "error in the app"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "error below the app"
                ApplicationExitInfo.REASON_ANR -> "stopped answering"
                else -> "could not start"
            }
            "${Instant.ofEpochMilli(exit.timestamp)} $kind (${exit.status}) in ${exit.processName}: ${exit.description.orEmpty()}"
        }
        // What Android kept of the last one, its readable parts: for an error below the app it is not plain text.
        val trace = runCatching { last.traceInputStream?.use { String(it.readBytes().take(400_000).toByteArray(), Charsets.ISO_8859_1) } }.getOrNull().orEmpty()
            .split(Regex("[^\\x20-\\x7e]+")).filter { it.length > 5 }.joinToString("\n").take(8_000)
        return Crash(Instant.ofEpochMilli(last.timestamp), "${Instant.ofEpochMilli(last.timestamp)}\n${about()}\n$each\n$trace".trim())
    }
}
