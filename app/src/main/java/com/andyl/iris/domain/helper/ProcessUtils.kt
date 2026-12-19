package com.andyl.iris.domain.helper

import android.app.Application
import android.content.Context
import android.os.Build
import java.io.File

/** True when the current process is the app's main process (not :wallpaper). */
fun isMainAppProcess(context: Context): Boolean {
    return try {
        val current = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            File("/proc/self/cmdline").readText().trim('\u0000')
        }
        current == context.packageName
    } catch (_: Throwable) {
        // If we can't tell, assume main so we don't disable core features.
        true
    }
}
