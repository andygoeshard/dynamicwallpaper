package com.andyl.iris.domain.helper

import android.app.WallpaperManager
import android.content.Context

fun isIrisLiveWallpaperActive(context: Context): Boolean {
    return try {
        val info = WallpaperManager.getInstance(context).wallpaperInfo
        info?.packageName == context.packageName
    } catch (_: Exception) {
        false
    }
}
