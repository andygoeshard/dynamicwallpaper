package com.andyl.iris.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.andyl.iris.R
import com.andyl.iris.domain.model.Weather
import com.andyl.iris.ui.event.WallpaperEvent
import com.andyl.iris.ui.state.DynamicWallpaperUiState

@Composable
fun WeatherSection(
    state: DynamicWallpaperUiState,
    onEvent: (WallpaperEvent) -> Unit,
    onNavigateToSearch: (com.andyl.iris.domain.model.Weather?, com.andyl.iris.domain.model.TimeOfDay?, String?, String?, String?) -> Unit
) {
    Column {
        AnimatedVisibility(
            visible = state.isWeatherFeatureEnabled,
            enter = expandVertically(expandFrom = Alignment.Top, animationSpec = tween(400)) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Top, animationSpec = tween(400)) + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val weathers = listOf(
                    Weather.Clear, Weather.Cloudy, Weather.Rain,
                    Weather.Snow, Weather.Fog, Weather.Storm
                )

                weathers.forEach { weather ->
                    WeatherConfigCard(
                        weather = weather,
                        isEnabled = state.enabledWeathers.contains(weather),
                        onToggle = { onEvent(WallpaperEvent.OnToggleWeather(weather)) },
                        state = state,
                        onEvent = onEvent,
                        onNavigateToSearch = onNavigateToSearch
                    )
                }

                if (state.rules.any { it.value.wallpaperId.value.isNotBlank() }) {
                    TextButton(
                        onClick = { onEvent(WallpaperEvent.OnClearRuleCategory("weather")) },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(stringResource(R.string.clear_all_rules))
                    }
                }

                Text(
                    stringResource(R.string.weather_section_mute_config),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
                )
            }
        }
    }
}