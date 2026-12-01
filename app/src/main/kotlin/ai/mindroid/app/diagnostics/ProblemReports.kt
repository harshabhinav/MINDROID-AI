package ai.mindroid.app.diagnostics

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.DateFormat
import java.util.Date

/** The most recent time MINDROID stopped unexpectedly, as a report the user can copy. */
data class ProblemReport(val timeMillis: Long, val summary: String, val details: String)

/**
 * Records why MINDROID last stopped unexpectedly, on the phone only. It holds technical details
 * (versions, device, stack trace or Android's exit reason), never conversations or screen
 * content. Nothing is sent anywhere; the user can copy a report to share it.
 *
 * Kotlin crashes are written by an uncaught-exception handler. Native crashes (llama.cpp, Vosk),
 * out-of-memory kills and "not responding" come from Android's exit records (Android 11+).
 */
class ProblemReports(context: Context, private val versionName: String) {

    private val appContext = context.applicationContext
    private val crashFile = File(appContext.filesDir, "last-problem.txt")
    private val dismissedFile = File(appContext.filesDir, "problem-dismissed-at.txt")

    /** Call first thing in Application.onCreate. */
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { crashFile.writeText(System.currentTimeMillis().toString() + "\n" + kotlinCrash(thread, error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The newest unexpected stop not yet cleared by the user, or null. */
    fun latest(): ProblemReport? {
        val dismissedAt = runCatching { dismissedFile.readText().trim().toLong() }.getOrDefault(0L)
        return listOfNotNull(fromCrashFile(), fromExitInfo())
            .filter { it.timeMillis > dismissedAt }
            .maxByOrNull { it.timeMillis }
    }

    /** Hides reports up to now; a new problem will show again. */
    fun clear() {
        crashFile.delete()
        dismissedFile.writeText(System.currentTimeMillis().toString())
    }

    private fun fromCrashFile(): ProblemReport? {
        if (!crashFile.isFile) return null
        val lines = crashFile.readLines()
        val time = lines.firstOrNull()?.toLongOrNull() ?: return null
        val details = lines.drop(1).joinToString("\n")
        val summary = details.lineSequence().firstOrNull { it.startsWith("Error:") }?.removePrefix("Error:")?.trim() ?: "App crash"
        return ProblemReport(time, summary, header(time) + details)
    }

    private fun fromExitInfo(): ProblemReport? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val manager = appContext.getSystemService(ActivityManager::class.java)
        val reported = setOf(
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_LOW_MEMORY,
        )
        val exit = runCatching { manager.getHistoricalProcessExitReasons(appContext.packageName, 0, MAX_EXITS) }.getOrNull()
            ?.firstOrNull { it.reason in reported } ?: return null
        val kind = reasonName(exit.reason)
        val details = buildString {
            append(header(exit.timestamp))
            appendLine("Reason: $kind")
            exit.description?.let { appendLine("Description: $it") }
            appendLine("Memory at exit: PSS ${exit.pss / 1024} MB, RSS ${exit.rss / 1024} MB")
            appendLine("Importance: ${exit.importance}")
        }
        return ProblemReport(exit.timestamp, kind, details)
    }

    private fun header(timeMillis: Long) = buildString {
        appendLine("MINDROID AI $versionName")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("Time: ${DateFormat.getDateTimeInstance().format(Date(timeMillis))}")
    }

    private fun kotlinCrash(thread: Thread, error: Throwable): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return "Thread: ${thread.name}\nError: ${error.javaClass.name}\n" + trace.take(MAX_TRACE_CHARS)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun reasonName(reason: Int) = when (reason) {
        ApplicationExitInfo.REASON_CRASH -> "App crash"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "Native crash (AI or speech engine)"
        ApplicationExitInfo.REASON_ANR -> "Not responding"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "Stopped by Android: out of memory"
        else -> "Stopped unexpectedly"
    }

    private companion object {
        const val MAX_EXITS = 5
        const val MAX_TRACE_CHARS = 16_000
    }
}
