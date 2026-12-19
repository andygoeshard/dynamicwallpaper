package com.andyl.iris.domain.helper

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.andyl.iris.domain.helper.DiagLog as Log
import com.andyl.iris.worker.BootReceiver
import java.util.Calendar

object AlarmHelper {
    const val EXTRA_PACK_ID = "com.andyl.iris.extra.FIXED_TIME_PACK_ID"
    const val EXTRA_FIXED_TIME = "com.andyl.iris.extra.FIXED_TIME_VALUE"

    fun scheduleFixedTimeAlarm(context: Context, time: String, packId: String?) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!alarmManager.canScheduleExactAlarms()) {
                Log.e("ALARM_HELPER", "ERROR: No tenemos permiso para alarmas exactas.")
                return
            }
        }

        // Keys may come as "HH:mm" (both), "HH:mm-1" (home) or "HH:mm-2"
        // (lock). The alarm is per pack + time, not per target: normalize it.
        val timeBase = baseFixedTime(time)
        val parts = fixedTimeParts(time)
        if (parts == null) {
            Log.e("ALARM_HELPER", "Invalid fixed time key: $time")
            return
        }
        val hour = parts.first
        val minute = parts.second

        val requestCode = requestCodeFor(packId, timeBase)
        val intent = Intent(context, BootReceiver::class.java).apply {
            action = "com.andyl.iris.FIXED_TIME_ALARM"
            putExtra(EXTRA_PACK_ID, packId)
            putExtra(EXTRA_FIXED_TIME, timeBase)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            if (before(Calendar.getInstance())) add(Calendar.DATE, 1)
        }

        try {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                calendar.timeInMillis,
                pendingIntent
            )
            Log.d("ALARM_HELPER", "Alarma programada para $timeBase (pack=$packId)")
        } catch (e: SecurityException) {
            Log.e("ALARM_HELPER", "SecurityException al programar alarma: ${e.message}")
        }
    }

    internal fun baseFixedTime(time: String): String = time.substringBefore('-')

    internal fun fixedTimeParts(time: String): Pair<Int, Int>? {
        val base = baseFixedTime(time)
        val hour = base.substringBefore(':').toIntOrNull()
        val minute = base.substringAfter(':', "").toIntOrNull()
        if (hour == null || minute == null || hour !in 0..23 || minute !in 0..59) return null
        return hour to minute
    }

    internal fun requestCodeFor(packId: String?, timeBase: String): Int {
        val key = "${packId.orEmpty()}|$timeBase"
        return key.hashCode() and 0x7FFFFFFF
    }

    /**
     * Old versions scheduled alarms with a time-only request code and no pack
     * id. Cancel them once so they don't fire a generic update after the
     * pack-aware migration.
     */
    fun cancelLegacyFixedTimeAlarm(context: Context, time: String) {
        try {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val timeBase = baseFixedTime(time)
            val legacyRequestCode = 0xA11000 + (timeBase.hashCode() and 0xFFFF)
            val intent = Intent(context, BootReceiver::class.java).apply {
                action = "com.andyl.iris.FIXED_TIME_ALARM"
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                legacyRequestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        } catch (_: Exception) {
        }
    }

    fun scheduleMidnightRefresh(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, BootReceiver::class.java).apply { action = "com.andyl.iris.MIDNIGHT_REFRESH" }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            "midnight_refresh".hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 5) // 5 seconds after midnight to be safe
            if (before(Calendar.getInstance())) add(Calendar.DATE, 1)
        }

        try {
            // Use exact to avoid Doze drift for midnight refresh
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    calendar.timeInMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setExact(
                    AlarmManager.RTC_WAKEUP,
                    calendar.timeInMillis,
                    pendingIntent
                )
            }
        } catch (e: Exception) {
            Log.e("ALARM_HELPER", "Error scheduling midnight refresh: ${e.message}")
        }
    }

    fun cancelFixedTimeAlarm(context: Context, time: String, packId: String?) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val timeBase = baseFixedTime(time)
        val requestCode = requestCodeFor(packId, timeBase)
        val intent = Intent(context, BootReceiver::class.java).apply {
            action = "com.andyl.iris.FIXED_TIME_ALARM"
            putExtra(EXTRA_PACK_ID, packId)
            putExtra(EXTRA_FIXED_TIME, timeBase)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )

        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            Log.d("ALARM_HELPER", ">>> Alarma cancelada para $timeBase (pack=$packId)")
        }
    }
}