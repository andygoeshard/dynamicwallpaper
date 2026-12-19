package com.andyl.iris.domain.usecase.impl

import com.andyl.iris.domain.model.TemperatureRange
import com.andyl.iris.domain.model.TimeOfDay
import com.andyl.iris.domain.model.WallpaperConfig
import com.andyl.iris.domain.model.WallpaperId
import com.andyl.iris.domain.model.WallpaperRule
import com.andyl.iris.domain.model.Weather
import com.andyl.iris.domain.usecase.contract.ResolveWallpaperUseCase

class ResolveWallpaperUseCaseImpl : ResolveWallpaperUseCase {

    // Convenience overload for direct callers/tests that don't need the
    // scheduled-time override.
    suspend fun invoke(
        weather: Weather?,
        timeOfDay: TimeOfDay,
        config: WallpaperConfig,
        temperature: Double?
    ): List<WallpaperRule> = invoke(weather, timeOfDay, config, temperature, null)

    override suspend operator fun invoke(
        weather: Weather?,
        timeOfDay: TimeOfDay,
        config: WallpaperConfig,
        temperature: Double?,
        fixedTimeOverride: String?
    ): List<WallpaperRule> {
        val now = java.time.LocalDateTime.now()
        val rulesToApply = mutableListOf<WallpaperRule>()

        // 1. Reglas por Hora Exacta
        // Alarm-driven updates pass the scheduled time so a slightly delayed
        // worker (Doze/standby) still finds the exact fixed-time rule.
        val timeKey = fixedTimeOverride?.substringBefore('-')
            ?: String.format(java.util.Locale.ROOT, "%02d:%02d", now.hour, now.minute)
        config.fixedTimeRules[timeKey]?.let { uri ->
            if (uri.isNotEmpty()) rulesToApply.add(WallpaperRule(Weather.Clear, timeOfDay, WallpaperId(uri), target = 3, scaleMode = config.scaleMode))
        }

        if (rulesToApply.isEmpty()) {
            config.fixedTimeRules["$timeKey-1"]?.let { uri ->
                if (uri.isNotEmpty()) rulesToApply.add(WallpaperRule(Weather.Clear, timeOfDay, WallpaperId(uri), target = 1, scaleMode = config.scaleMode))
            }
            config.fixedTimeRules["$timeKey-2"]?.let { uri ->
                if (uri.isNotEmpty()) rulesToApply.add(WallpaperRule(Weather.Clear, timeOfDay, WallpaperId(uri), target = 2, scaleMode = config.scaleMode))
            }
        }
        if (rulesToApply.isNotEmpty()) return rulesToApply

        // 2. Reglas Diarias
        val dayName = now.dayOfWeek.name.lowercase(java.util.Locale.ROOT)
        config.dailyRules[dayName]?.let { uri ->
            if (uri.isNotEmpty()) rulesToApply.add(WallpaperRule(Weather.Clear, timeOfDay, WallpaperId(uri), target = 3, scaleMode = config.scaleMode))
        }

        if (rulesToApply.isEmpty()) {
            config.dailyRules["$dayName-1"]?.let { uri ->
                if (uri.isNotEmpty()) rulesToApply.add(WallpaperRule(Weather.Clear, timeOfDay, WallpaperId(uri), target = 1, scaleMode = config.scaleMode))
            }
            config.dailyRules["$dayName-2"]?.let { uri ->
                if (uri.isNotEmpty()) rulesToApply.add(WallpaperRule(Weather.Clear, timeOfDay, WallpaperId(uri), target = 2, scaleMode = config.scaleMode))
            }
        }
        if (rulesToApply.isNotEmpty()) return rulesToApply

        // 3. Reglas por Temperatura (premium)
        if (temperature != null && config.temperatureRules.isNotEmpty()) {
            val tempRange = TemperatureRange.fromTemperature(temperature)
            val tempKey = "${tempRange.name}-${timeOfDay.name}"
            config.temperatureRules[tempKey]?.let { uri ->
                if (uri.isNotEmpty()) rulesToApply.add(WallpaperRule(Weather.Clear, timeOfDay, WallpaperId(uri), target = 3, scaleMode = config.scaleMode))
            }

            if (rulesToApply.isEmpty()) {
                config.temperatureRules["$tempKey-1"]?.let { uri ->
                    if (uri.isNotEmpty()) rulesToApply.add(WallpaperRule(Weather.Clear, timeOfDay, WallpaperId(uri), target = 1, scaleMode = config.scaleMode))
                }
                config.temperatureRules["$tempKey-2"]?.let { uri ->
                    if (uri.isNotEmpty()) rulesToApply.add(WallpaperRule(Weather.Clear, timeOfDay, WallpaperId(uri), target = 2, scaleMode = config.scaleMode))
                }
            }
        }
        if (rulesToApply.isNotEmpty()) return rulesToApply

        // 4. Reglas por Clima/Momento (filtra URIs vacíos para no bloquear fallbacks)
        val weatherToMatch = weather ?: Weather.Clear
        val weatherMatches = config.rules.filter { rule ->
            val matchesWeather = rule.weather == weatherToMatch && config.enabledWeathers.contains(weatherToMatch)
            val matchesTime = rule.timeOfDay == timeOfDay
            matchesWeather && matchesTime && rule.wallpaperId.value.isNotBlank()
        }

        if (weatherMatches.isNotEmpty()) return weatherMatches

        // Fallback 1: Reglas que coincidan con el momento del día ignorando el clima.
        // Importante: elegir UN solo grupo de clima. Si devolviéramos todas las
        // reglas del mismo horario, el worker las aplicaría en orden y la última
        // ganaría, provocando que una imagen pise un video o GIF (y viceversa)
        // de forma impredecible cuando cambia el clima/hora.
        val timeMatches = config.rules.filter { it.timeOfDay == timeOfDay && it.wallpaperId.value.isNotEmpty() }
        if (timeMatches.isNotEmpty()) {
            val fallbackWeather = weather
                ?.takeIf { config.enabledWeathers.contains(it) }
                ?.let { w -> timeMatches.firstOrNull { it.weather == w }?.weather }
                ?: timeMatches.firstOrNull { config.enabledWeathers.contains(it.weather) }?.weather
                ?: timeMatches.first().weather
            return timeMatches.filter { it.weather == fallbackWeather }
        }

        // Fallback 2: Cualquier regla que tenga una imagen válida
        val anyMatches = config.rules.filter { it.wallpaperId.value.isNotEmpty() }
        if (anyMatches.isNotEmpty()) return anyMatches.take(1)

        return emptyList()
    }
}
