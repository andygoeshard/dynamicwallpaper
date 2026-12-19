package com.andyl.iris.ui.searchscreen

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andyl.iris.R
import com.andyl.iris.domain.model.ImageResult
import com.andyl.iris.domain.usecase.contract.InstallMode
import com.andyl.iris.domain.repository.PremiumRepository
import com.andyl.iris.ui.searchscreen.components.DownloadStatusSection
import com.andyl.iris.ui.searchscreen.components.LocalImageThumbnail
import com.andyl.iris.ui.searchscreen.components.PackDetailList
import com.andyl.iris.ui.searchscreen.components.SuggestedPacksList
import com.andyl.iris.ui.searchscreen.components.WallpaperSearchResultItem
import com.andyl.iris.ui.searchscreen.components.WallpaperDetailSheet
import com.andyl.iris.ui.components.CyberpunkBox
import com.andyl.iris.ui.components.LocalVideosSection
import com.andyl.iris.ui.theme.LocalReduceAnimations
import com.andyl.iris.ui.components.CyberpunkLoadingBar
import com.andyl.iris.ui.components.PremiumUpsellSheet
import coil.compose.AsyncImage
import com.andyl.iris.billing.BillingManager
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

import com.andyl.iris.domain.model.DownloadStatus
import com.andyl.iris.domain.model.DownloadTask
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    viewModel: SearchViewModel = koinViewModel(),
    onNavigateHome: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsState()
    val wallpaperState by viewModel.wallpaperViewModel.uiState.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val context = LocalContext.current
    val premiumRepository: PremiumRepository = koinInject()
    var showUpsellSheet by remember { mutableStateOf(false) }
    var previewImageUrl by remember { mutableStateOf<String?>(null) }
    var showReplaceConfirm by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Accordion state for pack of the day/month/year
    val packsListState = rememberLazyListState()
    var isDayExpanded by remember { mutableStateOf(true) }
    var isMonthExpanded by remember { mutableStateOf(true) }
    var isYearExpanded by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        viewModel.wallpaperViewModel.loadFeaturedPacks()
    }

    // No READ_MEDIA_* permissions: user gallery media is picked through the
    // Android system photo picker. The local grid only shows Iris-owned media.
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            try {
                context.contentResolver.takePersistableUriPermission(
                    it, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {
            }
            viewModel.selectImage(
                ImageResult(
                    id = it.toString(),
                    urlSmall = it.toString(),
                    urlFull = it.toString(),
                    provider = "local",
                    alt = "Local Image"
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshLocalImages()
    }

    LaunchedEffect(state.error, state.successMessage) {
        state.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessages()
        }
        state.successMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessages()
        }
    }

    // LOCAL BACK NAVIGATION MANAGEMENT
    BackHandler(enabled = previewImageUrl != null || state.selectedImage != null || searchQuery.isNotEmpty() || state.currentPack != null || state.activeSlot != null || state.showPackSelectionDialog || state.showInstallModeDialog || state.showDownloads) {
        if (previewImageUrl != null) {
            previewImageUrl = null
        } else if (state.selectedImage != null) {
            viewModel.selectImage(null)
        } else if (searchQuery.isNotEmpty()) {
            viewModel.onSearchQueryChanged("")
        } else if (state.showDownloads) {
            viewModel.toggleDownloads(false)
        } else if (state.showInstallModeDialog) {
            viewModel.dismissInstallMode()
        } else if (state.showPackSelectionDialog) {
            viewModel.dismissPackSelection()
        } else if (state.activeSlot != null) {
            viewModel.selectSlot(null) // Go back to slot list
        } else {
            viewModel.selectPack(null) // Go back to suggested packs
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surface,
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                // 1. TOP BAR & TABS
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (state.selectedImage != null) {
                                    viewModel.selectImage(null)
                                } else if (searchQuery.isNotEmpty()) {
                                    viewModel.onSearchQueryChanged("")
                                } else if (state.showDownloads) {
                                    viewModel.toggleDownloads(false)
                                } else if (state.showPackSelectionDialog) {
                                    viewModel.dismissPackSelection()
                                } else if (state.activeSlot != null) {
                                    viewModel.selectSlot(null)
                                } else if (state.currentPack != null) {
                                    viewModel.selectPack(null)
                                } else {
                                    onNavigateHome()
                                }
                            },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = {
                                    viewModel.onSearchQueryChanged(it)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = { 
                                    Text(
                                        stringResource(R.string.search_hint).uppercase(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                        letterSpacing = 1.sp
                                    ) 
                                },
                                leadingIcon = { 
                                    Icon(
                                        imageVector = Icons.Default.Search, 
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    ) 
                                },
                                trailingIcon = {
                                    AnimatedVisibility(
                                        visible = searchQuery.isNotEmpty(),
                                        enter = scaleIn() + fadeIn(),
                                        exit = scaleOut() + fadeOut()
                                    ) {
                                        IconButton(onClick = { 
                                            viewModel.onSearchQueryChanged("")
                                        }) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(28.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent,
                                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }

                        AnimatedVisibility(visible = state.downloadTasks.isNotEmpty()) {
                            IconButton(
                                onClick = { viewModel.toggleDownloads(!state.showDownloads) },
                                modifier = Modifier.padding(start = 4.dp)
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (state.downloadTasks.any { it.status is DownloadStatus.Downloading }) {
                                            Badge(containerColor = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (state.showDownloads) Icons.Default.Close else Icons.AutoMirrored.Filled.List,
                                        contentDescription = "Downloads",
                                        tint = if (state.showDownloads) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }

                    ScrollableTabRow(
                        selectedTabIndex = state.currentTab.coerceAtMost(2),
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.primary,
                        edgePadding = 16.dp,
                        divider = {},
                        indicator = { tabPositions ->
                            val current = state.currentTab.coerceAtMost(2)
                            TabRowDefaults.SecondaryIndicator(
                                Modifier.tabIndicatorOffset(tabPositions[current]),
                                color = MaterialTheme.colorScheme.primary,
                                height = 3.dp
                            )
                        }
                    ) {
                        Tab(
                            selected = state.currentTab == 0,
                            onClick = { 
                                viewModel.setTab(0) 
                                viewModel.onSearchQueryChanged("")
                            },
                            text = { Text(stringResource(R.string.tab_local), fontWeight = FontWeight.Bold) }
                        )
                        Tab(
                            selected = state.currentTab == 1,
                            onClick = { 
                                viewModel.setTab(1) 
                                viewModel.onSearchQueryChanged("")
                            },
                            text = { Text(stringResource(R.string.tab_favorites), fontWeight = FontWeight.Bold) }
                        )
                        Tab(
                            selected = state.currentTab == 2 || state.currentPack != null,
                            onClick = { 
                                viewModel.setTab(2) 
                                viewModel.onSearchQueryChanged("")
                                viewModel.selectPack(null)
                            },
                            text = { Text(stringResource(R.string.tab_packs), fontWeight = FontWeight.Bold) }
                        )
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    val reduceAnimations = LocalReduceAnimations.current
                    AnimatedContent(
                        targetState = when {
                            state.searchResults.isNotEmpty() -> 3 // Search results always take over
                            state.currentTab == 0 -> 0 // Local Gallery
                            state.currentTab == 1 -> 1 // Favorites
                            state.currentPack != null -> 4 // Pack detail logic
                            else -> 2 // Packs list
                        },
                        transitionSpec = {
                            if (reduceAnimations) {
                                (fadeIn(tween(0)) togetherWith fadeOut(tween(0))).using(SizeTransform(clip = false))
                            } else if (targetState > initialState) {
                                slideInHorizontally { it } + fadeIn() togetherWith slideOutHorizontally { -it } + fadeOut()
                            } else {
                                slideInHorizontally { -it } + fadeIn() togetherWith slideOutHorizontally { it } + fadeOut()
                            }.using(SizeTransform(clip = false))
                        },
                        label = "MainContent",
                        modifier = Modifier.fillMaxSize()
                    ) { target ->
                        when (target) {
                            0 -> { // LOCAL GALLERY
                                Column(modifier = Modifier.fillMaxSize()) {
                                    LocalVideosSection(
                                        onError = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                                        onVideoApplied = { videoPath ->
                                            viewModel.applyVideoToActiveSlot(context, videoPath)
                                        },
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                    )
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    OutlinedButton(
                                        onClick = {
                                            photoPicker.launch(
                                                PickVisualMediaRequest(
                                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                                )
                                            )
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.PhotoLibrary,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.local_pick_system_photo),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (state.localImages.isEmpty()) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(stringResource(R.string.no_images_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    } else {
                                        LazyVerticalGrid(
                                            columns = GridCells.Fixed(3),
                                            modifier = Modifier.fillMaxSize().weight(1f),
                                            contentPadding = PaddingValues(8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(state.localImages) { image ->
                                                Box(
                                                    modifier = Modifier
                                                        .aspectRatio(0.7f)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable {
                                                            if (image.isVideo) {
                                                                viewModel.applyLocalVideo(image, context)
                                                            } else {
                                                                viewModel.selectImage(image)
                                                            }
                                                        }
                                                ) {
                                                    LocalImageThumbnail(
                                                        image = image,
                                                        isFavorite = state.favorites.any { it.uri == image.urlFull },
                                                        onToggleFavorite = { viewModel.toggleFavorite(image) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            1 -> { // FAVORITES
                                if (state.favorites.isEmpty()) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(stringResource(R.string.no_favorites_yet), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                } else {
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(3),
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(state.favorites) { favorite ->
                                            val image = ImageResult(
                                                id = favorite.uri,
                                                urlSmall = favorite.thumbnailUrl ?: favorite.uri,
                                                urlFull = favorite.uri,
                                                provider = favorite.source,
                                                alt = null
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .aspectRatio(0.7f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { 
                                                        viewModel.selectImage(image)
                                                    }
                                            ) {
                                                LocalImageThumbnail(
                                                    image = image,
                                                    isFavorite = true,
                                                    onToggleFavorite = { viewModel.toggleFavorite(image) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            2 -> { // PACKS LIST
                                val heroes by viewModel.packHeroes.collectAsState()
                                SuggestedPacksList(
                                    heroes = heroes,
                                    premiumRepository = premiumRepository,
                                    onPackClick = { pack ->
                                        viewModel.selectPack(pack)
                                    },
                                    onUpsellClick = { showUpsellSheet = true },
                                    listState = packsListState,
                                    packOfDay = wallpaperState.packOfDay,
                                    packOfMonth = wallpaperState.packOfMonth,
                                    packOfYear = wallpaperState.packOfYear,
                                    isDayExpanded = isDayExpanded,
                                    isMonthExpanded = isMonthExpanded,
                                    isYearExpanded = isYearExpanded,
                                    onToggleDay = { isDayExpanded = !isDayExpanded },
                                    onToggleMonth = { isMonthExpanded = !isMonthExpanded },
                                    onToggleYear = { isYearExpanded = !isYearExpanded }
                                )
                            }

                            3 -> { // SEARCH RESULTS
                                Column(modifier = Modifier.fillMaxSize()) {
                                    state.activeSlot?.let {
                                        Surface(
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text(
                                                stringResource(com.andyl.iris.R.string.target_slot, it.label),
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }

                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(3),
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        items(state.searchResults) { image ->
                                            Box(
                                                modifier = Modifier
                                                    .aspectRatio(0.7f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { 
                                                        viewModel.selectImage(image)
                                                    }
                                            ) {
                                                LocalImageThumbnail(
                                                    image = image,
                                                    isFavorite = state.favorites.any { it.uri == image.urlFull },
                                                    onToggleFavorite = { viewModel.toggleFavorite(image) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            4 -> { // PACK DETAIL
                                val currentPack = state.currentPack
                                if (currentPack != null) {
                                    PackDetailList(
                                        pack = currentPack,
                                        rules = wallpaperState.rules,
                                        dailyRules = wallpaperState.dailyRules,
                                        fixedRules = wallpaperState.fixedRules,
                                        previewImages = state.previewImages,
                                        isLoading = state.isLoading,
                                        premiumRepository = premiumRepository,
                                        onSlotClick = { weather, time, dayName, fixedTime, label ->
                                            viewModel.selectSlot(WallpaperSlot(weather, time, dayName, fixedTime, label))
                                        },
                                        onDownloadFullPack = { pack ->
                                            viewModel.installPack(pack) {
                                                onNavigateHome()
                                            }
                                        },
                                        onLongPressInstall = {
                                            viewModel.onLongPressInstall()
                                        },
                                        onAddCustomTime = {
                                            val calendar = java.util.Calendar.getInstance()
                                            android.app.TimePickerDialog(context, { _, hour, minute ->
                                                val timeStr = String.format(java.util.Locale.ROOT, "%02d:%02d", hour, minute)
                                                viewModel.selectSlot(WallpaperSlot(null, null, null, timeStr, "Override: $timeStr"))
                                            }, calendar.get(java.util.Calendar.HOUR_OF_DAY), calendar.get(java.util.Calendar.MINUTE), true).show()
                                        },
                                        onUpsellClick = { showUpsellSheet = true },
                                        onImagePreview = { url -> previewImageUrl = url }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating Loading Bar at the bottom
            AnimatedVisibility(
                visible = state.isLoading,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 32.dp, start = 16.dp, end = 16.dp),
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                CyberpunkBox(
                    borderColor = MaterialTheme.colorScheme.primary,
                    useRounded = true,
                    modifier = Modifier.fillMaxWidth(0.9f)
                ) {
                    CyberpunkLoadingBar(
                        progress = null,
                        label = "SYNCING WITH CORE...",
                        barHeight = 6.dp,
                        useRounded = true
                    )
                }
            }

            if (state.showPackSelectionDialog) {
                AlertDialog(
                    onDismissRequest = { viewModel.dismissPackSelection() },
                    title = { Text(stringResource(R.string.select_target_pack), fontWeight = FontWeight.Black) },
                    text = {
                        LazyColumn(modifier = Modifier.padding(top = 8.dp)) {
                            items(state.availablePacks) { pack ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    onClick = { 
                                        viewModel.onTargetPackSelected(pack.id)
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                        }
                                        Spacer(Modifier.width(16.dp))
                                        Text(pack.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissPackSelection() }) {
                            Text(stringResource(R.string.cancel), color = MaterialTheme.colorScheme.error)
                        }
                    },
                    shape = RoundedCornerShape(32.dp),
                    containerColor = MaterialTheme.colorScheme.surface
                )
            }

            if (state.showInstallModeDialog) {
                AlertDialog(
                    onDismissRequest = { viewModel.dismissInstallMode() },
                    title = {
                        Text(
                            text = stringResource(R.string.install_mode_title),
                            fontWeight = FontWeight.Black
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = stringResource(R.string.install_mode_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    viewModel.confirmInstallMode(InstallMode.MERGE) {
                                        onNavigateHome()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text(
                                        text = stringResource(R.string.install_mode_merge),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(R.string.install_mode_merge_desc),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { showReplaceConfirm = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text(
                                        text = stringResource(R.string.install_mode_replace),
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = stringResource(R.string.install_mode_replace_desc),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { viewModel.dismissInstallMode() }) {
                            Text(stringResource(R.string.cancel), color = MaterialTheme.colorScheme.error)
                        }
                    },
                    shape = RoundedCornerShape(32.dp),
                    containerColor = MaterialTheme.colorScheme.surface
                )
            }

            if (showReplaceConfirm) {
                AlertDialog(
                    onDismissRequest = { showReplaceConfirm = false },
                    title = {
                        Text(
                            text = stringResource(R.string.replace_confirm_title),
                            fontWeight = FontWeight.Black
                        )
                    },
                    text = { Text(stringResource(R.string.replace_confirm_text)) },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showReplaceConfirm = false
                                viewModel.confirmInstallMode(InstallMode.REPLACE) {
                                    onNavigateHome()
                                }
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.replace_confirm_button),
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showReplaceConfirm = false }) {
                            Text(stringResource(R.string.cancel))
                        }
                    },
                    shape = RoundedCornerShape(28.dp),
                    containerColor = MaterialTheme.colorScheme.surface
                )
            }

            DownloadStatusSection(
                tasks = state.downloadTasks,
                showDownloads = state.showDownloads,
                onRemoveTask = { viewModel.removeDownloadTask(it) },
                onToggleShow = { viewModel.toggleDownloads(it) }
            )

            // Wallpaper Detail / Crop / Apply Overlay
            AnimatedVisibility(
                visible = state.selectedImage != null,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                state.selectedImage?.let { image ->
                    WallpaperDetailSheet(
                        image = image,
                        isFavorite = state.favorites.any { it.uri == image.urlFull },
                        isLoading = state.isLoading,
                        onToggleFavorite = { viewModel.toggleFavorite(image) },
                        onDismiss = { viewModel.selectImage(null) },
                        onConfirm = { _, target, scaleMode, cropX, cropY, cropScale ->
                            viewModel.confirmAndDownload(context, image, target, scaleMode, cropX, cropY, cropScale)
                            viewModel.selectImage(null)
                        }
                    )
                }
            }

            // Premium Upsell Sheet
            if (showUpsellSheet) {
                val billingManager = koinInject<BillingManager>()
                PremiumUpsellSheet(
                    billingManager = billingManager,
                    onDismiss = { showUpsellSheet = false }
                )
            }

            if (previewImageUrl != null) {
                Dialog(onDismissRequest = { previewImageUrl = null }) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                            .clickable { previewImageUrl = null },
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = previewImageUrl,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(16.dp)
                                .size(28.dp)
                                .clickable { previewImageUrl = null }
                        )
                    }
                }
            }
        }
    }
}
