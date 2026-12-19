package com.andyl.iris.ui.event

import android.content.Context
import com.andyl.iris.domain.model.CityResult
import com.andyl.iris.domain.model.ScaleMode
import com.andyl.iris.domain.model.TimeOfDay
import com.andyl.iris.domain.model.Weather

sealed interface WallpaperEvent{

    // City Events
    data class OnSearchQueryChanged(val newQuery: String): WallpaperEvent
    data class OnSelectCity(val city: CityResult): WallpaperEvent
    // Wallpaper Events
    object OnLoadInitialConfig: WallpaperEvent
    object OnApplyWallpaper: WallpaperEvent
    object OnToggleWeatherFeature: WallpaperEvent
    data class OnChangePack(val packId: String, val direction: Int) : WallpaperEvent
    data class OnRenamePack(val newName: String): WallpaperEvent
    data class OnToggleWeather(val weather: Weather): WallpaperEvent
    data class SetDailyWallpaper(val context: Context, val dayName: String, val uri: String, val target: Int): WallpaperEvent
    data class SetFixedTimeWallpaper(val context: Context, val time: String, val uri: String, val target: Int): WallpaperEvent
    data class SetWallpaperRule(
        val weather: Weather, 
        val timeOfDay: TimeOfDay, 
        val wallpaperUri: String, 
        val target: Int,
        val scaleMode: ScaleMode? = null,
        val cropX: Float? = null,
        val cropY: Float? = null,
        val cropScale: Float? = null
    ): WallpaperEvent
    data class RequestExactAlarmPermission(val context: Context): WallpaperEvent
    object OnAddNewPack: WallpaperEvent
    data class OnDeletePack(val packId: String): WallpaperEvent
    data class OnSelectFromPackManager(val packId: String): WallpaperEvent
    data class OnDeleteDayRule(val dayName: String): WallpaperEvent
    data class OnDeleteFixedTimeRule(val context: Context, val time: String): WallpaperEvent
    data class SetTemperatureRule(val tempRange: String, val timeOfDay: String, val uri: String, val target: Int): WallpaperEvent
    data class OnDeleteTemperatureRule(val tempRange: String, val timeOfDay: String, val target: Int): WallpaperEvent
    data class UpdateScaleMode(val mode: ScaleMode) : WallpaperEvent
    object OnDismissFirstTimeDialog : WallpaperEvent
    object OnConfirmFirstTime : WallpaperEvent
    data class OnToggleGps(val enabled: Boolean) : WallpaperEvent
    object OnManualRefresh : WallpaperEvent
    object ClearMessages : WallpaperEvent
    object OnDismissRatingDialog : WallpaperEvent
    data class OnRateApp(val stars: Int) : WallpaperEvent
    object OnFeedbackClicked : WallpaperEvent
    data class OnSetDarkModePref(val pref: Boolean?) : WallpaperEvent
    data class OnChangeAccentColor(val color: String?) : WallpaperEvent
    data class OnToggleAmoledMode(val enabled: Boolean) : WallpaperEvent
    data class OnToggleReduceAnimations(val enabled: Boolean) : WallpaperEvent
    data class OnToggleHaptics(val enabled: Boolean) : WallpaperEvent
    data class OnToggleSound(val enabled: Boolean) : WallpaperEvent
    data class OnToggleWallpaperBackground(val enabled: Boolean) : WallpaperEvent
    data class OnRevertWallpaper(val uri: String) : WallpaperEvent
    object OnClearWallpaperHistory : WallpaperEvent
    object OnUndoWallpaper : WallpaperEvent
    object OnClearPendingUndo : WallpaperEvent
    object OnDismissLiveWallpaperPrompt : WallpaperEvent
    object OnCleanupVideos : WallpaperEvent
    data class OnClearRuleCategory(val category: String) : WallpaperEvent
}
