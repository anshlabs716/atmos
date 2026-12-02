package app.atmos.weather

import android.app.Application
import app.atmos.weather.data.local.PreferencesManager
import app.atmos.weather.data.local.WeatherCache
import app.atmos.weather.data.repository.WeatherRepository
import app.atmos.weather.workers.WeatherSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
            weatherCache = weatherCache
        )

        appScope.launch {
            WeatherSyncWorker.ensureChannels(this@AtmosApplication)
            val prefs = preferencesManager.userPreferencesFlow.first()
            WeatherSyncWorker.schedule(this@AtmosApplication, prefs.refreshInterval)
        }
    }
}
