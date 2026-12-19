package com.andyl.iris

import com.andyl.iris.domain.model.PackType
import com.andyl.iris.domain.model.PredefinedPack
import com.andyl.iris.domain.model.ScaleMode
import com.andyl.iris.domain.model.TimeOfDay
import com.andyl.iris.domain.model.WallpaperConfig
import com.andyl.iris.domain.model.WallpaperId
import com.andyl.iris.domain.model.WallpaperRule
import com.andyl.iris.domain.model.Weather
import com.andyl.iris.domain.usecase.contract.InstallMode
import com.andyl.iris.domain.usecase.impl.InstallConfigBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallConfigBuilderTest {

    private fun pack(
        timeBased: Boolean = false,
        weekly: Boolean = false,
        gallery: Boolean = false
    ) = PredefinedPack(
        id = "new_pack",
        name = "New Pack",
        description = "",
        previewUrl = "",
        categoryQuery = "",
        type = if (weekly) PackType.WEEKLY else PackType.WEATHER,
        isTimeBased = timeBased,
        isGallery = gallery
    )

    private fun existing() = WallpaperConfig(
        id = "old",
        name = "Old Pack",
        updateIntervalMinutes = 60,
        rules = listOf(
            WallpaperRule(Weather.Clear, TimeOfDay.DAY, WallpaperId("old-weather"))
        ),
        dailyRules = mapOf("monday" to "old-daily"),
        fixedTimeRules = mapOf("10:00" to "old-fixed"),
        temperatureRules = mapOf("HOT-DAY" to "old-temp"),
        enabledWeathers = setOf(Weather.Rain),
        activePackId = "old",
        scaleMode = ScaleMode.CROP
    )

    private fun newWeatherRules() = listOf(
        WallpaperRule(Weather.Rain, TimeOfDay.NIGHT, WallpaperId("new-weather"))
    )

    @Test
    fun mergeKeepsOtherCategoriesAndReplacesWeatherRules() {
        val result = InstallConfigBuilder.build(
            existing = existing(),
            newPackId = "old",
            pack = pack(),
            newWeatherRules = newWeatherRules(),
            newDailyRules = emptyMap(),
            newFixedRules = emptyMap(),
            mode = InstallMode.MERGE
        ).config

        assertEquals(InstallMode.MERGE, InstallConfigBuilder.build(
            existing(), "old", pack(), newWeatherRules(), emptyMap(), emptyMap(), InstallMode.MERGE
        ).effectiveMode)
        assertEquals("Old Pack", result.name)
        assertEquals(listOf("new-weather"), result.rules.map { it.wallpaperId.value })
        assertEquals(mapOf("monday" to "old-daily"), result.dailyRules)
        assertEquals(mapOf("10:00" to "old-fixed"), result.fixedTimeRules)
        assertEquals(mapOf("HOT-DAY" to "old-temp"), result.temperatureRules)
        assertEquals(setOf(Weather.Rain), result.enabledWeathers)
        assertEquals(60, result.updateIntervalMinutes)
    }

    @Test
    fun replaceWeatherClearsOtherCategories() {
        val result = InstallConfigBuilder.build(
            existing = existing(),
            newPackId = "old",
            pack = pack(),
            newWeatherRules = newWeatherRules(),
            newDailyRules = emptyMap(),
            newFixedRules = emptyMap(),
            mode = InstallMode.REPLACE
        )

        assertEquals(InstallMode.REPLACE, result.effectiveMode)
        assertEquals(listOf("new-weather"), result.config.rules.map { it.wallpaperId.value })
        assertTrue(result.config.dailyRules.isEmpty())
        assertTrue(result.config.fixedTimeRules.isEmpty())
        assertTrue(result.config.temperatureRules.isEmpty())
        assertEquals(Weather.all().toSet(), result.config.enabledWeathers)
    }

    @Test
    fun replaceWeeklyClearsOtherCategories() {
        val result = InstallConfigBuilder.build(
            existing = existing(),
            newPackId = "old",
            pack = pack(weekly = true),
            newWeatherRules = emptyList(),
            newDailyRules = mapOf("friday" to "new-daily"),
            newFixedRules = emptyMap(),
            mode = InstallMode.REPLACE
        ).config

        assertTrue(result.rules.isEmpty())
        assertEquals(mapOf("friday" to "new-daily"), result.dailyRules)
        assertTrue(result.fixedTimeRules.isEmpty())
        assertTrue(result.temperatureRules.isEmpty())
    }

    @Test
    fun replaceTimeClearsOtherCategories() {
        val result = InstallConfigBuilder.build(
            existing = existing(),
            newPackId = "old",
            pack = pack(timeBased = true),
            newWeatherRules = emptyList(),
            newDailyRules = emptyMap(),
            newFixedRules = mapOf("18:00" to "new-fixed"),
            mode = InstallMode.REPLACE
        ).config

        assertTrue(result.rules.isEmpty())
        assertTrue(result.dailyRules.isEmpty())
        assertEquals(mapOf("18:00" to "new-fixed"), result.fixedTimeRules)
        assertTrue(result.temperatureRules.isEmpty())
    }

    @Test
    fun replaceWithNoDownloadedDataFallsBackToMerge() {
        val result = InstallConfigBuilder.build(
            existing = existing(),
            newPackId = "old",
            pack = pack(),
            newWeatherRules = emptyList(),
            newDailyRules = emptyMap(),
            newFixedRules = emptyMap(),
            mode = InstallMode.REPLACE
        )

        assertEquals(InstallMode.MERGE, result.effectiveMode)
        assertEquals(listOf("old-weather"), result.config.rules.map { it.wallpaperId.value })
        assertEquals(mapOf("monday" to "old-daily"), result.config.dailyRules)
    }

    @Test
    fun galleryReplaceClearsEverythingAndUsesPackName() {
        val result = InstallConfigBuilder.build(
            existing = existing(),
            newPackId = "old",
            pack = pack(gallery = true),
            newWeatherRules = newWeatherRules(),
            newDailyRules = emptyMap(),
            newFixedRules = emptyMap(),
            mode = InstallMode.REPLACE
        ).config

        assertEquals("New Pack", result.name)
        assertEquals(listOf("new-weather"), result.rules.map { it.wallpaperId.value })
        assertTrue(result.dailyRules.isEmpty())
        assertTrue(result.fixedTimeRules.isEmpty())
        assertTrue(result.temperatureRules.isEmpty())
    }

    @Test
    fun newPackUsesFifteenMinuteIntervalAndNewId() {
        val result = InstallConfigBuilder.build(
            existing = null,
            newPackId = "generated",
            pack = pack(),
            newWeatherRules = newWeatherRules(),
            newDailyRules = emptyMap(),
            newFixedRules = emptyMap(),
            mode = InstallMode.REPLACE
        ).config

        assertEquals("generated", result.id)
        assertEquals("New Pack", result.name)
        assertEquals(15, result.updateIntervalMinutes)
        assertEquals("generated", result.activePackId)
    }
}
