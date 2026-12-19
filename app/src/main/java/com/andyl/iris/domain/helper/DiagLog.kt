package com.andyl.iris.domain.helper

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.andyl.iris.BuildConfig
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Lightweight file-backed logger. Writes the same messages as android.util.Log
 * to filesDir/diagnostics so they can be shared from the app when a bug only
 * reproduces on a real device. Optionally mirrors to Crashlytics when Firebase
 * is configured.
 */
object DiagLog {
    const val VERBOSE = android.util.Log.VERBOSE
    const val DEBUG = android.util.Log.DEBUG
    const val INFO = android.util.Log.INFO
    const val WARN = android.util.Log.WARN
    const val ERROR = android.util.Log.ERROR

    private const val MAX_FILE_BYTES = 512L * 1024L
    private const val MAX_SHARE_CHARS = 150_000
    private const val DIR_NAME = "diagnostics"
    private const val FILE_PREFIX = "iris_log_"
    private val pid: Int by lazy { android.os.Process.myPid() }
    private val FILE_NAME: String get() = "${FILE_PREFIX}${pid}.txt"
    private val OLD_FILE_NAME: String get() = "${FILE_PREFIX}${pid}.old.txt"
    private val timeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

    @Volatile
    private var appContext: Context? = null
    private var crashHandlerInstalled = false

    fun init(context: Context) {
        appContext = context.applicationContext
        writeLine(
            "INFO",
            "DIAG",
            "Diagnostics started: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) " +
                "android=${Build.VERSION.SDK_INT} device=${Build.MANUFACTURER} ${Build.MODEL}"
        )
    }

    fun installCrashHandler() {
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeLine("CRASH", "THREAD:${thread.name}", throwable.stackTraceToString())
                CrashReporter.recordException(throwable)
            } catch (_: Throwable) {
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun d(tag: String, msg: String, t: Throwable? = null) {
        try {
            if (t != null) Log.d(tag, msg, t) else Log.d(tag, msg)
        } catch (_: Throwable) {
        }
        writeLine("DEBUG", tag, if (t != null) "$msg\n${t.stackTraceToString()}" else msg)
        CrashReporter.log(tag, msg)
    }

    fun i(tag: String, msg: String, t: Throwable? = null) {
        try {
            if (t != null) Log.i(tag, msg, t) else Log.i(tag, msg)
        } catch (_: Throwable) {
        }
        writeLine("INFO", tag, if (t != null) "$msg\n${t.stackTraceToString()}" else msg)
        CrashReporter.log(tag, msg)
    }

    fun w(tag: String, msg: String, t: Throwable? = null) {
        try {
            if (t != null) Log.w(tag, msg, t) else Log.w(tag, msg)
        } catch (_: Throwable) {
        }
        writeLine("WARN", tag, if (t != null) "$msg\n${t.stackTraceToString()}" else msg)
        CrashReporter.log(tag, msg)
    }

    fun e(tag: String, msg: String, t: Throwable? = null) {
        try {
            if (t != null) Log.e(tag, msg, t) else Log.e(tag, msg)
        } catch (_: Throwable) {
        }
        writeLine("ERROR", tag, if (t != null) "$msg\n${t.stackTraceToString()}" else msg)
        CrashReporter.log(tag, msg)
        // Generic caught errors stay local/breadcrumbs. Crashlytics non-fatals
        // are sent explicitly from the video/wallpaper pipeline so network
        // errors (offline weather, etc.) don't flood the dashboard.
    }

    private fun diagnosticsDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    @Synchronized
    private fun writeLine(level: String, tag: String, message: String) {
        val context = appContext ?: return
        try {
            val dir = diagnosticsDir(context)
            val file = File(dir, FILE_NAME)
            if (file.length() > MAX_FILE_BYTES) {
                val old = File(dir, OLD_FILE_NAME)
                if (old.exists()) old.delete()
                file.renameTo(old)
            }
            val line = "${LocalDateTime.now().format(timeFormatter)} $level/$tag: $message\n"
            file.appendText(line)
        } catch (_: Throwable) {
        }
    }

    fun readAll(context: Context): String {
        return try {
            val dir = diagnosticsDir(context)
            val files = dir.listFiles { f ->
                f.isFile && f.name.startsWith(FILE_PREFIX) && f.name.endsWith(".txt")
            }?.sortedBy { it.lastModified() }.orEmpty()
            val all = files.joinToString("") { it.readText() }
            if (all.length > MAX_SHARE_CHARS) all.takeLast(MAX_SHARE_CHARS) else all
        } catch (_: Throwable) {
            ""
        }
    }

    fun clear(context: Context) {
        try {
            val dir = diagnosticsDir(context)
            dir.listFiles { f -> f.isFile && f.name.startsWith(FILE_PREFIX) }
                ?.forEach { it.delete() }
            writeLine("INFO", "DIAG", "Diagnostics cleared")
        } catch (_: Throwable) {
        }
    }

    fun share(context: Context) {
        try {
            val logs = readAll(context).ifBlank { "(no logs)" }
            val header = "Iris diagnostics - v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                "Android ${Build.VERSION.SDK_INT} - ${Build.MANUFACTURER} ${Build.MODEL}\n\n"
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Iris diagnostics")
                putExtra(Intent.EXTRA_TEXT, header + logs)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Share Iris logs"))
        } catch (_: Throwable) {
        }
    }
}
