package app.atmos.weather

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.atmos.weather.data.model.ThemeMode
import app.atmos.weather.ui.locations.LocationsViewModel
import app.atmos.weather.ui.navigation.AppNavigation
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

        val permissionLauncher = registerForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            val fineGranted = permissions[android.Manifest.permission.ACCESS_FINE_LOCATION] == true
            val coarseGranted = permissions[android.Manifest.permission.ACCESS_COARSE_LOCATION] == true
            if (fineGranted || coarseGranted) {
                locationsViewModel.requestCurrentGpsLocation(
                    context = this,
                    onSuccess = { weatherViewModel.refresh() },
                    onError = {}
                )
            }
        }

        // On first boot, immediately request location and notification permissions
        val hasFine = androidx.core.content.ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val hasCoarse = androidx.core.content.ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            val perms = mutableListOf(
                android.Manifest.permission.ACCESS_FINE_LOCATION,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            )
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                perms.add(android.Manifest.permission.POST_NOTIFICATIONS)
            }
            permissionLauncher.launch(perms.toTypedArray())
        } else {
            locationsViewModel.requestCurrentGpsLocation(
                context = this,
                onSuccess = { weatherViewModel.refresh() },
                onError = {}
            )
        }

        setContent {
            val preferences by settingsViewModel.userPreferences.collectAsStateWithLifecycle()

            val isDark = when (preferences.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            AtmosTheme(
                darkTheme = isDark,
                dynamicColor = preferences.dynamicColor,
                palette = preferences.themePalette,
                cornerRadius = preferences.cornerRadius
            ) {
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
