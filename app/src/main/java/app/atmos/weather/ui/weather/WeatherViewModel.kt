package app.atmos.weather.ui.weather

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.atmos.weather.data.model.DefaultLocations
import app.atmos.weather.data.model.LocationItem
import app.atmos.weather.data.model.UserPreferences
import app.atmos.weather.data.model.WeatherOverview
import app.atmos.weather.data.repository.WeatherRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Success(val overview: WeatherOverview) : WeatherUiState
    data class Error(val message: String, val cachedFallback: WeatherOverview? = null) : WeatherUiState
}

class WeatherViewModel(
    private val repository: WeatherRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<WeatherUiState>(WeatherUiState.Loading)
    val uiState: StateFlow<WeatherUiState> = _uiState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val userPreferences: StateFlow<UserPreferences> = repository.userPreferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    val savedLocations: StateFlow<List<LocationItem>> = repository.savedLocationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DefaultLocations)

    private val _selectedLocation = MutableStateFlow(DefaultLocations.first())
    val selectedLocation: StateFlow<LocationItem> = _selectedLocation.asStateFlow()

    init {
        // Reactively observe selected location changes across the whole app
        viewModelScope.launch {
            combine(
                repository.savedLocationsFlow,
                repository.selectedLocationIdFlow
            ) { locations, selectedId ->
                locations.find { it.id == selectedId } ?: locations.firstOrNull() ?: DefaultLocations.first()
            }.distinctUntilChanged().collect { targetLocation ->
                val prevId = _selectedLocation.value.id
                _selectedLocation.value = targetLocation
                if (prevId != targetLocation.id || _uiState.value !is WeatherUiState.Success) {
                    loadWeather(targetLocation, forceRefresh = false)
                }
            }
        }

        // Reactively observe provider and API key changes
        viewModelScope.launch {
            @OptIn(kotlinx.coroutines.FlowPreview::class)
            repository.userPreferencesFlow
                .map { it.providerType to it.customApiKey.trim() }
                .distinctUntilChanged()
                .debounce(400)
                .let { flow ->
                    var initialized = false
                    flow.collect { (provider, key) ->
                        if (!initialized) {
                            initialized = true
                            return@collect
                        }
                        if (provider.isFreeNoKey || key.length >= 8) {
                            loadWeather(_selectedLocation.value, forceRefresh = true)
                        }
                    }
                }
        }
    }

    fun selectLocation(location: LocationItem) {
        viewModelScope.launch {
            _selectedLocation.value = location
            repository.setSelectedLocation(location.id)
            loadWeather(location, forceRefresh = false)
        }
    }

    fun cycleNextLocation() {
        val locations = savedLocations.value
        if (locations.size <= 1) return
        val currentIndex = locations.indexOfFirst { it.id == _selectedLocation.value.id }
        val nextIndex = (currentIndex + 1) % locations.size
        selectLocation(locations[nextIndex])
    }

    fun cyclePrevLocation() {
        val locations = savedLocations.value
        if (locations.size <= 1) return
        val currentIndex = locations.indexOfFirst { it.id == _selectedLocation.value.id }
        val prevIndex = if (currentIndex <= 0) locations.size - 1 else currentIndex - 1
        selectLocation(locations[prevIndex])
    }

    fun refresh() {
        viewModelScope.launch {
            _isRefreshing.value = true
            val currentLoc = repository.getSelectedLocation()
            _selectedLocation.value = currentLoc
            loadWeather(currentLoc, forceRefresh = true)
            _isRefreshing.value = false
        }
    }

    private suspend fun loadWeather(location: LocationItem, forceRefresh: Boolean) {
        if (!forceRefresh && _uiState.value !is WeatherUiState.Success) {
            _uiState.value = WeatherUiState.Loading
        }

        val result = repository.fetchWeather(location, forceRefresh = forceRefresh)
        result.fold(
            onSuccess = { overview ->
                _uiState.value = WeatherUiState.Success(overview)
            },
            onFailure = { error ->
                val cached = (_uiState.value as? WeatherUiState.Success)?.overview
                _uiState.value = WeatherUiState.Error(
                    message = error.localizedMessage ?: "Failed to load weather data",
                    cachedFallback = cached
                )
            }
        )
    }

    class Factory(private val repository: WeatherRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WeatherViewModel(repository) as T
        }
    }
}
