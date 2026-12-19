package com.andyl.iris.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.andyl.iris.domain.helper.DiagLog as Log
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.andyl.iris.domain.helper.AlarmHelper
import com.andyl.iris.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (action == Intent.ACTION_BOOT_COMPLETED ||
                    action == "android.intent.action.QUICKBOOT_POWERON" ||
                    action == Intent.ACTION_TIMEZONE_CHANGED ||
                    action == Intent.ACTION_TIME_CHANGED
                ) {
                    Log.i("BootReceiver", ">>> Sistema reiniciado. Reprogramando TODO...")
                    try {
                        val repo = try { org.koin.java.KoinJavaComponent.getKoin().get<UserPreferencesRepository>() } catch (_: Exception) { null }
                        if (repo?.isOnboardingCompleted() == true) {
                            IrisWallpaperScheduler.schedule(
                                context,
                                repo.getUpdateIntervalMinutes()
                            )
                        }
                        repo?.let {
                            // Schedule fixed-time alarms for every pack, not
                            // only the active one. Alarms carry the pack id and
                            // are ignored later if that pack is not active.
                            val packs = it.getAllPacks()
                            var count = 0
                            packs.forEach { pack ->
                                val config = it.getWallpaperConfig(pack.id)
                                config.fixedTimeRules.keys.forEach { time ->
                                    AlarmHelper.scheduleFixedTimeAlarm(context, time, pack.id)
                                    count++
                                }
                            }
                            Log.d("BootReceiver", ">>> Re-agendando $count alarmas fijas.")
                        }
                    } catch (e: Exception) {
                        Log.e("BootReceiver", "Error reprogramando worker: ${e.message}")
                    }
                } else if (action == "com.andyl.iris.FIXED_TIME_ALARM" || action == "com.andyl.iris.MIDNIGHT_REFRESH") {
                    Log.i("BootReceiver", ">>> Alarma $action detectada. Ejecutando Worker inmediato.")
                    val packId = intent?.getStringExtra(AlarmHelper.EXTRA_PACK_ID)
                    val fixedTime = intent?.getStringExtra(AlarmHelper.EXTRA_FIXED_TIME)
                    val input = Data.Builder().apply {
                        if (!packId.isNullOrBlank()) putString(IrisWallpaperWorker.KEY_PACK_ID, packId)
                        if (!fixedTime.isNullOrBlank()) putString(IrisWallpaperWorker.KEY_FIXED_TIME, fixedTime)
                    }.build()
                    val workRequest = OneTimeWorkRequestBuilder<IrisWallpaperWorker>()
                        .setInputData(input)
                        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                        .build()
                    WorkManager.getInstance(context).enqueue(workRequest)
                } else {
                    // Unknown broadcast: ignore to avoid infinite loop
                    Log.d("BootReceiver", ">>> Broadcast ignorado: $action")
                }
            } finally {
                pending.finish()
            }
        }
    }
}
