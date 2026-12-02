package app.atmos.weather.ui.locations

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.atmos.weather.data.model.DefaultLocations
import app.atmos.weather.data.model.LocationItem
import app.atmos.weather.data.repository.WeatherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LocationsViewModel(
    private val repository: WeatherRepository
) : ViewModel() {

    val savedLocations: StateFlow<List<LocationItem>> = repository.savedLocationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DefaultLocations)

    val selectedLocationId: StateFlow<String> = repository.selectedLocationIdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DefaultLocations.first().id)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<LocationItem>>(emptyList())
    val searchResults: StateFlow<List<LocationItem>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _isLocating = MutableStateFlow(false)
    val isLocating: StateFlow<Boolean> = _isLocating.asStateFlow()

    private var searchJob: Job? = null

    fun onQueryChange(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()

        if (query.trim().length < 2) {
            _searchResults.value = emptyList()
            _isSearching.value = false
            return
        }

        searchJob = viewModelScope.launch {
            _isSearching.value = true
            delay(350) // debounce typing
            val res = repository.searchCities(query)
            _searchResults.value = res.getOrDefault(emptyList())
            _isSearching.value = false
        }
    }

    fun addLocation(location: LocationItem) {
        viewModelScope.launch {
            repository.addLocation(location)
            _searchQuery.value = ""
            _searchResults.value = emptyList()
        }
    }

    fun removeLocation(locationId: String) {
        viewModelScope.launch {
            repository.removeLocation(locationId)
        }
    }

    fun selectLocation(locationId: String) {
        viewModelScope.launch {
            repository.setSelectedLocation(locationId)
        }
    }

    fun moveLocationUp(index: Int) {
        if (index > 0) {
            viewModelScope.launch {
                repository.reorderLocation(index, index - 1)
            }
        }
    }

    fun moveLocationDown(index: Int) {
        val size = savedLocations.value.size
        if (index < size - 1) {
            viewModelScope.launch {
                repository.reorderLocation(index, index + 1)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun requestCurrentGpsLocation(
        context: Context,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isLocating.value = true
            try {
                val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                if (locationManager == null) {
                    onError("Location service unavailable on this device")
                    _isLocating.value = false
                    return@launch
                }

                val fix: Location? = withContext(Dispatchers.IO) {
                    val lastKnown = listOf(
                        LocationManager.GPS_PROVIDER,
                        LocationManager.NETWORK_PROVIDER,
                        LocationManager.PASSIVE_PROVIDER
                    ).mapNotNull { provider ->
                        runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
                    }.maxByOrNull { it.time }

                    val isFresh = lastKnown != null && (System.currentTimeMillis() - lastKnown.time) < 5 * 60 * 1000L
                    if (isFresh) {
                        lastKnown
                    } else {
                        requestActiveFix(locationManager, context) ?: lastKnown
                    }
                }

                if (fix != null) {
                    val resolvedLocation = app.atmos.weather.data.location.LocationHelper.reverseGeocode(
                        context = context,
                        latitude = fix.latitude,
                        longitude = fix.longitude
                    )
                    repository.addLocation(resolvedLocation)
                    repository.setSelectedLocation(resolvedLocation.id)
                    repository.updatePreferences { it.copy(useGpsLocation = true) }
                    onSuccess()
                } else {
                    onError("Could not acquire GPS fix. Please ensure Location is enabled in device settings.")
                }
            } catch (e: Exception) {
                onError("Failed to acquire location: ${e.localizedMessage}")
            } finally {
                _isLocating.value = false
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestActiveFix(locationManager: LocationManager, context: Context): Location? {
        val candidateProviders = buildList {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                locationManager.allProviders.contains(LocationManager.FUSED_PROVIDER)
            ) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }

        for (provider in candidateProviders) {
            val result = kotlinx.coroutines.withTimeoutOrNull(4500L) {
                kotlinx.coroutines.suspendCancellableCoroutine<Location?> { cont ->
                    val cancelSignal = androidx.core.os.CancellationSignal()
                    cont.invokeOnCancellation { cancelSignal.cancel() }
                    try {
                        androidx.core.location.LocationManagerCompat.getCurrentLocation(
                            locationManager,
                            provider,
                            cancelSignal,
                            androidx.core.content.ContextCompat.getMainExecutor(context)
                        ) { loc ->
                            if (cont.isActive) {
                                cont.resumeWith(Result.success(loc))
                            }
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resumeWith(Result.success(null))
                    }
                }
            }
            if (result != null) return result
        }
        return null
    }

    class Factory(private val repository: WeatherRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LocationsViewModel(repository) as T
        }
    }
}
