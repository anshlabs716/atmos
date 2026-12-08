package app.atmos.weather

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.atmos.weather.data.model.ThemeMode
import app.atmos.weather.ui.locations.LocationsViewModel
import app.atmos.weather.ui.navigation.AppNavigation
import app.atmos.weather.ui.onboarding.FirstBootPermissionsScreen
import app.atmos.weather.ui.radar.RadarViewModel
import app.atmos.weather.ui.settings.SettingsViewModel
import app.atmos.weather.ui.theme.AtmosTheme
import app.atmos.weather.ui.weather.WeatherViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as AtmosApplication
        val repository = app.weatherRepository

        val weatherViewModel by viewModels<WeatherViewModel> {
            WeatherViewModel.Factory(repository)
        }
        val radarViewModel by viewModels<RadarViewModel> {
            RadarViewModel.Factory(repository)
        }
        val locationsViewModel by viewModels<LocationsViewModel> {
            LocationsViewModel.Factory(repository)
        }
        val settingsViewModel by viewModels<SettingsViewModel> {
            SettingsViewModel.Factory(repository)
        }

        setContent {
            val loadedPreferences by settingsViewModel.loadedUserPreferences.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()

            val preferences = loadedPreferences
            if (preferences == null) {
                AtmosTheme(darkTheme = systemDark) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    )
                }
                return@setContent
            }

            val isDark = when (preferences.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Once onboarding is complete, automatically update GPS weather on launch if permitted
            LaunchedEffect(preferences.onboardingCompleted) {
                if (preferences.onboardingCompleted) {
                    val hasFine = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.ACCESS_FINE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    val hasCoarse = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
                    if (hasFine || hasCoarse) {
                        locationsViewModel.requestCurrentGpsLocation(
                            context = this@MainActivity,
                            onSuccess = { weatherViewModel.refresh() },
                            onError = {}
                        )
                    }
                }
            }

            AtmosTheme(
                darkTheme = isDark,
                dynamicColor = preferences.dynamicColor,
                palette = preferences.themePalette,
                cornerRadius = preferences.cornerRadius
            ) {
                Crossfade(
                    targetState = preferences.onboardingCompleted,
                    label = "onboarding_root_transition"
                ) { completed ->
                    if (!completed) {
                        FirstBootPermissionsScreen(
                            preferences = preferences,
                            onSetTempUnit = { settingsViewModel.setTempUnit(it) },
                            onSetSpeedUnit = { settingsViewModel.setSpeedUnit(it) },
                            onLocationGranted = {
                                locationsViewModel.requestCurrentGpsLocation(
                                    context = this@MainActivity,
                                    onSuccess = { weatherViewModel.refresh() },
                                    onError = {}
                                )
                            },
                            onComplete = { settingsViewModel.completeOnboarding() }
                        )
                    } else {
                        AppNavigation(
                            weatherViewModel = weatherViewModel,
                            radarViewModel = radarViewModel,
                            locationsViewModel = locationsViewModel,
                            settingsViewModel = settingsViewModel
                        )
                    }
                }
            }
        }
    }
}
