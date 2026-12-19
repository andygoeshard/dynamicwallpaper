package com.andyl.iris.domain.helper

import android.content.Context
import android.util.Base64
import com.google.firebase.FirebaseApp
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Optional Crashlytics bridge. Does nothing when Firebase is not configured
 * (no google-services.json / no FirebaseApp). Also queues diagnostics raised
 * from the ":wallpaper" process and flushes them from the main process, since
 * Crashlytics reporting is only reliable in the main process.
 */
object CrashReporter {
    @Volatile
    private var enabled = false

    private const val PENDING_FILE = "crashlytics_pending.log"
    private const val THROTTLE_MS = 10 * 60 * 1000L
    private const val MAX_PENDING_BYTES = 256L * 1024L
    private val lastIssues = ConcurrentHashMap<String, Long>()

    class IrisWallpaperDiagnosticException(message: String) : Exception(message)

    fun init(context: Context) {
        try {
            val apps = FirebaseApp.getApps(context)
            if (apps.isNotEmpty()) {
                val crashlytics = FirebaseCrashlytics.getInstance()
                crashlytics.setCrashlyticsCollectionEnabled(true)
                enabled = true
            }
        } catch (_: Throwable) {
            enabled = false
        }
    }

    fun log(tag: String, message: String) {
        if (!enabled) return
        try {
            FirebaseCrashlytics.getInstance().log("$tag: $message")
        } catch (_: Throwable) {
        }
    }

    fun setKey(key: String, value: String) {
        if (!enabled) return
        try {
            FirebaseCrashlytics.getInstance().setCustomKey(key, value.take(1000))
        } catch (_: Throwable) {
        }
    }

    fun recordException(t: Throwable) {
        if (!enabled) return
        try {
            FirebaseCrashlytics.getInstance().recordException(t)
        } catch (_: Throwable) {
        }
    }

    /**
     * Records a non-fatal diagnostic when something related to wallpaper
     * application/playback does not work. Identical issues are throttled so
     * periodic workers don't flood Crashlytics.
     */
    fun notifyIssue(context: Context, tag: String, message: String, t: Throwable? = null) {
        val now = System.currentTimeMillis()
        val dedupe = "$tag|$message|${t?.javaClass?.name.orEmpty()}"
        val previous = lastIssues[dedupe]
        if (previous != null && now - previous < THROTTLE_MS) return
        lastIssues[dedupe] = now

        if (isMainProcess(context)) {
            if (enabled) reportNow(tag, message, t)
        } else {
            // The wallpaper service runs in :wallpaper. Crashlytics is not
            // reliable there, so queue and flush from the main process.
            queuePending(context, tag, message, t)
        }
    }

    /** Called once from Application.onCreate in the main process. */
    fun flushPending(context: Context) {
        if (!isMainProcess(context)) return
        try {
            val file = File(context.filesDir, PENDING_FILE)
            if (!file.exists()) return
            if (!enabled) {
                // No Firebase configured: don't let the queue grow forever.
                file.delete()
                return
            }
            val lines = file.readLines()
            file.delete()
            lines.forEach { line ->
                val parts = line.split('|')
                if (parts.size >= 4) {
                    val tag = parts[1]
                    val message = decode(parts[2])
                    val stack = decode(parts[3])
                    if (message.isNotEmpty()) {
                        val throwable = if (stack.isNotEmpty()) {
                            IrisWallpaperDiagnosticException("$message\n$stack")
                        } else null
                        reportNow(tag, message, throwable)
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun reportNow(tag: String, message: String, t: Throwable?) {
        try {
            val crashlytics = FirebaseCrashlytics.getInstance()
            crashlytics.log("$tag: $message")
            crashlytics.recordException(
                t ?: IrisWallpaperDiagnosticException("[$tag] $message")
            )
        } catch (_: Throwable) {
        }
    }

    private fun queuePending(context: Context, tag: String, message: String, t: Throwable?) {
        try {
            val file = File(context.filesDir, PENDING_FILE)
            if (file.exists() && file.length() > MAX_PENDING_BYTES) {
                // Keep the queue bounded
                val kept = file.readLines().takeLast(200)
                file.writeText(kept.joinToString("\n", postfix = "\n"))
            }
            val stack = encode(t?.stackTraceToString().orEmpty())
            val line = "${System.currentTimeMillis()}|$tag|${encode(message)}|$stack\n"
            file.appendText(line)
        } catch (_: Throwable) {
        }
    }

    private fun encode(value: String): String =
        Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

    private fun decode(value: String): String = try {
        String(Base64.decode(value, Base64.NO_WRAP), Charsets.UTF_8)
    } catch (_: Throwable) {
        ""
    }

    private fun isMainProcess(context: Context): Boolean = isMainAppProcess(context)
}
