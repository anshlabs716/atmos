package app.atmos.weather.data.repository

import app.atmos.weather.data.local.PreferencesManager
import app.atmos.weather.data.local.WeatherCache
import app.atmos.weather.data.model.LocationItem
import app.atmos.weather.data.model.UserPreferences
import app.atmos.weather.data.model.WeatherOverview
import app.atmos.weather.data.model.WeatherProviderType
import app.atmos.weather.data.provider.WeatherProvider
import app.atmos.weather.data.provider.WeatherProviderRegistry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class WeatherRepository(
    private val preferencesManager: PreferencesManager,
    private val weatherCache: WeatherCache,
    val providerRegistry: WeatherProviderRegistry = WeatherProviderRegistry(),
    private val onWeatherUpdated: ((WeatherOverview) -> Unit)? = null
) {
    val userPreferencesFlow: Flow<UserPreferences> = preferencesManager.userPreferencesFlow
    val savedLocationsFlow: Flow<List<LocationItem>> = preferencesManager.savedLocationsFlow
    val selectedLocationIdFlow: Flow<String> = preferencesManager.selectedLocationIdFlow

    suspend fun getSelectedLocation(): LocationItem {
        val locations = savedLocationsFlow.first()
        val selectedId = selectedLocationIdFlow.first()
        return locations.find { it.id == selectedId } ?: locations.first()
    }

    suspend fun setSelectedLocation(locationId: String) {
        preferencesManager.setSelectedLocationId(locationId)
        val locations = savedLocationsFlow.first()
        val prefs = userPreferencesFlow.first()
        val target = locations.find { it.id == locationId } ?: return
        val effectiveProvider = effectiveProviderType(prefs)
        val cached = weatherCache.getWeather("${target.id}_${effectiveProvider.name}")
            ?: weatherCache.getWeather("${target.id}_${WeatherProviderType.OPEN_METEO.name}")
        if (cached != null) {
            onWeatherUpdated?.invoke(cached)
        }
    }

    suspend fun addLocation(location: LocationItem) {
        val current = savedLocationsFlow.first().toMutableList()
        if (location.isCurrentLocation) {
            current.removeAll { it.isCurrentLocation }
            current.add(0, location)
            preferencesManager.saveLocations(current)
        } else if (current.none { it.id == location.id || (it.name == location.name && it.country == location.country) }) {
            current.add(location)
            preferencesManager.saveLocations(current)
        }
        preferencesManager.setSelectedLocationId(location.id)
    }

    suspend fun removeLocation(locationId: String) {
        val current = savedLocationsFlow.first().toMutableList()
        if (current.size > 1) {
            current.removeAll { it.id == locationId }
            preferencesManager.saveLocations(current)
            val selectedId = selectedLocationIdFlow.first()
            if (selectedId == locationId) {
                preferencesManager.setSelectedLocationId(current.first().id)
            }
        }
    }

    suspend fun reorderLocation(fromIndex: Int, toIndex: Int) {
        val current = savedLocationsFlow.first().toMutableList()
        if (fromIndex in current.indices && toIndex in current.indices && fromIndex != toIndex) {
            val item = current.removeAt(fromIndex)
            current.add(toIndex, item)
            preferencesManager.saveLocations(current)
        }
    }

    fun getActiveProvider(type: WeatherProviderType): WeatherProvider {
        return providerRegistry.getProvider(type)
    }

    private fun effectiveProviderType(prefs: UserPreferences): WeatherProviderType {
        // Never trap the user on an "API key needed" failure if they picked a keyed provider without a key yet
        return if (!prefs.providerType.isFreeNoKey && prefs.customApiKey.isBlank()) {
            WeatherProviderType.OPEN_METEO
        } else {
            prefs.providerType
        }
    }

    suspend fun fetchWeather(location: LocationItem, forceRefresh: Boolean = false): Result<WeatherOverview> {
        val prefs = userPreferencesFlow.first()
        val effectiveProvider = effectiveProviderType(prefs)
        val cacheKey = "${location.id}_${effectiveProvider.name}"
        val cached = weatherCache.getWeather(cacheKey)
            ?: weatherCache.getWeather("${location.id}_${WeatherProviderType.OPEN_METEO.name}")

        if (!forceRefresh && cached != null) {
            val cacheAge = System.currentTimeMillis() - cached.fetchedAtEpochMillis
            // Cache valid for 20 minutes if not forced
            if (cacheAge < 20 * 60 * 1000) {
                return Result.success(cached)
            }
        }

        val provider = providerRegistry.getProvider(effectiveProvider)
        var networkResult = provider.getFullWeather(location, prefs.customApiKey)

        // If a custom keyed provider fails (e.g. invalid/expired key), fall back gracefully to free Open-Meteo
        if (networkResult.isFailure && !effectiveProvider.isFreeNoKey) {
            val openMeteoFallback = providerRegistry.getProvider(WeatherProviderType.OPEN_METEO)
                .getFullWeather(location, "")
            if (openMeteoFallback.isSuccess) {
                networkResult = openMeteoFallback
            }
        }

        return if (networkResult.isSuccess) {
            val fresh = networkResult.getOrThrow().copy(isCached = false)
            weatherCache.saveWeather(fresh, cacheKeyOverride = cacheKey)
            onWeatherUpdated?.invoke(fresh)
            Result.success(fresh)
        } else {
            if (cached != null) {
                Result.success(cached.copy(isCached = true))
            } else {
                networkResult
            }
        }
    }

    suspend fun getCachedWeatherOrNull(location: LocationItem): WeatherOverview? {
        val prefs = userPreferencesFlow.first()
        val effectiveProvider = effectiveProviderType(prefs)
        return weatherCache.getWeather("${location.id}_${effectiveProvider.name}")
            ?: weatherCache.getWeather("${location.id}_${WeatherProviderType.OPEN_METEO.name}")
    }

    suspend fun getMostRecentCachedWeather(): WeatherOverview? = weatherCache.getMostRecentWeather()

    suspend fun clearWeatherCache(): Int = weatherCache.clearAllCache()

    suspend fun getCacheStats(): Pair<Int, Long> = weatherCache.getCacheStats()

    suspend fun searchCities(query: String): Result<List<LocationItem>> {
        val prefs = userPreferencesFlow.first()
        val provider = providerRegistry.getProvider(effectiveProviderType(prefs))
        return provider.searchLocations(query, prefs.customApiKey)
    }

    suspend fun testProviderConnection(type: WeatherProviderType, apiKey: String): Result<String> {
        val provider = providerRegistry.getProvider(type)
        return provider.testConnection(apiKey)
    }

    suspend fun updatePreferences(transform: (UserPreferences) -> UserPreferences) {
        preferencesManager.updatePreferences(transform)
    }
}
