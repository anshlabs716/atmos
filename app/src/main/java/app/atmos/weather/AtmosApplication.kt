package app.atmos.weather

import android.app.Application
import app.atmos.weather.data.local.PreferencesManager
import app.atmos.weather.data.local.WeatherCache
import app.atmos.weather.data.repository.WeatherRepository
import app.atmos.weather.widgets.AtmosWidgetUpdater
import app.atmos.weather.workers.WeatherSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AtmosApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var preferencesManager: PreferencesManager
        private set
    lateinit var weatherCache: WeatherCache
        private set
    lateinit var weatherRepository: WeatherRepository
        private set

    override fun onCreate() {
        super.onCreate()
        preferencesManager = PreferencesManager(this)
        weatherCache = WeatherCache(this)
        weatherRepository = WeatherRepository(
            preferencesManager = preferencesManager,
            weatherCache = weatherCache,
            onWeatherUpdated = { overview ->
                appScope.launch {
                    val prefs = preferencesManager.userPreferencesFlow.first()
                    AtmosWidgetUpdater.updateAllWidgets(this@AtmosApplication, overview, prefs)
                }
            }
        )

        appScope.launch {
            WeatherSyncWorker.ensureChannels(this@AtmosApplication)
            val prefs = preferencesManager.userPreferencesFlow.first()
            WeatherSyncWorker.schedule(this@AtmosApplication, prefs.refreshInterval)
        }

        // Keep pinned widgets synced whenever unit or time format preferences change
        appScope.launch {
            preferencesManager.userPreferencesFlow.collectLatest { prefs ->
                val selectedLoc = weatherRepository.getSelectedLocation()
                val cached = weatherRepository.getCachedWeatherOrNull(selectedLoc)
                if (cached != null) {
                    AtmosWidgetUpdater.updateAllWidgets(this@AtmosApplication, cached, prefs)
                }
            }
        }
    }
}
