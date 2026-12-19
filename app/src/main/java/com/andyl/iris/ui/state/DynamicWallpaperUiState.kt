package com.andyl.iris.ui.state

import com.andyl.iris.domain.model.PackInfo
import com.andyl.iris.domain.model.PredefinedPack
import com.andyl.iris.domain.model.ScaleMode
import com.andyl.iris.domain.model.WallpaperHistoryEntry
import com.andyl.iris.domain.model.WallpaperRule
import com.andyl.iris.domain.model.Weather

data class DynamicWallpaperUiState(
    val availablePacks: List<PackInfo> = emptyList(),
    val slideDirection: Int = 1,
    val isLoading: Boolean = true,
    val isApplied: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null,
    val packName: String = "",
    val rules: Map<String, WallpaperRule> = emptyMap(),
    val dailyRules: Map<String, String> = emptyMap(),
    val fixedRules: Map<String, String> = emptyMap(),
    val temperatureRules: Map<String, String> = emptyMap(),
    val enabledWeathers: Set<Weather> = emptySet(),
    val editingPackId: String = "1",
    val activePackId: String = "1",
    val isWeatherFeatureEnabled: Boolean = false,
    val isFirstTimeGlobal: Boolean = true,
    val showFirstTimeDialog: Boolean = true,
    val scaleMode: ScaleMode = ScaleMode.CROP,
    val useGps: Boolean = true,
    val isSearchingCity: Boolean = false,
    val lastUpdateTime: String = "",
    val nextUpdateTime: String = "",
    val currentWeather: Weather? = null,
    val showRatingDialog: Boolean = false,
    val packOfDay: PredefinedPack? = null,
    val packOfMonth: PredefinedPack? = null,
    val packOfYear: PredefinedPack? = null,
    val darkModePref: Boolean? = null,
    val accentColor: String? = null,
    val amoledMode: Boolean = false,
    val reduceAnimations: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val soundEnabled: Boolean = true,
    val useWallpaperBackground: Boolean = false,
    val lastAppliedWallpaper: String? = null,
    val wallpaperHistory: List<WallpaperHistoryEntry> = emptyList(),
    val pendingUndoUri: String? = null,
    val showLiveWallpaperPrompt: Boolean = false,
    val liveVideoBytes: Long = 0L,
    val liveVideoFileCount: Int = 0
)
