package app.atmos.weather.ui.settings

import android.Manifest
import android.annotation.SuppressLint
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.atmos.weather.MainActivity
import app.atmos.weather.R
import app.atmos.weather.data.model.AnimationIntensity
import app.atmos.weather.data.model.AqiScale
import app.atmos.weather.data.model.BackgroundRefreshInterval
import app.atmos.weather.data.model.CardCornerRadius
import app.atmos.weather.data.model.DefaultBasemapPref
import app.atmos.weather.data.model.DefaultRadarLayerPref
import app.atmos.weather.data.model.ParallaxIntensity
import app.atmos.weather.data.model.PrecipitationUnit
import app.atmos.weather.data.model.PressureUnit
import app.atmos.weather.data.model.RadarPlaybackSpeed
import app.atmos.weather.data.model.TemperatureUnit
import app.atmos.weather.data.model.ThemeMode
import app.atmos.weather.data.model.ThemePalette
import app.atmos.weather.data.model.TimeFormat
import app.atmos.weather.data.model.UvSensitivity
import app.atmos.weather.data.model.VisibilityUnit
import app.atmos.weather.data.model.WeatherIconStyle
import app.atmos.weather.data.model.WeatherProviderType
import app.atmos.weather.data.model.WindSpeedUnit
import app.atmos.weather.ui.theme.getPalettePrimary
import app.atmos.weather.widgets.AtmosCompactWidgetProvider
import app.atmos.weather.widgets.AtmosForecastWidgetProvider
import app.atmos.weather.workers.WeatherSyncWorker

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val preferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val connectionTestResult by viewModel.connectionTestResult.collectAsStateWithLifecycle()
    val isTestingConnection by viewModel.isTestingConnection.collectAsStateWithLifecycle()
    val cacheStats by viewModel.cacheStats.collectAsStateWithLifecycle()

    val haptic = LocalHapticFeedback.current
    fun triggerHaptic() {
        if (preferences.hapticFeedbackEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    var showAboutDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showShortcutDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var permissionRefreshTick by remember { mutableIntStateOf(0) }
    var fgLaunchTimestampMs by remember { mutableLongStateOf(0L) }
    var bgLaunchTimestampMs by remember { mutableLongStateOf(0L) }
    var notifLaunchTimestampMs by remember { mutableLongStateOf(0L) }

    // Re-check system permissions & battery optimization status whenever returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionRefreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Runtime Permission Launcher for POST_NOTIFICATIONS
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        permissionRefreshTick++
        val elapsedMs = System.currentTimeMillis() - notifLaunchTimestampMs
        if (isGranted) {
            viewModel.toggleAlertNotifications(true)
            WeatherSyncWorker.sendTestNotification(context)
        } else if (elapsedMs < 350L) {
            openNotificationAppSettings(context)
        }
    }

    // Runtime Permission Launcher for Foreground Location
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        permissionRefreshTick++
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val elapsedMs = System.currentTimeMillis() - fgLaunchTimestampMs
        if (!granted && elapsedMs < 350L) {
            openAppDetailsSettings(context, "Allow Location access in App Settings")
        }
    }

    // Runtime Permission Launcher for Background Location
    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRefreshTick++
        val elapsedMs = System.currentTimeMillis() - bgLaunchTimestampMs
        if (!granted && elapsedMs < 400L) {
            openAppDetailsSettings(context, "Tap Permissions → Location → Allow all the time")
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Preferences",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }

        // Section 1: Units of Measurement
        item {
            SettingsCategoryCard(title = "Units of Measurement") {
                UnitSelectorRow(
                    label = "Temperature",
                    icon = Icons.Outlined.Thermostat,
                    options = listOf(
                        TemperatureUnit.CELSIUS to "Celsius (°C)",
                        TemperatureUnit.FAHRENHEIT to "Fahrenheit (°F)"
                    ),
                    selected = preferences.tempUnit,
                    onSelect = { triggerHaptic(); viewModel.setTempUnit(it) },
                    testTagPrefix = "unit_temp"
                )

                UnitSelectorRow(
                    label = "Wind Speed",
                    icon = Icons.Outlined.Speed,
                    options = listOf(
                        WindSpeedUnit.KMH to "km/h",
                        WindSpeedUnit.MPH to "mph",
                        WindSpeedUnit.MS to "m/s",
                        WindSpeedUnit.KNOTS to "kn"
                    ),
                    selected = preferences.speedUnit,
                    onSelect = { triggerHaptic(); viewModel.setSpeedUnit(it) },
                    testTagPrefix = "unit_wind"
                )

                UnitSelectorRow(
                    label = "Precipitation",
                    icon = Icons.Outlined.WaterDrop,
                    options = listOf(
                        PrecipitationUnit.MILLIMETERS to "Millimeters (mm)",
                        PrecipitationUnit.INCHES to "Inches (in)"
                    ),
                    selected = preferences.precipUnit,
                    onSelect = { triggerHaptic(); viewModel.setPrecipUnit(it) },
                    testTagPrefix = "unit_precip"
                )

                UnitSelectorRow(
                    label = "Atmospheric Pressure",
                    icon = Icons.Outlined.Compress,
                    options = listOf(
                        PressureUnit.HPA to "hPa",
                        PressureUnit.INHG to "inHg",
                        PressureUnit.MMHG to "mmHg",
                        PressureUnit.MBAR to "mbar"
                    ),
                    selected = preferences.pressureUnit,
                    onSelect = { triggerHaptic(); viewModel.setPressureUnit(it) },
                    testTagPrefix = "unit_pressure"
                )

                UnitSelectorRow(
                    label = "Visibility",
                    icon = Icons.Outlined.Visibility,
                    options = listOf(
                        VisibilityUnit.KILOMETERS to "Kilometers (km)",
                        VisibilityUnit.MILES to "Miles (mi)"
                    ),
                    selected = preferences.visibilityUnit,
                    onSelect = { triggerHaptic(); viewModel.setVisibilityUnit(it) },
                    testTagPrefix = "unit_vis"
                )

                UnitSelectorRow(
                    label = "Time Display",
                    icon = Icons.Outlined.Schedule,
                    options = listOf(
                        TimeFormat.H24 to "24-Hour (14:30)",
                        TimeFormat.H12 to "12-Hour (2:30 PM)"
                    ),
                    selected = preferences.timeFormat,
                    onSelect = { triggerHaptic(); viewModel.setTimeFormat(it) },
                    testTagPrefix = "unit_time"
                )

                UnitSelectorRow(
                    label = "Air Quality Scale",
                    icon = Icons.Outlined.Air,
                    options = listOf(
                        AqiScale.US_EPA to "US EPA (0–500)",
                        AqiScale.EUROPEAN_EAQI to "European EAQI"
                    ),
                    selected = preferences.aqiScale,
                    onSelect = { triggerHaptic(); viewModel.setAqiScale(it) },
                    testTagPrefix = "unit_aqi_scale"
                )
            }
        }

        // Section 2: Appearance & Theme
        item {
            SettingsCategoryCard(title = "Appearance & Theme") {
                UnitSelectorRow(
                    label = "Theme Mode",
                    icon = Icons.Outlined.DarkMode,
                    options = listOf(
                        ThemeMode.SYSTEM to "System",
                        ThemeMode.LIGHT to "Light",
                        ThemeMode.DARK to "Dark"
                    ),
                    selected = preferences.themeMode,
                    onSelect = { triggerHaptic(); viewModel.setThemeMode(it) },
                    testTagPrefix = "theme_mode"
                )

                UnitSelectorRow(
                    label = "Curated Palette",
                    icon = Icons.Outlined.ColorLens,
                    options = listOf(
                        ThemePalette.ATMOS_BLUE to "Atmos Blue",
                        ThemePalette.EMERALD_AURORA to "Emerald",
                        ThemePalette.SUNSET_CORAL to "Coral",
                        ThemePalette.LAVENDER_DUSK to "Lavender",
                        ThemePalette.OBSIDIAN_SLATE to "Slate"
                    ),
                    selected = preferences.themePalette,
                    onSelect = { triggerHaptic(); viewModel.setThemePalette(it) },
                    testTagPrefix = "theme_palette",
                    leadingBadge = { palette ->
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .background(getPalettePrimary(palette, isDark = false), CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                        )
                    }
                )

                UnitSelectorRow(
                    label = "Card Shape Style",
                    icon = Icons.Outlined.RoundedCorner,
                    options = listOf(
                        CardCornerRadius.EXPRESSIVE to "Expressive (28dp)",
                        CardCornerRadius.SOFT to "Soft (20dp)",
                        CardCornerRadius.CRISP to "Crisp (12dp)"
                    ),
                    selected = preferences.cornerRadius,
                    onSelect = { triggerHaptic(); viewModel.setCornerRadius(it) },
                    testTagPrefix = "card_shape"
                )

                UnitSelectorRow(
                    label = "Weather Icon Style",
                    icon = Icons.Outlined.Palette,
                    options = listOf(
                        WeatherIconStyle.ROUNDED to "Rounded",
                        WeatherIconStyle.OUTLINED to "Outlined",
                        WeatherIconStyle.FILLED to "Filled"
                    ),
                    selected = preferences.iconStyle,
                    onSelect = { triggerHaptic(); viewModel.setIconStyle(it) },
                    testTagPrefix = "icon_style",
                    leadingBadge = { style ->
                        val previewIcon = when (style) {
                            WeatherIconStyle.ROUNDED -> Icons.Rounded.WbSunny
                            WeatherIconStyle.OUTLINED -> Icons.Outlined.WbSunny
                            WeatherIconStyle.FILLED -> Icons.Filled.WbSunny
                        }
                        Icon(
                            imageVector = previewIcon,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )

                SettingSwitchRow(
                    title = "Dynamic Material You Colors",
                    subtitle = "Extract tones from your device wallpaper (Android 12+)",
                    icon = Icons.Outlined.Palette,
                    checked = preferences.dynamicColor,
                    onCheckedChange = { triggerHaptic(); viewModel.toggleDynamicColor(it) },
                    testTag = "switch_dynamic_color"
                )

                SettingActionRow(
                    title = "Pin Custom Home Screen Shortcut",
                    subtitle = "Create a launcher icon shortcut with Sun, Moon, or Storm art",
                    icon = Icons.Outlined.Apps,
                    onClick = { triggerHaptic(); showShortcutDialog = true },
                    testTag = "action_custom_shortcut"
                )
            }
        }

        // Section 2b: Home Screen Widgets
        item {
            SettingsCategoryCard(title = "Home Screen Widgets") {
                Text(
                    text = "Add live day/night weather widgets to your launcher. Widgets auto-sync whenever weather updates.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                WidgetPinCard(
                    title = "Atmos Compact Widget (2×2)",
                    subtitle = "City name, live temperature, condition icon & High/Low",
                    buttonTag = "pin_compact_widget_btn",
                    onPin = {
                        triggerHaptic()
                        pinAppWidget(context, AtmosCompactWidgetProvider::class.java, "Compact Widget")
                    }
                )

                WidgetPinCard(
                    title = "Atmos Forecast Widget (4×2)",
                    subtitle = "Current weather plus next 4-hour temperature timeline & refresh",
                    buttonTag = "pin_forecast_widget_btn",
                    onPin = {
                        triggerHaptic()
                        pinAppWidget(context, AtmosForecastWidgetProvider::class.java, "Hourly Forecast Widget")
                    }
                )
            }
        }

        // Section 3: Gyroscope & Motion Customization
        item {
            SettingsCategoryCard(title = "Gyroscope, Motion & Comfort") {
                UnitSelectorRow(
                    label = "Gyroscope Parallax Intensity",
                    icon = Icons.Outlined.ScreenRotation,
                    options = listOf(
                        ParallaxIntensity.OFF to "Off",
                        ParallaxIntensity.SUBTLE to "Subtle",
                        ParallaxIntensity.BALANCED to "Balanced (2.5x)",
                        ParallaxIntensity.STRONG to "Strong (4.5x)",
                        ParallaxIntensity.MAXIMUM to "Maximum (7x)"
                    ),
                    selected = preferences.parallaxIntensity,
                    onSelect = { triggerHaptic(); viewModel.setParallaxIntensity(it) },
                    testTagPrefix = "parallax"
                )

                UnitSelectorRow(
                    label = "Animation Pace",
                    icon = Icons.Outlined.Animation,
                    options = listOf(
                        AnimationIntensity.GENTLE to "Gentle",
                        AnimationIntensity.NORMAL to "Normal",
                        AnimationIntensity.EXPRESSIVE to "Expressive"
                    ),
                    selected = preferences.animationIntensity,
                    onSelect = { triggerHaptic(); viewModel.setAnimationIntensity(it) },
                    testTagPrefix = "anim_pace"
                )

                UnitSelectorRow(
                    label = "UV Sun-Safety Sensitivity",
                    icon = Icons.Outlined.WbSunny,
                    options = listOf(
                        UvSensitivity.NORMAL to "Standard (UV 3+)",
                        UvSensitivity.SENSITIVE to "Sensitive Skin (UV 2+)"
                    ),
                    selected = preferences.uvSensitivity,
                    onSelect = { triggerHaptic(); viewModel.setUvSensitivity(it) },
                    testTagPrefix = "uv_sensitivity"
                )

                SettingSwitchRow(
                    title = "Weather Animations",
                    subtitle = "Animated drifting clouds, rain particles, and sunlight pulse",
                    icon = Icons.Outlined.Animation,
                    checked = preferences.animationsEnabled,
                    onCheckedChange = { triggerHaptic(); viewModel.toggleAnimations(it) },
                    testTag = "switch_animations"
                )

                SettingSwitchRow(
                    title = "Haptic Touch Feedback",
                    subtitle = "Subtle tactile vibrations when interacting with forecast cards",
                    icon = Icons.Outlined.Vibration,
                    checked = preferences.hapticFeedbackEnabled,
                    onCheckedChange = { viewModel.toggleHapticFeedback(it) },
                    testTag = "switch_haptics"
                )

                SettingSwitchRow(
                    title = "Reduced Motion",
                    subtitle = "Disables camera tilting and high-speed motion for accessibility",
                    icon = Icons.Outlined.Palette,
                    checked = preferences.reducedMotion,
                    onCheckedChange = { triggerHaptic(); viewModel.toggleReducedMotion(it) },
                    testTag = "switch_reduced_motion"
                )
            }
        }

        // Section 4: Home Screen Customization
        item {
            SettingsCategoryCard(title = "Home Screen Customization") {
                Text(
                    text = "Configure which dashboard sections are visible. Critical active severe warnings are always displayed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val sections = preferences.homeSections

                SettingSwitchRow(
                    title = "Hourly Forecast Row",
                    subtitle = "Show 24-hour horizontal forecast cards",
                    icon = Icons.Outlined.Schedule,
                    checked = sections.showHourly,
                    onCheckedChange = { checked ->
                        triggerHaptic()
                        viewModel.updateSectionConfig { it.copy(showHourly = checked) }
                    },
                    testTag = "switch_section_hourly"
                )

                SettingSwitchRow(
                    title = "Precipitation Outlook",
                    subtitle = "Show expected rainfall & probability bars",
                    icon = Icons.Outlined.WaterDrop,
                    checked = sections.showPrecipitation,
                    onCheckedChange = { checked ->
                        triggerHaptic()
                        viewModel.updateSectionConfig { it.copy(showPrecipitation = checked) }
                    },
                    testTag = "switch_section_precip"
                )

                SettingSwitchRow(
                    title = "16-Day Daily Forecast",
                    subtitle = "Show extended 16-day outlook and temperature ranges",
                    icon = Icons.Outlined.Dashboard,
                    checked = sections.showDaily,
                    onCheckedChange = { checked ->
                        triggerHaptic()
                        viewModel.updateSectionConfig { it.copy(showDaily = checked) }
                    },
                    testTag = "switch_section_daily"
                )

                SettingSwitchRow(
                    title = "Weather Details Grid",
                    subtitle = "Show Wind compass, UV Index, Humidity, and Pressure",
                    icon = Icons.Outlined.Speed,
                    checked = sections.showDetails,
                    onCheckedChange = { checked ->
                        triggerHaptic()
                        viewModel.updateSectionConfig { it.copy(showDetails = checked) }
                    },
                    testTag = "switch_section_details"
                )

                SettingSwitchRow(
                    title = "Sun Schedule Arc",
                    subtitle = "Show visual sunrise, sunset, and daylight arc",
                    icon = Icons.Outlined.WbSunny,
                    checked = sections.showSunriseSunset,
                    onCheckedChange = { checked ->
                        triggerHaptic()
                        viewModel.updateSectionConfig { it.copy(showSunriseSunset = checked) }
                    },
                    testTag = "switch_section_sun"
                )

                SettingSwitchRow(
                    title = "Moon & Astronomy",
                    subtitle = "Show moon phase visual, illumination %, and moonrise/moonset",
                    icon = Icons.Outlined.Bedtime,
                    checked = sections.showMoon,
                    onCheckedChange = { checked ->
                        triggerHaptic()
                        viewModel.updateSectionConfig { it.copy(showMoon = checked) }
                    },
                    testTag = "switch_section_moon"
                )

                SettingSwitchRow(
                    title = "Smart Weather Insights",
                    subtitle = "Show live rain-window, comfort attire, and daylight recommendations",
                    icon = Icons.Outlined.AutoAwesome,
                    checked = sections.showSmartInsights,
                    onCheckedChange = { checked ->
                        triggerHaptic()
                        viewModel.updateSectionConfig { it.copy(showSmartInsights = checked) }
                    },
                    testTag = "switch_section_insights"
                )

                SettingSwitchRow(
                    title = "Air Quality Summary",
                    subtitle = "Show AQI rating and PM2.5 details",
                    icon = Icons.Outlined.Cloud,
                    checked = sections.showAirQuality,
                    onCheckedChange = { checked ->
                        triggerHaptic()
                        viewModel.updateSectionConfig { it.copy(showAirQuality = checked) }
                    },
                    testTag = "switch_section_aqi"
                )
            }
        }

        // Section 4b: Radar & Map Defaults
        item {
            SettingsCategoryCard(title = "Radar & Map Defaults") {
                UnitSelectorRow(
                    label = "Default Basemap Style",
                    icon = Icons.Outlined.Map,
                    options = listOf(
                        DefaultBasemapPref.STREET to "Street Map",
                        DefaultBasemapPref.DARK to "Dark Vector",
                        DefaultBasemapPref.SATELLITE to "Satellite"
                    ),
                    selected = preferences.defaultBasemap,
                    onSelect = { triggerHaptic(); viewModel.setDefaultBasemap(it) },
                    testTagPrefix = "radar_default_basemap"
                )

                UnitSelectorRow(
                    label = "Default Weather Layer",
                    icon = Icons.Outlined.Layers,
                    options = listOf(
                        DefaultRadarLayerPref.PRECIPITATION to "Radar",
                        DefaultRadarLayerPref.WIND to "Wind",
                        DefaultRadarLayerPref.CLOUDS to "Clouds",
                        DefaultRadarLayerPref.TEMPERATURE to "Temp"
                    ),
                    selected = preferences.defaultRadarLayer,
                    onSelect = { triggerHaptic(); viewModel.setDefaultRadarLayer(it) },
                    testTagPrefix = "radar_default_layer"
                )

                UnitSelectorRow(
                    label = "Radar Playback Speed",
                    icon = Icons.Outlined.PlayCircleOutline,
                    options = listOf(
                        RadarPlaybackSpeed.SLOW to "Slow",
                        RadarPlaybackSpeed.NORMAL to "Normal",
                        RadarPlaybackSpeed.FAST to "Fast"
                    ),
                    selected = preferences.radarPlaybackSpeed,
                    onSelect = { triggerHaptic(); viewModel.setRadarPlaybackSpeed(it) },
                    testTagPrefix = "radar_playback_speed"
                )
            }
        }

        // Section 5: Weather Providers & API Keys
        item {
            SettingsCategoryCard(title = "Weather Providers & Connectivity") {
                UnitSelectorRow(
                    label = "Active Weather Provider",
                    icon = Icons.Outlined.Cloud,
                    options = listOf(
                        WeatherProviderType.OPEN_METEO to "Open-Meteo (Free)",
                        WeatherProviderType.BOM_AUSTRALIA to "BOM (Free)",
                        WeatherProviderType.OPEN_WEATHER_MAP to "OpenWeatherMap (Key)",
                        WeatherProviderType.WEATHER_API to "WeatherAPI (Key)"
                    ),
                    selected = preferences.providerType,
                    onSelect = { triggerHaptic(); viewModel.setProvider(it) },
                    testTagPrefix = "provider"
                )

                if (!preferences.providerType.isFreeNoKey) {
                    if (preferences.customApiKey.isBlank()) {
                        Surface(
                            color = Color(0xFFFFF8E1),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "No API key entered yet — Atmos automatically falls back to free Open-Meteo so live forecasts keep working.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF795548)
                                )
                                OutlinedButton(
                                    onClick = {
                                        triggerHaptic()
                                        viewModel.setProvider(WeatherProviderType.OPEN_METEO)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.testTag("switch_free_open_meteo_btn")
                                ) {
                                    Text("Use Free Open-Meteo (No Key Needed)", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = preferences.customApiKey,
                            onValueChange = { viewModel.setCustomApiKey(it) },
                            label = { Text("API Key (${preferences.providerType.displayName})") },
                            placeholder = { Text("Enter your API key…") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Key, contentDescription = "API Key")
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("provider_api_key_input"),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            triggerHaptic()
                            viewModel.testProviderConnection(
                                preferences.providerType,
                                preferences.customApiKey
                            )
                        },
                        enabled = !isTestingConnection,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("test_connectivity_btn")
                    ) {
                        if (isTestingConnection) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Test Connectivity")
                    }

                    Text(
                        text = when {
                            preferences.providerType.isFreeNoKey -> "Free • No Key Needed"
                            preferences.customApiKey.isBlank() -> "Auto-Fallback Active"
                            else -> "Custom Key Ready"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                AnimatedVisibility(visible = connectionTestResult != null) {
                    connectionTestResult?.let { result ->
                        Surface(
                            color = if (result.startsWith("✓")) Color(0xFFE8F5E9) else Color(0xFFFFEBEE),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = result,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (result.startsWith("✓")) Color(0xFF2E7D32) else Color(0xFFC62828),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                Text(
                    text = "Attribution: ${preferences.providerType.defaultAttribution}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Section 6: Permissions, Battery & Background Sync
        item {
            // Compute actual permission states tied to permissionRefreshTick so returning from Android Settings updates immediately
            val (hasForegroundLoc, hasBackgroundLoc, hasNotification, isIgnoringBattery) = remember(permissionRefreshTick) {
                val fine = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                val coarse = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                val bgLoc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ContextCompat.checkSelfPermission(
                        context, Manifest.permission.ACCESS_BACKGROUND_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                } else (fine || coarse)
                val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    ContextCompat.checkSelfPermission(
                        context, Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                } else true
                val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val batteryExempt = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                listOf(fine || coarse, bgLoc, notif, batteryExempt)
            }

            SettingsCategoryCard(title = "Permissions, Battery & Background Sync") {
                // Foreground Location Permission
                PermissionStatusItem(
                    title = "Location Permission",
                    description = "Detects live weather for your exact area.",
                    icon = Icons.Outlined.LocationOn,
                    isGranted = hasForegroundLoc,
                    testTag = "perm_location_btn",
                    onRequest = {
                        triggerHaptic()
                        fgLaunchTimestampMs = System.currentTimeMillis()
                        locationPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }
                )

                // Always / Background Location Permission
                PermissionStatusItem(
                    title = "Always-On Background Location",
                    description = "Allows automatic weather updates while traveling.",
                    icon = Icons.Outlined.MyLocation,
                    isGranted = hasBackgroundLoc,
                    testTag = "perm_bg_location_btn",
                    onRequest = {
                        triggerHaptic()
                        if (!hasForegroundLoc) {
                            fgLaunchTimestampMs = System.currentTimeMillis()
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            bgLaunchTimestampMs = System.currentTimeMillis()
                            backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        }
                    }
                )

                // Notification Permission
                PermissionStatusItem(
                    title = "Notification Permission",
                    description = "Delivers rain warnings, severe storm alerts, and daily summaries.",
                    icon = Icons.Outlined.Notifications,
                    isGranted = hasNotification,
                    testTag = "perm_notification_btn",
                    onRequest = {
                        triggerHaptic()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLaunchTimestampMs = System.currentTimeMillis()
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                )

                // Battery Optimization Exemption
                PermissionStatusItem(
                    title = "Unrestricted Battery Usage",
                    description = "Prevents Android from pausing background weather & alert checks.",
                    icon = Icons.Outlined.BatteryChargingFull,
                    isGranted = isIgnoringBattery,
                    testTag = "perm_battery_btn",
                    onRequest = {
                        triggerHaptic()
                        openBatteryOptimizationSettings(context)
                    }
                )

                UnitSelectorRow(
                    label = "Background Refresh Interval",
                    icon = Icons.Outlined.Sync,
                    options = listOf(
                        BackgroundRefreshInterval.OFF to "Off",
                        BackgroundRefreshInterval.HOURS_1 to "1 Hour",
                        BackgroundRefreshInterval.HOURS_2 to "2 Hours",
                        BackgroundRefreshInterval.HOURS_4 to "4 Hours",
                        BackgroundRefreshInterval.HOURS_8 to "8 Hours"
                    ),
                    selected = preferences.refreshInterval,
                    onSelect = { triggerHaptic(); viewModel.setRefreshInterval(context, it) },
                    testTagPrefix = "refresh_interval"
                )

                SettingSwitchRow(
                    title = "Auto-Detect GPS on App Launch",
                    subtitle = "Automatically refresh your local GPS forecast when permission is granted",
                    icon = Icons.Outlined.MyLocation,
                    checked = preferences.useGpsLocation,
                    onCheckedChange = { triggerHaptic(); viewModel.toggleUseGpsOnStartup(it) },
                    testTag = "switch_gps_startup"
                )

                SettingSwitchRow(
                    title = "Severe Weather Alert Notifications",
                    subtitle = "High-priority alerts for dangerous storms or gale winds",
                    icon = Icons.Outlined.Notifications,
                    checked = preferences.weatherAlertNotifications,
                    onCheckedChange = { triggerHaptic(); viewModel.toggleAlertNotifications(it) },
                    testTag = "switch_alert_notifs"
                )

                SettingSwitchRow(
                    title = "Rain & Shower Warnings",
                    subtitle = "Notify when rain chance exceeds ${preferences.rainAlertThresholdPercent}% in the next 3 hours",
                    icon = Icons.Outlined.WaterDrop,
                    checked = preferences.rainNotifications,
                    onCheckedChange = { triggerHaptic(); viewModel.toggleRainNotifications(it) },
                    testTag = "switch_rain_notifs"
                )

                AnimatedVisibility(visible = preferences.rainNotifications) {
                    UnitSelectorRow(
                        label = "Rain Alert Sensitivity",
                        icon = Icons.Outlined.WaterDrop,
                        options = listOf(
                            30 to "30% (Early)",
                            50 to "50% (Balanced)",
                            70 to "70% (Likely)"
                        ),
                        selected = preferences.rainAlertThresholdPercent,
                        onSelect = { triggerHaptic(); viewModel.setRainAlertThreshold(it) },
                        testTagPrefix = "rain_threshold"
                    )
                }

                SettingSwitchRow(
                    title = "Daily Forecast Summary",
                    subtitle = "Quiet overview notification with today's temperature & outlook",
                    icon = Icons.Outlined.NotificationsActive,
                    checked = preferences.dailySummaryNotification,
                    onCheckedChange = { triggerHaptic(); viewModel.toggleDailySummary(it) },
                    testTag = "switch_daily_notifs"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            triggerHaptic()
                            if (!hasNotification && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLaunchTimestampMs = System.currentTimeMillis()
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                val sent = WeatherSyncWorker.sendTestNotification(context)
                                Toast.makeText(
                                    context,
                                    if (sent) "Test notification sent" else "Enable notification permission first",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("test_notification_btn"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = "Test Alert",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            triggerHaptic()
                            openAppDetailsSettings(context)
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("open_app_settings_btn"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text(
                            text = "App Settings",
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Section 7: Setup, Storage & Open Source
        item {
            SettingsCategoryCard(title = "Setup, Storage & Open Source") {
                SettingActionRow(
                    title = "Re-open First-Boot Permission Setup",
                    subtitle = "Review location, notification, and unit setup walkthrough",
                    icon = Icons.Outlined.AutoAwesome,
                    onClick = {
                        triggerHaptic()
                        viewModel.resetOnboarding()
                    },
                    testTag = "action_reopen_onboarding"
                )

                val cacheKb = (cacheStats.second / 1024L).coerceAtLeast(if (cacheStats.first > 0) 1L else 0L)
                SettingActionRow(
                    title = "Clear Offline Weather Cache",
                    subtitle = if (cacheStats.first == 0) {
                        "Cache is currently empty"
                    } else {
                        "${cacheStats.first} cached forecasts • $cacheKb KB stored offline"
                    },
                    icon = Icons.Outlined.DeleteSweep,
                    onClick = {
                        triggerHaptic()
                        viewModel.clearCache { removed ->
                            Toast.makeText(
                                context,
                                if (removed > 0) "Cleared $removed cached forecasts" else "Cache is already empty",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    testTag = "action_clear_cache"
                )

                SettingActionRow(
                    title = "Reset Preferences to Defaults",
                    subtitle = "Restore default units, theme, radar, and alert settings",
                    icon = Icons.Outlined.RestartAlt,
                    onClick = { triggerHaptic(); showResetDialog = true },
                    testTag = "action_reset_defaults"
                )

                SettingActionRow(
                    title = "Privacy Policy",
                    subtitle = "No ads, no tracking, zero accounts, 100% on-device storage",
                    icon = Icons.Outlined.Security,
                    onClick = { triggerHaptic(); showPrivacyDialog = true },
                    testTag = "action_privacy_policy"
                )

                SettingActionRow(
                    title = "About Atmos",
                    subtitle = "Version 1.0.0 • GPL-3.0-or-later • Open-Meteo & RainViewer",
                    icon = Icons.Outlined.Info,
                    onClick = { triggerHaptic(); showAboutDialog = true },
                    testTag = "action_about_atmos"
                )
            }
        }
    }

    if (showShortcutDialog) {
        val shortcutOptions = listOf(
            Triple("Atmos Default", R.mipmap.ic_launcher, "atmos_default"),
            Triple("Radiant Sun", R.drawable.img_sun_radiant, "atmos_sun"),
            Triple("Lunar Night", R.drawable.img_moon_astronomy, "atmos_moon"),
            Triple("Clear Horizon", R.drawable.img_weather_day, "atmos_horizon")
        )
        AlertDialog(
            onDismissRequest = { showShortcutDialog = false },
            title = { Text("Pin Custom Weather Shortcut") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Choose an artwork icon to pin a custom Atmos shortcut directly to your device home screen:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    shortcutOptions.forEach { (label, iconRes, shortcutId) ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    pinCustomShortcut(context, shortcutId, label, iconRes)
                                    showShortcutDialog = false
                                }
                                .testTag("pin_shortcut_$shortcutId"),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = iconRes),
                                    contentDescription = label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showShortcutDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("Atmos") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Weather, beautifully understood.",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Atmos is an open-source, privacy-first Android weather app built with Jetpack Compose, Material 3, and expressive atmospheric artwork.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "• Weather Data: Open-Meteo, BOM, OpenWeatherMap & WeatherAPI\n• Radar Imagery: RainViewer, CartoDB & Esri\n• License: GPL-3.0-or-later\n• Platform: Native Android (API 34+)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("OK")
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy-First Promise") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Atmos is engineered strictly for user privacy:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "✓ Zero Advertising & Zero Trackers\n✓ No Account or Sign-in Required\n✓ Saved cities stored exclusively on-device\n✓ Location access is strictly optional\n✓ Weather data fetched directly from chosen providers without intermediaries",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Got It")
                }
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset All Preferences?") },
            text = {
                Text(
                    text = "This restores units, themes, radar defaults, and notification preferences back to their original defaults. Your saved cities remain untouched.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.resetAllDefaults(context)
                        showResetDialog = false
                        Toast.makeText(context, "Preferences reset to defaults", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun WidgetPinCard(
    title: String,
    subtitle: String,
    buttonTag: String,
    onPin: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Widgets,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }

            Button(
                onClick = onPin,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .testTag(buttonTag)
            ) {
                Text("Add", fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

private fun pinAppWidget(context: Context, providerClass: Class<*>, label: String) {
    val manager = AppWidgetManager.getInstance(context)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported) {
        val component = ComponentName(context, providerClass)
        val requested = manager.requestPinAppWidget(component, null, null)
        Toast.makeText(
            context,
            if (requested) "Pin prompt sent for $label" else "Long-press home screen → Widgets → Atmos",
            Toast.LENGTH_SHORT
        ).show()
    } else {
        Toast.makeText(
            context,
            "Long-press your home screen and choose Widgets → Atmos",
            Toast.LENGTH_LONG
        ).show()
    }
}

@SuppressLint("BatteryLife")
private fun openBatteryOptimizationSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open battery settings", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun openAppDetailsSettings(context: Context, toastHint: String? = null) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
        if (!toastHint.isNullOrBlank()) {
            Toast.makeText(context, toastHint, Toast.LENGTH_LONG).show()
        }
    } catch (_: Exception) {
        Toast.makeText(context, "Unable to open app settings", Toast.LENGTH_SHORT).show()
    }
}

private fun openNotificationAppSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        context.startActivity(intent)
        Toast.makeText(context, "Enable Notifications for Atmos", Toast.LENGTH_LONG).show()
    } catch (_: Exception) {
        openAppDetailsSettings(context, "Enable Notifications for Atmos")
    }
}

private fun pinCustomShortcut(context: Context, id: String, label: String, iconRes: Int) {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
        Toast.makeText(context, "Home launcher does not support pinning shortcuts", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
    }
    val shortcut = ShortcutInfoCompat.Builder(context, id)
        .setShortLabel("Atmos ($label)")
        .setLongLabel("Atmos Weather - $label")
        .setIcon(IconCompat.createWithResource(context, iconRes))
        .setIntent(intent)
        .build()

    val pinned = ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    Toast.makeText(
        context,
        if (pinned) "Shortcut request sent to launcher" else "Could not pin shortcut",
        Toast.LENGTH_SHORT
    ).show()
}

@Composable
private fun SettingsCategoryCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            shape = MaterialTheme.shapes.large
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                content()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> UnitSelectorRow(
    label: String,
    icon: ImageVector,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    testTagPrefix: String,
    leadingBadge: (@Composable (T) -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEachIndexed { idx, (option, optLabel) ->
                val isSelected = option == selected
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelect(option) },
                    leadingIcon = if (leadingBadge != null) {
                        { leadingBadge(option) }
                    } else null,
                    label = { Text(optLabel, fontSize = 11.sp) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("${testTagPrefix}_$idx"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
private fun SettingActionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PermissionStatusItem(
    title: String,
    description: String,
    icon: ImageVector,
    isGranted: Boolean,
    testTag: String,
    onRequest: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (isGranted) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }

        if (isGranted) {
            Surface(
                color = Color(0xFF4CAF50).copy(alpha = 0.2f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("${testTag}_granted")
            ) {
                Text(
                    text = "Granted",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF2E7D32),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        } else {
            Button(
                onClick = onRequest,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 42.dp)
                    .testTag(testTag),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary
                )
            ) {
                Text("Allow", fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}
