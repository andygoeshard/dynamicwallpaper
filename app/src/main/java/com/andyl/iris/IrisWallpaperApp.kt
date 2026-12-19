package com.andyl.iris

import android.app.Application
import com.andyl.iris.domain.helper.DiagLog as Log
import androidx.work.Configuration
import com.andyl.iris.billing.BillingManager
import com.andyl.iris.di.appModules
import com.andyl.iris.domain.helper.AlarmHelper
import com.andyl.iris.domain.helper.CrashReporter
import com.andyl.iris.domain.helper.DiagLog
import com.andyl.iris.domain.helper.isMainAppProcess
import com.andyl.iris.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.factory.KoinWorkerFactory
import org.koin.androidx.workmanager.koin.workManagerFactory
import org.koin.core.context.GlobalContext.startKoin
import org.koin.android.ext.android.get

class IrisWallpaperApp : Application(), Configuration.Provider {

    private lateinit var billingManager: BillingManager
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()

        DiagLog.init(this)
        DiagLog.installCrashHandler()
        CrashReporter.init(this)

        startKoin {
            androidContext(this@IrisWallpaperApp)
            workManagerFactory()
            modules(appModules)
        }

        // The live wallpaper runs in the :wallpaper process, which also
        // creates this Application. Billing, alarm migration and featured
        // scheduling should only run once in the main process.
        if (isMainAppProcess(this)) {
            billingManager = get()
            billingManager.startConnection()

            AlarmHelper.scheduleMidnightRefresh(this)

            // Migrate old time-only alarms and make sure every pack has its
            // pack-aware fixed-time alarms after updates / reinstalls.
            appScope.launch {
                CrashReporter.flushPending(this@IrisWallpaperApp)
                try {
                    val repo = get<UserPreferencesRepository>()
                    repo.getAllPacks().forEach { pack ->
                        val config = repo.getWallpaperConfig(pack.id)
                        config.fixedTimeRules.keys.forEach { key ->
                            AlarmHelper.cancelLegacyFixedTimeAlarm(this@IrisWallpaperApp, key)
                            AlarmHelper.scheduleFixedTimeAlarm(this@IrisWallpaperApp, key, pack.id)
                        }
                    }
                } catch (e: Exception) {
                    Log.e("IrisApp", "Could not migrate fixed alarms", e)
                }
            }
        }
    }

    override fun onTerminate() {
        super.onTerminate()
        if (::billingManager.isInitialized) {
            billingManager.endConnection()
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(if (BuildConfig.DEBUG) Log.DEBUG else Log.INFO)
            .setWorkerFactory(get<KoinWorkerFactory>())
            .build()
}
