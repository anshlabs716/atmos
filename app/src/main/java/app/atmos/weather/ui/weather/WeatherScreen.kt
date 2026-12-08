package app.atmos.weather.ui.weather

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.atmos.weather.data.model.LocationItem
import app.atmos.weather.data.model.UserPreferences
import app.atmos.weather.data.model.UvSensitivity
import app.atmos.weather.data.model.WeatherOverview
import app.atmos.weather.data.model.formatDaySummary
import app.atmos.weather.data.model.formatUvIndex
import app.atmos.weather.sensors.ParallaxOffset
import app.atmos.weather.sensors.rememberGyroscopeParallax
import app.atmos.weather.ui.components.AirQualityCard
import app.atmos.weather.ui.components.DailyForecastSection
import app.atmos.weather.ui.components.DetailMetricCards
import app.atmos.weather.ui.components.HourlyForecastSection
import app.atmos.weather.ui.components.MoonCard
import app.atmos.weather.ui.components.PrecipitationSection
import app.atmos.weather.ui.components.SmartInsightsCard
import app.atmos.weather.ui.components.SunriseSunsetArc
import app.atmos.weather.ui.components.WeatherAlertBanner
import app.atmos.weather.ui.components.WeatherHero

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    viewModel: WeatherViewModel,
    onNavigateToLocations: () -> Unit,
    onNavigateToSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val preferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val savedLocations by viewModel.savedLocations.collectAsStateWithLifecycle()
    val selectedLocation by viewModel.selectedLocation.collectAsStateWithLifecycle()

    val parallax = rememberGyroscopeParallax(
        intensity = preferences.parallaxIntensity,
        reducedMotion = preferences.reducedMotion
    )

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val onHaptic: () -> Unit = {
        if (preferences.hapticFeedbackEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    var totalDrag by remember { mutableFloatStateOf(0f) }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            onHaptic()
            viewModel.refresh()
        },
        modifier = modifier
            .fillMaxSize()
            .pointerInput(savedLocations) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (totalDrag > 120f) {
                            onHaptic()
                            viewModel.cyclePrevLocation()
                        } else if (totalDrag < -120f) {
                            onHaptic()
                            viewModel.cycleNextLocation()
                        }
                        totalDrag = 0f
                    },
                    onDragCancel = { totalDrag = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        totalDrag += dragAmount
                    }
                )
            }
            .testTag("weather_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
        ) {
            val lastUpdatedText = when (val s = uiState) {
                is WeatherUiState.Success -> "Updated ${preferences.timeFormat.formatEpochMillis(s.overview.fetchedAtEpochMillis)}"
                is WeatherUiState.Error -> s.cachedFallback?.let { "Cached ${preferences.timeFormat.formatEpochMillis(it.fetchedAtEpochMillis)}" }
                else -> null
            }

            val shareableOverview = when (val s = uiState) {
                is WeatherUiState.Success -> s.overview
                is WeatherUiState.Error -> s.cachedFallback
                else -> null
            }

            // Top App Bar with City Selector Dropdown, Clickable Pager Dots, Share & Refresh
            WeatherTopBar(
                selectedLocation = selectedLocation,
                savedLocations = savedLocations,
                lastUpdatedText = lastUpdatedText,
                onSelectLocation = {
                    onHaptic()
                    viewModel.selectLocation(it)
                },
                onCycleNextLocation = {
                    onHaptic()
                    viewModel.cycleNextLocation()
                },
                onManageLocations = {
                    onHaptic()
                    onNavigateToLocations()
                },
                onShare = shareableOverview?.let { ov ->
                    {
                        onHaptic()
                        val today = ov.daily.firstOrNull()
                        val tempNow = preferences.tempUnit.formatWithUnit(ov.current.temperature)
                        val hiLo = if (today != null) {
                            " (High ${preferences.tempUnit.format(today.tempMax)} / Low ${preferences.tempUnit.format(today.tempMin)})"
                        } else ""
                        val summary = formatDaySummary(ov, preferences.tempUnit)
                        val shareText = "${ov.location.displayName}: $tempNow • ${ov.current.condition.title}$hiLo\nWind ${preferences.speedUnit.format(ov.current.windSpeed)} • Humidity ${ov.current.humidity}%\n$summary\n— Shared via Atmos Weather"
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Atmos Weather for ${ov.location.name}")
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        try {
                            context.startActivity(Intent.createChooser(sendIntent, "Share Weather"))
                        } catch (_: Exception) {
                            Toast.makeText(context, "Unable to open share menu", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onRefresh = {
                    onHaptic()
                    viewModel.refresh()
                },
                isRefreshing = isRefreshing
            )

            // Content Area based on State
            when (val state = uiState) {
                is WeatherUiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "Loading atmospheric data…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                is WeatherUiState.Error -> {
                    if (state.cachedFallback != null) {
                        WeatherContent(
                            overview = state.cachedFallback.copy(isCached = true),
                            preferences = preferences,
                            parallax = parallax.value,
                            errorMessage = state.message,
                            onRefresh = {
                                onHaptic()
                                viewModel.refresh()
                            },
                            onOpenSettings = {
                                onHaptic()
                                onNavigateToSettings()
                            },
                            onHaptic = onHaptic
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudOff,
                                    contentDescription = "Error",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(56.dp)
                                )
                                Text(
                                    text = "Unable to load forecast",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = state.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    onClick = {
                                        onHaptic()
                                        viewModel.refresh()
                                    },
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("weather_retry_button")
                                ) {
                                    Text(
                                        text = "Retry",
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        style = MaterialTheme.typography.labelLarge,
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                is WeatherUiState.Success -> {
                    WeatherContent(
                        overview = state.overview,
                        preferences = preferences,
                        parallax = parallax.value,
                        errorMessage = null,
                        onRefresh = {
                            onHaptic()
                            viewModel.refresh()
                        },
                        onOpenSettings = {
                            onHaptic()
                            onNavigateToSettings()
                        },
                        onHaptic = onHaptic
                    )
                }
            }
        }
    }
}

@Composable
private fun WeatherTopBar(
    selectedLocation: LocationItem,
    savedLocations: List<LocationItem>,
    lastUpdatedText: String? = null,
    onSelectLocation: (LocationItem) -> Unit,
    onCycleNextLocation: () -> Unit,
    onManageLocations: () -> Unit,
    onShare: (() -> Unit)? = null,
    onRefresh: () -> Unit,
    isRefreshing: Boolean
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Location Dropdown Selector Pill
        Box {
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { menuExpanded = true }
                    .testTag("location_dropdown_button"),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "Current location",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column {
                        Text(
                            text = selectedLocation.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (!lastUpdatedText.isNullOrBlank()) {
                            Text(
                                text = lastUpdatedText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Select City",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.background(MaterialTheme.colorScheme.surface)
            ) {
                savedLocations.forEach { loc ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = loc.displayName,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (loc.id == selectedLocation.id) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        onClick = {
                            menuExpanded = false
                            onSelectLocation(loc)
                        }
                    )
                }

                DropdownMenuItem(
                    text = {
                        Text(
                            text = "+ Manage saved locations",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onManageLocations()
                    }
                )
            }
        }

        // Clickable City Carousel Pager Dots & Refresh Action
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (savedLocations.size > 1) {
                Surface(
                    color = Color.Transparent,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onCycleNextLocation() }
                        .padding(horizontal = 8.dp, vertical = 14.dp)
                        .testTag("location_carousel_dots")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        savedLocations.take(5).forEach { loc ->
                            Box(
                                modifier = Modifier
                                    .size(if (loc.id == selectedLocation.id) 8.dp else 5.dp)
                                    .background(
                                        if (loc.id == selectedLocation.id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        CircleShape
                                    )
                            )
                        }
                    }
                }
            }

            if (onShare != null) {
                IconButton(
                    onClick = onShare,
                    modifier = Modifier.testTag("share_weather_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share forecast",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onRefresh,
                enabled = !isRefreshing,
                modifier = Modifier.testTag("refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh weather",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WeatherContent(
    overview: WeatherOverview,
    preferences: UserPreferences,
    parallax: ParallaxOffset,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onHaptic: () -> Unit
) {
    var showUvSkinDialog by remember { mutableStateOf(false) }
    var showDaySummaryDialog by remember { mutableStateOf(false) }
    var showProviderInfoDialog by remember { mutableStateOf(false) }
    val unitAwareSummary = remember(overview, preferences.tempUnit) {
        formatDaySummary(overview, preferences.tempUnit)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Clickable Offline / Cached Mode Banner
        if (overview.isCached || errorMessage != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onRefresh() }
                        .testTag("offline_cached_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = "Offline cached data",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            val cachedTime = preferences.timeFormat.formatEpochMillis(overview.fetchedAtEpochMillis)
                            Text(
                                text = "Offline Mode • Showing cached forecast",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Updated at $cachedTime • Tap to retry live sync",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Retry",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 1. Weather Alerts
        if (overview.alerts.isNotEmpty()) {
            item {
                WeatherAlertBanner(
                    alerts = overview.alerts,
                    onHaptic = onHaptic
                )
            }
        }

        // 2. Weather Hero Centrepiece (all badges & lines interactive)
        item {
            WeatherHero(
                current = overview.current,
                todayForecast = overview.daily.firstOrNull(),
                tempUnit = preferences.tempUnit,
                speedUnit = preferences.speedUnit,
                parallax = parallax,
                animationsEnabled = preferences.animationsEnabled,
                animationIntensity = preferences.animationIntensity,
                reducedMotion = preferences.reducedMotion,
                onHaptic = onHaptic
            )
        }

        // 2b. Clickable Plain-English Weather Summary Line (Unit-aware)
        if (unitAwareSummary.isNotBlank()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable {
                            onHaptic()
                            showDaySummaryDialog = true
                        }
                        .testTag("day_summary_card"),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Day Summary",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = unitAwareSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // 2c. Clickable Sensitive Skin UV Ray Alert Banner
        val uvThreshold = if (preferences.uvSensitivity == UvSensitivity.SENSITIVE) 2.0 else 3.0
        if (overview.current.isDay && overview.current.uvIndex >= uvThreshold) {
            item {
                val uvVal = overview.current.uvIndex
                val (uvCategory, burnTime, advice) = when {
                    uvVal >= 8.0 -> Triple("Very High", "10-15 mins", "Seek shade, wear a wide-brim hat & SPF 50+ sunscreen.")
                    uvVal >= 6.0 -> Triple("High", "15-20 mins", "SPF 30+ sunscreen, sunglasses & shade strongly advised.")
                    else -> Triple("Moderate", "25-30 mins", "Sunscreen recommended for sensitive skin.")
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable {
                            onHaptic()
                            showUvSkinDialog = true
                        }
                        .testTag("uv_skin_alert_banner"),
                    color = Color(0xFFFFF3E0),
                    shape = MaterialTheme.shapes.medium,
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = Color(0xFFFF9800),
                            shape = CircleShape,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.WbSunny,
                                    contentDescription = "UV Alert",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "UV Advisory: $uvCategory (${formatUvIndex(uvVal)})",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color(0xFFE65100)
                            )
                            Text(
                                text = "Sensitive skin can burn in ~$burnTime. $advice",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFBF360C)
                            )
                        }
                    }
                }
            }
        }

        // 3. Hourly Forecast Cards + Clickable Detail Pill
        if (preferences.homeSections.showHourly) {
            item {
                HourlyForecastSection(
                    hourly = overview.hourly,
                    tempUnit = preferences.tempUnit,
                    timeFormat = preferences.timeFormat,
                    precipUnit = preferences.precipUnit,
                    iconStyle = preferences.iconStyle,
                    onHaptic = onHaptic
                )
            }
        }

        // 4. Precipitation Cards + Clickable Hourly Rain Bars
        if (preferences.homeSections.showPrecipitation) {
            item {
                PrecipitationSection(
                    todayDaily = overview.daily.firstOrNull(),
                    upcomingHourly = overview.hourly,
                    precipUnit = preferences.precipUnit,
                    timeFormat = preferences.timeFormat,
                    onHaptic = onHaptic
                )
            }
        }

        // 5. Seven-Day Forecast Expandable & Clickable Rows
        if (preferences.homeSections.showDaily) {
            item {
                DailyForecastSection(
                    daily = overview.daily,
                    tempUnit = preferences.tempUnit,
                    timeFormat = preferences.timeFormat,
                    precipUnit = preferences.precipUnit,
                    iconStyle = preferences.iconStyle,
                    onHaptic = onHaptic
                )
            }
        }

        // 6. Clickable Weather Detail Metric Cards
        if (preferences.homeSections.showDetails) {
            item {
                DetailMetricCards(
                    current = overview.current,
                    tempUnit = preferences.tempUnit,
                    speedUnit = preferences.speedUnit,
                    pressureUnit = preferences.pressureUnit,
                    visibilityUnit = preferences.visibilityUnit,
                    onHaptic = onHaptic
                )
            }
        }

        // 7. Clickable Sunrise and Sunset Arc
        if (preferences.homeSections.showSunriseSunset) {
            item {
                SunriseSunsetArc(
                    data = overview.sunriseSunset,
                    parallax = parallax,
                    timeFormat = preferences.timeFormat,
                    onHaptic = onHaptic
                )
            }
        }

        // 7b. Clickable Moon Phase & Astronomy Card
        if (preferences.homeSections.showMoon && overview.moonData != null) {
            item {
                MoonCard(
                    moonData = overview.moonData,
                    parallax = parallax,
                    timeFormat = preferences.timeFormat,
                    onHaptic = onHaptic
                )
            }
        }

        // 7c. Daily Planning & Lifestyle Insights
        if (preferences.homeSections.showSmartInsights) {
            item {
                SmartInsightsCard(
                    overview = overview,
                    tempUnit = preferences.tempUnit,
                    timeFormat = preferences.timeFormat,
                    onHaptic = onHaptic
                )
            }
        }

        // 8. Clickable Air Quality Card
        if (preferences.homeSections.showAirQuality && overview.airQuality != null) {
            item {
                AirQualityCard(
                    airQuality = overview.airQuality,
                    aqiScale = preferences.aqiScale,
                    onHaptic = onHaptic
                )
            }
        }

        // 9. Clickable Provider Attribution Footer
        item {
            Surface(
                color = Color.Transparent,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable {
                        onHaptic()
                        showProviderInfoDialog = true
                    }
                    .padding(vertical = 12.dp)
                    .testTag("provider_footer_card")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Weather data provided by ${preferences.providerType.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Atmos • Tap to view data telemetry & provider options",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }

    if (showDaySummaryDialog) {
        val today = overview.daily.firstOrNull()
        AlertDialog(
            onDismissRequest = { showDaySummaryDialog = false },
            title = { Text("Today's Weather Outlook") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = unitAwareSummary,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (today != null) {
                        Text(
                            text = "• Temperature Range: ${preferences.tempUnit.formatWithUnit(today.tempMin)} to ${preferences.tempUnit.formatWithUnit(today.tempMax)}\n• Precipitation Chance: ${today.precipitationProbabilityMax}% (${preferences.precipUnit.format(today.precipitationSum)})\n• Peak UV Index: ${formatUvIndex(today.uvIndexMax)}\n• Daylight: ${preferences.timeFormat.formatTimeString(today.sunrise)} — ${preferences.timeFormat.formatTimeString(today.sunset)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDaySummaryDialog = false }) { Text("Close") }
            }
        )
    }

    if (showProviderInfoDialog) {
        val updatedText = preferences.timeFormat.formatEpochMillis(overview.fetchedAtEpochMillis)
        AlertDialog(
            onDismissRequest = { showProviderInfoDialog = false },
            title = { Text("Forecast Source & Sync") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = preferences.providerType.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = preferences.providerType.defaultAttribution,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val coords = String.format(java.util.Locale.US, "%.3f, %.3f", overview.location.latitude, overview.location.longitude)
                    Text(
                        text = "• Location: ${overview.location.displayName}\n• Coordinates: $coords\n• Last Synced: $updatedText\n• Mode: ${if (overview.isCached) "Cached Offline Fallback" else "Live Telemetry"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showProviderInfoDialog = false
                        onOpenSettings()
                    }
                ) {
                    Text("Provider Settings")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showProviderInfoDialog = false
                        onRefresh()
                    }
                ) {
                    Text("Refresh Now")
                }
            }
        )
    }

    if (showUvSkinDialog) {
        val uvVal = overview.current.uvIndex
        AlertDialog(
            onDismissRequest = { showUvSkinDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WbSunny,
                        contentDescription = "UV Protection",
                        tint = Color(0xFFFF9800),
                        modifier = Modifier.size(24.dp)
                    )
                    Text("UV & Sun Protection Guide")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Current UV Index: ${formatUvIndex(uvVal)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color(0xFFE65100)
                    )
                    Text(
                        text = "Even on cloudy days, up to 80% of UV rays penetrate cloud cover. Sensitive skin is especially vulnerable to UVA/UVB damage.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Protection Steps:\n• Broad-Spectrum Sunscreen: Apply SPF 30+ 15 mins before stepping outside.\n• Reapplication: Reapply every 2 hours, or after sweating/swimming.\n• Protective Clothing: Wear sunglasses with 100% UV400 protection and a wide-brim hat.\n• Peak Hours: Seek shade between 11:00 AM and 3:00 PM when solar elevation is highest.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showUvSkinDialog = false }) {
                    Text("Understood")
                }
            }
        )
    }
}
