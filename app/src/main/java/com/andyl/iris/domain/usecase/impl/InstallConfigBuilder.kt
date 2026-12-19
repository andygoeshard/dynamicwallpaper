package com.andyl.iris.domain.usecase.impl

import com.andyl.iris.domain.model.PackType
import com.andyl.iris.domain.model.PredefinedPack
import com.andyl.iris.domain.model.ScaleMode
import com.andyl.iris.domain.model.WallpaperConfig
import com.andyl.iris.domain.model.WallpaperRule
import com.andyl.iris.domain.model.Weather
import com.andyl.iris.domain.usecase.contract.InstallMode

/**
 * Pure config merge/replace logic for pack installation. Kept outside the
 * Android use case so it can be unit tested without Context/AlarmManager.
 */
internal object InstallConfigBuilder {

    data class BuildResult(val config: WallpaperConfig, val effectiveMode: InstallMode)

    fun build(
        existing: WallpaperConfig?,
        newPackId: String,
        pack: PredefinedPack,
        newWeatherRules: List<WallpaperRule>,
        newDailyRules: Map<String, String>,
        newFixedRules: Map<String, String>,
        mode: InstallMode
    ): BuildResult {
        if (existing == null) {
            return BuildResult(WallpaperConfig(
                id = newPackId,
                name = pack.name,
                updateIntervalMinutes = 15,
                rules = newWeatherRules,
                dailyRules = newDailyRules,
                fixedTimeRules = newFixedRules,
                enabledWeathers = Weather.all().toSet(),
                activePackId = newPackId,
                scaleMode = ScaleMode.CROP
            ), mode)
        }

        val primaryEmpty = when {
            pack.isTimeBased -> newFixedRules.isEmpty()
            pack.type == PackType.WEEKLY -> newDailyRules.isEmpty()
            else -> newWeatherRules.isEmpty()
        }
        val effectiveMode = if (mode == InstallMode.REPLACE && primaryEmpty) {
            // Never wipe the user's pack if the replacement download failed.
            InstallMode.MERGE
        } else {
            mode
        }

        if (effectiveMode == InstallMode.REPLACE) {
            val cleared = existing.copy(
                name = if (pack.isGallery) pack.name else existing.name,
                temperatureRules = emptyMap(),
                enabledWeathers = Weather.all().toSet()
            )
            val config = when {
                pack.isGallery -> cleared.copy(
                    rules = newWeatherRules,
                    dailyRules = emptyMap(),
                    fixedTimeRules = emptyMap()
                )
                pack.isTimeBased -> cleared.copy(
                    rules = emptyList(),
                    dailyRules = emptyMap(),
                    fixedTimeRules = newFixedRules
                )
                pack.type == PackType.WEEKLY -> cleared.copy(
                    rules = emptyList(),
                    dailyRules = newDailyRules,
                    fixedTimeRules = emptyMap()
                )
                else -> cleared.copy(
                    rules = newWeatherRules,
                    dailyRules = emptyMap(),
                    fixedTimeRules = emptyMap()
                )
            }
            return BuildResult(config, InstallMode.REPLACE)
        }

        // MERGE
        val merged = if (pack.isGallery) {
            existing.copy(
                name = pack.name,
                rules = newWeatherRules,
                enabledWeathers = Weather.all().toSet()
            )
        } else {
            existing.copy(
                rules = newWeatherRules.ifEmpty { existing.rules },
                dailyRules = existing.dailyRules + newDailyRules,
                fixedTimeRules = existing.fixedTimeRules + newFixedRules
            )
        }
        return BuildResult(merged, InstallMode.MERGE)
    }
}
