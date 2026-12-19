package com.andyl.iris.ui.viewmodel

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Build
import com.andyl.iris.domain.helper.DiagLog as Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andyl.iris.domain.helper.AlarmHelper
import com.andyl.iris.domain.helper.LiveTarget
import com.andyl.iris.domain.helper.LiveTargetStore
import com.andyl.iris.domain.helper.isVideoUri
import com.andyl.iris.domain.helper.isAnimatedOrVideo
import com.andyl.iris.domain.helper.isIrisLiveWallpaperActive
import com.andyl.iris.domain.helper.VideoStorage
import com.andyl.iris.R
import com.andyl.iris.domain.mapper.toKey
import com.andyl.iris.domain.mapper.weatherFromKey
import com.andyl.iris.domain.model.CityResult
import com.andyl.iris.domain.model.ScaleMode
import com.andyl.iris.domain.model.TimeOfDay
import com.andyl.iris.domain.model.WallpaperConfig
import com.andyl.iris.domain.model.WallpaperId
import com.andyl.iris.domain.model.WallpaperRule
import com.andyl.iris.domain.model.Weather
import com.andyl.iris.domain.model.PredefinedPacks
import com.andyl.iris.domain.repository.LocationRepository
import com.andyl.iris.domain.repository.UserPreferencesRepository
import com.andyl.iris.domain.usecase.contract.AddPackUseCase
import com.andyl.iris.domain.usecase.contract.ApplyDynamicWallpaperUseCase
import com.andyl.iris.domain.usecase.contract.ChangeActivePackUseCase
import com.andyl.iris.domain.usecase.contract.ChangeFirstTimeKeyUseCase
import com.andyl.iris.domain.usecase.contract.DeletePackUseCase
import com.andyl.iris.domain.usecase.contract.GetAllPacksUseCase
import com.andyl.iris.domain.usecase.contract.GetFirstTimeKeyUseCase
import com.andyl.iris.domain.usecase.contract.GetWallpaperConfigUseCase
import com.andyl.iris.domain.usecase.contract.SetWallpaperRuleUseCase
import com.andyl.iris.ui.event.WallpaperEvent
import com.andyl.iris.ui.state.DynamicWallpaperUiState
import com.andyl.iris.ui.theme.ThemeManager
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(FlowPreview::class)
class DynamicWallpaperViewModel(
    private val context: android.content.Context,
    private val applyDynamicWallpaperUseCase: ApplyDynamicWallpaperUseCase,
    private val setWallpaperRuleUseCase: SetWallpaperRuleUseCase,
    private val getWallpaperConfigUseCase: GetWallpaperConfigUseCase,
    private val changeActivePackUseCase: ChangeActivePackUseCase,
    private val getAllPacksUseCase: GetAllPacksUseCase,
    private val addPackUseCase: AddPackUseCase,
    private val deletePackUseCase: DeletePackUseCase,
    private val getFirstTimeKeyUseCase: GetFirstTimeKeyUseCase,
    private val changeFirstTimeKeyUseCase: ChangeFirstTimeKeyUseCase,
    private val locationRepository: LocationRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val themeManager: ThemeManager,
    private val wallpaperRepository: com.andyl.iris.domain.repository.WallpaperRepository,
    private val favoriteRepository: com.andyl.iris.domain.repository.FavoriteRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DynamicWallpaperUiState())
    val uiState: StateFlow<DynamicWallpaperUiState> = _uiState

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _searchResults = MutableStateFlow<List<CityResult>>(emptyList())
    val searchResults: StateFlow<List<CityResult>> = _searchResults

    init {
        viewModelScope.launch {
            delay(100)
            loadInitialConfig()
        }
        setupSearchDebounce()
    }

    fun onEvent(event: WallpaperEvent){
        when(event){
            WallpaperEvent.OnApplyWallpaper -> {
                applyWallpaper()
            }


            is WallpaperEvent.OnChangePack -> changePack(event.packId, event.direction)

            WallpaperEvent.OnLoadInitialConfig -> loadInitialConfig()

            is WallpaperEvent.OnRenamePack -> renamePack(event.newName)

            is WallpaperEvent.OnSearchQueryChanged -> onSearchQueryChanged(event.newQuery)

            is WallpaperEvent.OnSelectCity -> selectCity(event.city)

            is WallpaperEvent.OnToggleWeather -> toggleWeatherEnabled(event.weather)

            is WallpaperEvent.RequestExactAlarmPermission -> requestExactAlarmPermission(event.context)

            is WallpaperEvent.SetDailyWallpaper -> setDailyWallpaper(event.context, event.dayName, event.uri, event.target)

            is WallpaperEvent.SetFixedTimeWallpaper -> setFixedTimeWallpaper(event.context, event.time, event.uri, event.target)

            is WallpaperEvent.SetWallpaperRule -> setWallpaperRule(
                event.weather, 
                event.timeOfDay, 
                event.wallpaperUri, 
                event.target, 
                event.scaleMode,
                event.cropX,
                event.cropY,
                event.cropScale
            )

            WallpaperEvent.OnAddNewPack -> addNewPack()

            WallpaperEvent.OnToggleWeatherFeature -> toggleWeatherEnabled()

            is WallpaperEvent.OnDeletePack -> deletePack(event.packId)

            is WallpaperEvent.OnSelectFromPackManager -> selectPackFromManager(event.packId)

            is WallpaperEvent.OnDeleteDayRule -> deleteDailyWallpaper(event.dayName)

            is WallpaperEvent.OnDeleteFixedTimeRule -> deleteFixedTimeWallpaper(event.context,event.time)

            is WallpaperEvent.SetTemperatureRule -> setTemperatureRule(event.tempRange, event.timeOfDay, event.uri, event.target)

            is WallpaperEvent.OnDeleteTemperatureRule -> deleteTemperatureRule(event.tempRange, event.timeOfDay, event.target)

            is WallpaperEvent.UpdateScaleMode -> updateScaleMode(event.mode)

            is WallpaperEvent.OnConfirmFirstTime -> confirmFirstTimeApply()

            is WallpaperEvent.OnDismissFirstTimeDialog -> onDismissFirstTimeDialog()

            is WallpaperEvent.OnToggleGps -> toggleGps(event.enabled)

            WallpaperEvent.OnManualRefresh -> onManualRefresh()

            WallpaperEvent.ClearMessages -> clearMessages()

            WallpaperEvent.OnDismissRatingDialog -> onDismissRatingDialog()

            is WallpaperEvent.OnRateApp -> onRateApp(event.stars)

            WallpaperEvent.OnFeedbackClicked -> onFeedbackClicked()

            is WallpaperEvent.OnSetDarkModePref -> setDarkModePref(event.pref)

            is WallpaperEvent.OnChangeAccentColor -> changeAccentColor(event.color)

            is WallpaperEvent.OnToggleAmoledMode -> toggleAmoledMode(event.enabled)

            is WallpaperEvent.OnToggleReduceAnimations -> toggleReduceAnimations(event.enabled)

            is WallpaperEvent.OnToggleHaptics -> toggleHaptics(event.enabled)

            is WallpaperEvent.OnToggleSound -> toggleSound(event.enabled)

            is WallpaperEvent.OnToggleWallpaperBackground -> toggleWallpaperBackground(event.enabled)

            is WallpaperEvent.OnRevertWallpaper -> revertWallpaper(event.uri)

            WallpaperEvent.OnClearWallpaperHistory -> clearWallpaperHistory()

            WallpaperEvent.OnUndoWallpaper -> undoWallpaper()

            WallpaperEvent.OnClearPendingUndo -> clearPendingUndo()

            WallpaperEvent.OnDismissLiveWallpaperPrompt ->
                _uiState.update { it.copy(showLiveWallpaperPrompt = false) }

            WallpaperEvent.OnCleanupVideos -> cleanupVideos()

            is WallpaperEvent.OnClearRuleCategory -> clearRules(event.category)
        }
    }

    private fun clearMessages() {
        _uiState.update { it.copy(error = null, successMessage = null) }
    }

    private fun onManualRefresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            applyDynamicWallpaperUseCase()
            loadInitialConfig()
        }
    }

    private fun toggleGps(enabled: Boolean) {
        _uiState.update { it.copy(useGps = enabled) }
        viewModelScope.launch {
            locationRepository.setUseGps(enabled)
            if (enabled) {
                _searchQuery.value = ""
                _searchResults.value = emptyList()
                applyDynamicWallpaperUseCase()
            }
        }
    }

    private fun setDarkModePref(pref: Boolean?) {
        _uiState.update { it.copy(darkModePref = pref) }
        themeManager.setDarkModePref(pref)
        viewModelScope.launch {
            preferencesRepository.setDarkModePref(pref)
        }
    }

    private fun changeAccentColor(color: String?) {
        _uiState.update { it.copy(accentColor = color) }
        themeManager.setAccentColor(color)
        viewModelScope.launch {
            preferencesRepository.setAccentColor(color)
        }
    }

    private fun toggleAmoledMode(enabled: Boolean) {
        _uiState.update { it.copy(amoledMode = enabled) }
        themeManager.setAmoledMode(enabled)
        viewModelScope.launch {
            preferencesRepository.setAmoledMode(enabled)
        }
    }

    private fun toggleReduceAnimations(enabled: Boolean) {
        _uiState.update { it.copy(reduceAnimations = enabled) }
        themeManager.setReduceAnimations(enabled)
        viewModelScope.launch {
            preferencesRepository.setReduceAnimations(enabled)
        }
    }

    private fun toggleHaptics(enabled: Boolean) {
        _uiState.update { it.copy(hapticsEnabled = enabled) }
        themeManager.setHapticsEnabled(enabled)
        viewModelScope.launch {
            preferencesRepository.setHapticsEnabled(enabled)
        }
    }

    private fun toggleSound(enabled: Boolean) {
        _uiState.update { it.copy(soundEnabled = enabled) }
        viewModelScope.launch {
            preferencesRepository.setSoundEnabled(enabled)
        }
    }

    private fun toggleWallpaperBackground(enabled: Boolean) {
        _uiState.update { it.copy(useWallpaperBackground = enabled) }
        viewModelScope.launch {
            preferencesRepository.setUseWallpaperBackground(enabled)
        }
    }

    private fun revertWallpaper(uri: String) {
        viewModelScope.launch {
            val state = _uiState.value
            var appliedUri: String = uri
            _uiState.update { it.copy(isLoading = true, error = null, successMessage = null) }

            runCatching {
                if (isVideoUri(uri)) {
                    // Undo to a video: hand it to the live wallpaper service
                    // instead of WallpaperManager (which would replace the live
                    // wallpaper). Copy content:// sources to internal storage
                    // first so the service can play them.
                    val videoPath = ensureLocalVideoForUndo(uri)
                    preferencesRepository.setLiveVideoPath(videoPath)
                    preferencesRepository.setLiveVideoEnabled(true)
                    preferencesRepository.setLiveVideoManual(true)
                    preferencesRepository.setLiveStaticPath(null)
                    LiveTargetStore.write(context, LiveTarget(isVideo = true, path = videoPath))
                    appliedUri = videoPath
                    preferencesRepository.saveLastAppliedWallpaper(videoPath)
                    preferencesRepository.addWallpaperHistoryEntry(videoPath, state.currentWeather, System.currentTimeMillis())
                    preferencesRepository.recordPackChange(state.activePackId)
                    com.andyl.iris.ui.components.openLiveWallpaperPicker(context)
                } else {
                    val resolved = wallpaperRepository.applyWallpaper(
                        wallpaperId = WallpaperId(uri),
                        scaleMode = state.scaleMode,
                        target = 3
                    ).getOrThrow()
                    preferencesRepository.setLiveVideoManual(false)
                    appliedUri = resolved
                    preferencesRepository.saveLastAppliedWallpaper(resolved)
                    preferencesRepository.addWallpaperHistoryEntry(resolved, state.currentWeather, System.currentTimeMillis())
                    preferencesRepository.recordPackChange(state.activePackId)
                }
                preferencesRepository.getWallpaperHistory()
            }.onSuccess { history ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isApplied = true,
                        lastAppliedWallpaper = appliedUri,
                        wallpaperHistory = history,
                        successMessage = "Wallpaper restored!"
                    )
                }
            }.onFailure { t ->
                if (t !is kotlinx.coroutines.CancellationException) {
                    _uiState.update { it.copy(isLoading = false, error = t.message ?: "Failed to restore wallpaper") }
                }
            }
        }
    }

    private suspend fun ensureLocalVideoForUndo(rawUri: String): String {
        if (!rawUri.startsWith("content://")) return rawUri
        return try {
            VideoStorage.copyPickedVideo(
                context,
                android.net.Uri.parse(rawUri),
                "local"
            ) ?: rawUri
        } catch (e: Exception) {
            Log.e("SearchVM", "ensureLocalVideoForUndo failed", e)
            rawUri
        }
    }

    private fun clearWallpaperHistory() {
        viewModelScope.launch {
            runCatching { preferencesRepository.clearWallpaperHistory() }
                .onSuccess { _uiState.update { it.copy(wallpaperHistory = emptyList()) } }
        }
    }

    private fun clearPendingUndo() {
        _uiState.update { it.copy(pendingUndoUri = null) }
    }

    private fun undoWallpaper() {
        val undoUri = _uiState.value.pendingUndoUri ?: return
        _uiState.update { it.copy(pendingUndoUri = null) }
        revertWallpaper(undoUri)
    }

    private fun updateScaleMode(mode: ScaleMode) {
        _uiState.update { it.copy(scaleMode = mode) }
        viewModelScope.launch {
            saveCurrentConfigToRepo()
            if (_uiState.value.editingPackId == _uiState.value.activePackId) {
                applyDynamicWallpaperUseCase(_uiState.value.activePackId)
            }
        }
    }

    private fun confirmFirstTimeApply() {
        viewModelScope.launch {
            changeFirstTimeKeyUseCase()
            _uiState.update { it.copy(
                showFirstTimeDialog = false,
                isFirstTimeGlobal = false
            ) }
            applyWallpaper()
        }
    }

    private fun onDismissFirstTimeDialog(){
        _uiState.update { it.copy(showFirstTimeDialog = false) }
    }

    private fun loadSavedCityName() {
        viewModelScope.launch {
            val name = locationRepository.getSavedCityName() ?: ""
            _searchQuery.value = name
        }
    }

    fun onSearchQueryChanged(newQuery: String) {
        _searchQuery.value = newQuery
        if (newQuery.length <= 2) {
            _searchResults.value = emptyList()
            _uiState.update { it.copy(isSearchingCity = false) }
        }
    }
    private fun setupSearchDebounce() {
        viewModelScope.launch {
            _searchQuery
                .debounce(800)
                .filter { it.length > 2 }
                .collectLatest { query ->
                    Log.d("IRIS_VM", "Searching city for: $query")
                    _uiState.update { it.copy(isSearchingCity = true) }
                    runCatching { locationRepository.searchCity(query) }
                        .onSuccess { 
                            Log.d("IRIS_VM", "Found ${it.size} cities")
                            _searchResults.value = it 
                            _uiState.update { it.copy(isSearchingCity = false) }
                        }
                        .onFailure { 
                            Log.e("IRIS_VM", "City search failed", it)
                            _searchResults.value = emptyList() 
                            _uiState.update { it.copy(isSearchingCity = false, error = "City search failed. Check your connection.") }
                        }
                }
        }
    }

    private fun selectCity(city: CityResult) {
        viewModelScope.launch {
            runCatching {
                locationRepository.saveSelectedCity(city)
                _searchResults.value = emptyList()
                _searchQuery.value = city.name
                _uiState.update { it.copy(isApplied = true, useGps = false) }
                applyDynamicWallpaperUseCase()
            }.onFailure { e ->
                Log.e("WallpaperVM", "Error al guardar ciudad: ${e.message}")
            }
        }
    }

    private var applyJob: kotlinx.coroutines.Job? = null
    private var liveWallpaperPromptShown = false

    private fun applyWallpaper() {
        val state = _uiState.value

        if (state.isFirstTimeGlobal) {
            _uiState.update { it.copy(showFirstTimeDialog = true) }
            return
        }

        applyJob?.cancel()
        applyJob = viewModelScope.launch {
            val currentEditingId = state.editingPackId
            _uiState.update { it.copy(isLoading = true, error = null, successMessage = null) }

            val previousUri = preferencesRepository.getLastAppliedWallpaper()

            runCatching {
                // Save directly instead of launch/join to avoid coroutine overhead
                val config = WallpaperConfig(
                    id = state.editingPackId,
                    name = state.packName,
                    updateIntervalMinutes = preferencesRepository.getUpdateIntervalMinutes(),
                    rules = state.rules.values.toList(),
                    dailyRules = state.dailyRules,
                    fixedTimeRules = state.fixedRules,
                    temperatureRules = state.temperatureRules,
                    enabledWeathers = state.enabledWeathers,
                    activePackId = state.activePackId,
                    scaleMode = state.scaleMode
                )
                setWallpaperRuleUseCase(config)
                
                changeActivePackUseCase(currentEditingId)
                applyDynamicWallpaperUseCase(currentEditingId)
                
                // Track success for rating strategy
                preferencesRepository.incrementAppSuccessCount()
                preferencesRepository.recordChange(_uiState.value.currentWeather)
                preferencesRepository.recordPackChange(currentEditingId)
                checkRatingCondition()
                preferencesRepository.getWallpaperHistory()
            }
                .onSuccess { history ->
                    val newUri = preferencesRepository.getLastAppliedWallpaper()
                    val canUndo = previousUri != null && previousUri != newUri
                    val shouldPromptLive = !liveWallpaperPromptShown &&
                        !isIrisLiveWallpaperActive(context) &&
                        isAnimatedOrVideo(context, newUri)
                    if (shouldPromptLive) liveWallpaperPromptShown = true
                    _uiState.update { s ->
                        val updatedPacks = s.availablePacks.map {
                            it.copy(isActive = it.id == currentEditingId)
                        }
                        s.copy(
                            isLoading = false,
                            isApplied = true,
                            activePackId = currentEditingId,
                            availablePacks = updatedPacks,
                            wallpaperHistory = history,
                            pendingUndoUri = if (canUndo) previousUri else null,
                            successMessage = if (canUndo) null else "Changes applied successfully!",
                            showLiveWallpaperPrompt = shouldPromptLive
                        )
                    }
                }
                .onFailure { t ->
                    if (t !is kotlinx.coroutines.CancellationException) {
                        _uiState.update { it.copy(isLoading = false, error = t.message ?: "Failed to apply changes") }
                    }
                }
        }
    }

    private fun clearRules(category: String) {
        when (category) {
            "weather" -> _uiState.update { it.copy(rules = emptyMap()) }
            "daily" -> _uiState.update { it.copy(dailyRules = emptyMap()) }
            "fixed" -> {
                _uiState.value.fixedRules.keys.forEach {
                    AlarmHelper.cancelFixedTimeAlarm(context, it, _uiState.value.editingPackId)
                }
                _uiState.update { it.copy(fixedRules = emptyMap()) }
            }
            "temperature" -> _uiState.update { it.copy(temperatureRules = emptyMap()) }
        }
        saveCurrentConfigToRepo()
    }

    private fun cleanupVideos() {
        viewModelScope.launch {
            runCatching {
                val referenced = preferencesRepository.getReferencedMediaPaths()
                val keep = buildSet {
                    preferencesRepository.getLiveVideoPath()?.let { add(it) }
                    LiveTargetStore.read(context)?.path?.let { add(it) }
                }
                VideoStorage.cleanupUnreferenced(
                    context,
                    referencedPaths = referenced,
                    keepPaths = keep,
                    maxAgeMs = 0L
                )
                val (bytes, files) = VideoStorage.usage(context)
                _uiState.update {
                    it.copy(
                        liveVideoBytes = bytes,
                        liveVideoFileCount = files,
                        successMessage = context.getString(R.string.video_cleanup_done)
                    )
                }
            }.onFailure { e ->
                _uiState.update { it.copy(error = e.message ?: "Failed to clean videos") }
            }
        }
    }

    private fun loadInitialConfig() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            runCatching {
                val allPacks = getAllPacksUseCase()
                val activeId = allPacks.find { it.isActive }?.id ?: "1"
                val config = getWallpaperConfigUseCase(activeId)
                val isFirstTime = getFirstTimeKeyUseCase()
                val useGps = locationRepository.shouldUseGps()
                val lastWeather = preferencesRepository.getLastWeather()
                val lastTimeRaw = preferencesRepository.getLastUpdateTime()
                val darkMode = themeManager.darkModePref.value
                val accent = themeManager.accentColor.value
                val amoled = themeManager.amoledMode.value
                val reduceAnimations = themeManager.reduceAnimations.value
                val haptics = themeManager.hapticsEnabled.value
                val sound = preferencesRepository.getSoundEnabled()
                val wallpaperBackground = preferencesRepository.getUseWallpaperBackground()
                val lastAppliedWallpaper = preferencesRepository.getLastAppliedWallpaper()
                val wallpaperHistory = preferencesRepository.getWallpaperHistory()
                val (videoBytes, videoFiles) = VideoStorage.usage(context)
                
                val updateIntervalMinutes = preferencesRepository.getUpdateIntervalMinutes()
                val formatter = DateTimeFormatter.ofPattern("HH:mm")
                val lastTimeFormatted = if (lastTimeRaw > 0) {
                    val dt = Instant.ofEpochMilli(lastTimeRaw).atZone(ZoneId.systemDefault()).toLocalDateTime()
                    dt.format(formatter)
                } else "Never"

                val nextTimeFormatted = if (lastTimeRaw > 0 && updateIntervalMinutes > 0) {
                    val nextInstant = Instant.ofEpochMilli(lastTimeRaw)
                        .plusSeconds(updateIntervalMinutes * 60L)
                    val dt = nextInstant.atZone(ZoneId.systemDefault()).toLocalDateTime()
                    dt.format(formatter)
                } else if (updateIntervalMinutes <= 0) {
                    "Never"
                } else "Pending"

                val rulesMap = config.rules
                    .filter { it.wallpaperId.value.isNotEmpty() }
                    .associateBy { formatKey(it.weather, it.timeOfDay, it.target) }

                object {
                    val packs = allPacks
                    val conf = config
                    val rules = rulesMap
                    val firstTime = isFirstTime
                    val gps = useGps
                    val weather = lastWeather
                    val updateTime = lastTimeFormatted
                    val nextTimeFormatted = nextTimeFormatted
                    val darkMode = darkMode
                    val accent = accent
                    val amoled = amoled
                    val reduceAnimations = reduceAnimations
                    val haptics = haptics
                    val sound = sound
                    val wallpaperBackground = wallpaperBackground
                    val lastAppliedWallpaper = lastAppliedWallpaper
                    val wallpaperHistory = wallpaperHistory
                    val videoBytes = videoBytes
                    val videoFiles = videoFiles
                }
            }.onSuccess { data ->
                refreshFeaturedPacks()

                _uiState.update { it.copy(
                    availablePacks = data.packs,
                    rules = data.rules,
                    packName = data.conf.name,
                    dailyRules = data.conf.dailyRules,
                    fixedRules = data.conf.fixedTimeRules,
                    temperatureRules = data.conf.temperatureRules,
                    enabledWeathers = data.conf.enabledWeathers,
                    activePackId = data.conf.activePackId,
                    editingPackId = data.conf.activePackId,
                    isLoading = false,
                    scaleMode = data.conf.scaleMode,
                    isFirstTimeGlobal = data.firstTime,
                    showFirstTimeDialog = false,
                    useGps = data.gps,
                    currentWeather = data.weather,
                    lastUpdateTime = data.updateTime,
                    nextUpdateTime = data.nextTimeFormatted,
                    darkModePref = data.darkMode,
                    accentColor = data.accent,
                    amoledMode = data.amoled,
                    reduceAnimations = data.reduceAnimations,
                    hapticsEnabled = data.haptics,
                    soundEnabled = data.sound,
                    useWallpaperBackground = data.wallpaperBackground,
                    lastAppliedWallpaper = data.lastAppliedWallpaper,
                    wallpaperHistory = data.wallpaperHistory,
                    liveVideoBytes = data.videoBytes,
                    liveVideoFileCount = data.videoFiles,
                    isWeatherFeatureEnabled = data.conf.enabledWeathers.isNotEmpty()
                ) }
                
                if (!data.gps) {
                    loadSavedCityName()
                }
            }.onFailure { t ->
                _uiState.update { it.copy(isLoading = false, error = t.message) }
            }
        }
    }

    private fun changePack(packId: String, direction: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, editingPackId = packId, slideDirection = direction) }

            runCatching { getWallpaperConfigUseCase(packId) }
                .onSuccess { config ->
                    val rulesMap = config.rules
                        .filter { it.wallpaperId.value.isNotEmpty() }
                        .associateBy { formatKey(it.weather, it.timeOfDay, it.target) }

                    _uiState.update { it.copy(
                        rules = rulesMap,
                        packName = config.name,
                        dailyRules = config.dailyRules,
                        fixedRules = config.fixedTimeRules,
                        temperatureRules = config.temperatureRules,
                        enabledWeathers = config.enabledWeathers,
                        isLoading = false,
                        error = null,
                        scaleMode = config.scaleMode,
                        isWeatherFeatureEnabled = config.enabledWeathers.isNotEmpty()
                    ) }
                }
                .onFailure { t ->
                    _uiState.update { it.copy(isLoading = false, error = t.message) }
                }
        }
    }

    private suspend fun refreshFeaturedPacks() {
        val freePacks = PredefinedPacks.packs.filter { !it.isPremium }
        val dayId = preferencesRepository.getFeaturedPackId("day")
        val monthId = preferencesRepository.getFeaturedPackId("month")
        val yearId = preferencesRepository.getFeaturedPackId("year")
        _uiState.update {
            it.copy(
                packOfDay = freePacks.find { p -> p.id == dayId },
                packOfMonth = freePacks.find { p -> p.id == monthId },
                packOfYear = freePacks.find { p -> p.id == yearId }
            )
        }
    }

    fun loadFeaturedPacks() {
        viewModelScope.launch {
            preferencesRepository.refreshFeaturedPacks()
            refreshFeaturedPacks()
        }
    }

    private fun addNewPack() {
        viewModelScope.launch {
            runCatching {
                    addPackUseCase()
            }.onSuccess { updatedPacks ->
                _uiState.update { it.copy(
                    availablePacks = updatedPacks,
                    editingPackId = updatedPacks.last().id
                )}
                onEvent(WallpaperEvent.OnChangePack(updatedPacks.last().id, 1))
            }.onFailure { e ->
                _uiState.update { it.copy(error = e.message) }
            }
        }
    }

    private fun deletePack(packId: String) {
        viewModelScope.launch {
            runCatching {
                val config = preferencesRepository.getWallpaperConfig(packId)
                config.fixedTimeRules.keys.forEach {
                    AlarmHelper.cancelFixedTimeAlarm(context, it, packId)
                }
                deletePackUseCase(packId)
                getAllPacksUseCase()
            }.onSuccess { updatedPacks ->
                val nextPackToEdit = if (packId == _uiState.value.editingPackId) {
                    updatedPacks.first().id
                } else {
                    _uiState.value.editingPackId
                }
                val newActive = updatedPacks.firstOrNull { it.isActive }?.id
                val deletedWasActive = packId == _uiState.value.activePackId
                _uiState.update {
                    it.copy(
                        availablePacks = updatedPacks,
                        activePackId = newActive ?: it.activePackId
                    )
                }
                onEvent(WallpaperEvent.OnChangePack(nextPackToEdit, 1))
                if (deletedWasActive) {
                    // Deleting the active pack switches the repository's active
                    // pack; apply its rules so the old pack's wallpaper doesn't
                    // remain on screen until the next scheduled update.
                    applyDynamicWallpaperUseCase()
                }

            }.onFailure { e ->
                _uiState.update { it.copy(error = e.message) }
            }
        }
    }

    private fun renamePack(newName: String) {
        _uiState.update { state ->
            val updatedPacks = state.availablePacks.map {
                if (it.id == state.editingPackId) it.copy(name = newName) else it
            }
            state.copy(
                packName = newName,
                availablePacks = updatedPacks
            )
        }
        saveCurrentConfigToRepo()
    }

    private fun toggleWeatherEnabled(weather: Weather) {
        _uiState.update { currentState ->
            val newEnabled = if (currentState.enabledWeathers.contains(weather)) {
                currentState.enabledWeathers - weather
            } else {
                currentState.enabledWeathers + weather
            }
            currentState.copy(enabledWeathers = newEnabled)
        }
        saveCurrentConfigToRepo()
    }

    private fun selectPackFromManager(packId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }

            runCatching {
                getWallpaperConfigUseCase(packId)
            }.onSuccess { config ->
                val rulesMap = config.rules
                    .filter { it.wallpaperId.value.isNotEmpty() }
                    .associateBy { formatKey(it.weather, it.timeOfDay, it.target) }

                _uiState.update { it.copy(
                    rules = rulesMap,
                    packName = config.name,
                    editingPackId = packId,
                    dailyRules = config.dailyRules,
                    fixedRules = config.fixedTimeRules,
                    temperatureRules = config.temperatureRules,
                    enabledWeathers = config.enabledWeathers,
                    isLoading = false,
                    scaleMode = config.scaleMode,
                    isWeatherFeatureEnabled = config.enabledWeathers.isNotEmpty()
                ) }
            }.onFailure { t ->
                _uiState.update { it.copy(isLoading = false, error = t.message) }
            }
        }
    }

    private fun saveCurrentConfigToRepo() = viewModelScope.launch {
        val state = _uiState.value
        if (state.editingPackId == state.activePackId) {
            // Editing rules for the active pack means dynamic mode takes over
            // from a manually picked video.
            preferencesRepository.setLiveVideoManual(false)
        }
        val config = WallpaperConfig(
            id = state.editingPackId,
            name = state.packName,
            updateIntervalMinutes = preferencesRepository.getUpdateIntervalMinutes(),
            rules = state.rules.values.toList(),
            dailyRules = state.dailyRules,
            fixedTimeRules = state.fixedRules,
            temperatureRules = state.temperatureRules,
            enabledWeathers = state.enabledWeathers,
            activePackId = state.activePackId,
            scaleMode = state.scaleMode
        )
        setWallpaperRuleUseCase(config)
    }
    private fun formatKey(weather: Weather, time: TimeOfDay, target: Int) =
        "${weather.toKey()} - $time - $target"

    private fun setDailyWallpaper(context: Context, dayName: String, uri: String, target: Int) {
        _uiState.update { currentState ->
            val newDailyRules = currentState.dailyRules.toMutableMap()

            if (target == 3) {
                newDailyRules.remove("$dayName-1")
                newDailyRules.remove("$dayName-2")
                newDailyRules[dayName] = uri
            } else {
                newDailyRules.remove(dayName)
                newDailyRules["$dayName-$target"] = uri
            }

            currentState.copy(dailyRules = newDailyRules)
        }
        syncLiveVideoState(uri)
        saveCurrentConfigToRepo()
        
        // Ensure midnight refresh is scheduled if we have daily rules
        AlarmHelper.scheduleMidnightRefresh(context)
        
        val state = _uiState.value
        if (state.editingPackId == state.activePackId) {
            applyWallpaper()
        }
    }

    private fun setFixedTimeWallpaper(context: Context, timeBase: String, uri: String, target: Int) {
        _uiState.update { currentState ->
            val newFixedRules = currentState.fixedRules.toMutableMap()

            if (target == 3) {
                newFixedRules.remove("$timeBase-1")
                newFixedRules.remove("$timeBase-2")
                newFixedRules[timeBase] = uri
            } else {
                newFixedRules.remove(timeBase)
                newFixedRules["$timeBase-$target"] = uri
            }

            currentState.copy(fixedRules = newFixedRules)
        }

        syncLiveVideoState(uri)
        saveCurrentConfigToRepo()

        AlarmHelper.scheduleFixedTimeAlarm(context, timeBase, _uiState.value.editingPackId)
        
        val state = _uiState.value
        if (state.editingPackId == state.activePackId) {
            applyWallpaper()
        }
    }

    private fun setTemperatureRule(tempRange: String, timeOfDay: String, uri: String, target: Int) {
        _uiState.update { currentState ->
            val newTempRules = currentState.temperatureRules.toMutableMap()
            val baseKey = "$tempRange-$timeOfDay"

            if (target == 3) {
                newTempRules.remove("$baseKey-1")
                newTempRules.remove("$baseKey-2")
                newTempRules[baseKey] = uri
            } else {
                newTempRules.remove(baseKey)
                newTempRules["$baseKey-$target"] = uri
            }

            currentState.copy(temperatureRules = newTempRules)
        }

        syncLiveVideoState(uri)
        saveCurrentConfigToRepo()

        val state = _uiState.value
        if (state.editingPackId == state.activePackId) {
            applyWallpaper()
        }
    }

    private fun deleteTemperatureRule(tempRange: String, timeOfDay: String, target: Int) {
        val baseKey = "$tempRange-$timeOfDay"
        val key = if (target == 3) baseKey else "$baseKey-$target"
        _uiState.update { currentState ->
            val newTempRules = currentState.temperatureRules.toMutableMap()
            newTempRules.remove(key)
            currentState.copy(temperatureRules = newTempRules)
        }
        saveCurrentConfigToRepo()
    }

    private fun deleteFixedTimeWallpaper(context: Context, timeKey: String) {
        _uiState.update { currentState ->
            val newFixedRules = currentState.fixedRules.toMutableMap()
            newFixedRules.remove(timeKey)
            currentState.copy(fixedRules = newFixedRules)
        }

        saveCurrentConfigToRepo()

        // The alarm is shared by the time, not by target. Only cancel it when
        // no other rule (both/home/lock) remains for that same time.
        val timeForAlarm = timeKey.substringBefore('-')
        val stillScheduled = _uiState.value.fixedRules.keys.any {
            it == timeForAlarm || it.startsWith("$timeForAlarm-")
        }
        if (!stillScheduled) {
            AlarmHelper.cancelFixedTimeAlarm(context, timeForAlarm, _uiState.value.editingPackId)
        }
    }

    private fun deleteDailyWallpaper(dayName: String) {
        _uiState.update { currentState ->
            val newDailyRules = currentState.dailyRules.toMutableMap()
            newDailyRules.remove(dayName)
            currentState.copy(dailyRules = newDailyRules)
        }
        saveCurrentConfigToRepo()
    }

    fun setWallpaperRule(
        weather: Weather, 
        timeOfDay: TimeOfDay, 
        wallpaperUri: String, 
        target: Int = 3, 
        scaleMode: ScaleMode? = null,
        cropX: Float? = null,
        cropY: Float? = null,
        cropScale: Float? = null
    ) {
        _uiState.update { currentState ->
            val newRules = currentState.rules.toMutableMap()
            if (target == 3) {
                newRules.remove(formatKey(weather, timeOfDay, 1))
                newRules.remove(formatKey(weather, timeOfDay, 2))
            } else {
                newRules.remove(formatKey(weather, timeOfDay, 3))
            }

            val newRule = WallpaperRule(
                weather = weather,
                timeOfDay = timeOfDay,
                wallpaperId = WallpaperId(wallpaperUri),
                target = target,
                scaleMode = scaleMode ?: currentState.scaleMode,
                cropX = cropX,
                cropY = cropY,
                cropScale = cropScale
            )

            newRules[formatKey(weather, timeOfDay, target)] = newRule
            currentState.copy(
                rules = newRules,
                scaleMode = scaleMode ?: currentState.scaleMode
            )
        }
        syncLiveVideoState(wallpaperUri)
        saveCurrentConfigToRepo()
        
        val state = _uiState.value
        if (state.editingPackId == state.activePackId) {
            applyWallpaper()
        }
    }

    private fun syncLiveVideoState(uri: String) {
        viewModelScope.launch {
            if (isVideoUri(uri)) {
                preferencesRepository.setLiveVideoEnabled(true)
            } else {
                preferencesRepository.setLiveVideoEnabled(false)
            }
        }
    }

    private fun requestExactAlarmPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!alarmManager.canScheduleExactAlarms()) {
                val intent = Intent().apply {
                    action = android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
                    data = android.net.Uri.fromParts("package", context.packageName, null)
                }
                context.startActivity(intent)
            }
        }
    }

    private fun toggleWeatherEnabled(){
        _uiState.update { curretState ->
            curretState.copy(isWeatherFeatureEnabled = !curretState.isWeatherFeatureEnabled)
        }
    }

    private fun onDismissRatingDialog() {
        _uiState.update { it.copy(showRatingDialog = false) }
        viewModelScope.launch {
            // If they dismiss, we can either never show again or wait more.
            // Let's mark as rated so we don't annoy them, or we could just reset the counter.
            preferencesRepository.setRated(true)
        }
    }

    private fun onRateApp(stars: Int) {
        _uiState.update { it.copy(showRatingDialog = false) }
        viewModelScope.launch {
            preferencesRepository.setRated(true)
        }
    }

    private fun onFeedbackClicked() {
        viewModelScope.launch {
            val hasRated = preferencesRepository.hasRated()
            if (hasRated) {
                // If already rated, we could trigger a success message or just let the UI handle the email.
                // But the user wants it to open email if already rated.
                // Since ViewModel shouldn't open intents directly, we can use a side effect or a state.
                _uiState.update { it.copy(successMessage = "Opening feedback email...") }
            } else {
                _uiState.update { it.copy(showRatingDialog = true) }
            }
        }
    }

    private fun checkRatingCondition() {
        viewModelScope.launch {
            val hasRated = preferencesRepository.hasRated()
            val successCount = preferencesRepository.getAppSuccessCount()
            
            // Show dialog after 3 successful applications
            if (!hasRated && successCount >= 3) {
                _uiState.update { it.copy(showRatingDialog = true) }
            }
        }
    }
}
