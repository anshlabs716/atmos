package app.atmos.weather.ui.radar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.atmos.weather.data.model.DefaultBasemapPref
import app.atmos.weather.data.model.DefaultRadarLayerPref
import app.atmos.weather.data.model.LocationItem
import app.atmos.weather.data.model.UserPreferences
import app.atmos.weather.data.repository.WeatherRepository
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BasemapType(val displayName: String, val attribution: String) {
    OPEN_STREET_MAP("Street Map", "© CARTO © OpenStreetMap"),
    ESRI_TOPO("Dark Vector", "© CartoDB © OpenStreetMap"),
    ESRI_IMAGERY("Satellite Imagery", "Tiles © Esri — Earthstar Geographics")
}

enum class RadarLayer(val label: String, val unit: String) {
    PRECIPITATION("Precipitation Radar", "dBZ"),
    WIND("Wind Stream", "km/h"),
    CLOUDS("Cloud Satellite", "%"),
    TEMPERATURE("Temperature Map", "°")
}

@Serializable
data class DeviceGpsPoint(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val label: String
)

data class MapCameraTarget(
    val latitude: Double,
    val longitude: Double,
    val zoom: Float,
    val token: Long = System.nanoTime()
)

data class InspectedMapPoint(
    val location: LocationItem,
    val isLoading: Boolean = true,
    val tempCelsius: Double? = null,
    val windKmh: Double? = null,
    val precipMm: Double? = null,
    val weatherCode: Int = 0
)

data class RealRadarFrame(
    val id: Int,
    val timestampSeconds: Long,
    val timeLabel: String,
    val isPast: Boolean,
    val isNowcast: Boolean,
    val path: String = "",
    val satellitePath: String = ""
)

@Serializable
data class RadarGridPoint(
    val lat: Double,
    val lon: Double,
    val tempC: Double,
    val windKmh: Double,
    val windDirDeg: Double
)

@Serializable
internal data class RainViewerApiResponse(
    val version: String? = null,
    val generated: Long = 0L,
    val host: String = "https://tilecache.rainviewer.com",
    val radar: RainViewerRadarData? = null,
    val satellite: RainViewerSatelliteData? = null
)

@Serializable
internal data class RainViewerRadarData(
    val past: List<RainViewerFrame>? = null,
    val nowcast: List<RainViewerFrame>? = null
)

@Serializable
internal data class RainViewerSatelliteData(
    val infrared: List<RainViewerFrame>? = null
)

@Serializable
internal data class RainViewerFrame(
    val time: Long,
    val path: String
)

@Serializable
internal data class OpenMeteoGridItem(
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val current: OpenMeteoGridCurrent? = null
)

@Serializable
internal data class OpenMeteoGridCurrent(
    @SerialName("temperature_2m") val temperature2m: Double = 0.0,
    @SerialName("wind_speed_10m") val windSpeed10m: Double = 0.0,
    @SerialName("wind_direction_10m") val windDirection10m: Double = 0.0,
    @SerialName("weather_code") val weatherCode: Int = 0,
    val precipitation: Double = 0.0
)

class RadarViewModel(
    private val repository: WeatherRepository,
    private val httpClient: HttpClient = createHttpClient()
) : ViewModel() {

    val tileLoader = RadarTileLoader(httpClient = httpClient, scope = viewModelScope)

    private val _selectedLocation = MutableStateFlow<LocationItem?>(null)
    val selectedLocation: StateFlow<LocationItem?> = _selectedLocation.asStateFlow()

    val savedLocations: StateFlow<List<LocationItem>> = repository.savedLocationsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userPreferences: StateFlow<UserPreferences> = repository.userPreferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferences())

    private val _selectedBasemap = MutableStateFlow(BasemapType.OPEN_STREET_MAP)
    val selectedBasemap: StateFlow<BasemapType> = _selectedBasemap.asStateFlow()

    private val _selectedLayer = MutableStateFlow(RadarLayer.PRECIPITATION)
    val selectedLayer: StateFlow<RadarLayer> = _selectedLayer.asStateFlow()

    private val _radarHost = MutableStateFlow("https://tilecache.rainviewer.com")
    val radarHost: StateFlow<String> = _radarHost.asStateFlow()

    private val _frames = MutableStateFlow<List<RealRadarFrame>>(getDefaultFrames())
    val frames: StateFlow<List<RealRadarFrame>> = _frames.asStateFlow()

    private val _currentFrameIndex = MutableStateFlow(4)
    val currentFrameIndex: StateFlow<Int> = _currentFrameIndex.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isLoadingRadar = MutableStateFlow(false)
    val isLoadingRadar: StateFlow<Boolean> = _isLoadingRadar.asStateFlow()

    private val _radarError = MutableStateFlow<String?>(null)
    val radarError: StateFlow<String?> = _radarError.asStateFlow()

    private val _gridPoints = MutableStateFlow<List<RadarGridPoint>>(emptyList())
    val gridPoints: StateFlow<List<RadarGridPoint>> = _gridPoints.asStateFlow()

    private val _myDeviceLocation = MutableStateFlow<DeviceGpsPoint?>(null)
    val myDeviceLocation: StateFlow<DeviceGpsPoint?> = _myDeviceLocation.asStateFlow()

    private val _isLocatingGps = MutableStateFlow(false)
    val isLocatingGps: StateFlow<Boolean> = _isLocatingGps.asStateFlow()

    private val _recenterToGpsEvent = MutableStateFlow(0)
    val recenterToGpsEvent: StateFlow<Int> = _recenterToGpsEvent.asStateFlow()

    private val _inspectedMapPoint = MutableStateFlow<InspectedMapPoint?>(null)
    val inspectedMapPoint: StateFlow<InspectedMapPoint?> = _inspectedMapPoint.asStateFlow()

    // Persisted map camera across tab transitions so panning/zooming never resets abruptly
    private val _cameraTarget = MutableStateFlow<MapCameraTarget?>(null)
    val cameraTarget: StateFlow<MapCameraTarget?> = _cameraTarget.asStateFlow()

    var lastCameraLat: Double = 51.5074
        private set
    var lastCameraLon: Double = -0.1278
        private set
    var lastCameraZoom: Float = 9.5f
        private set
    var hasCameraMovedByUser: Boolean = false
        private set

    // Inline Map Search state
    private val _radarSearchQuery = MutableStateFlow("")
    val radarSearchQuery: StateFlow<String> = _radarSearchQuery.asStateFlow()

    private val _radarSearchResults = MutableStateFlow<List<LocationItem>>(emptyList())
    val radarSearchResults: StateFlow<List<LocationItem>> = _radarSearchResults.asStateFlow()

    private val _isSearchingMap = MutableStateFlow(false)
    val isSearchingMap: StateFlow<Boolean> = _isSearchingMap.asStateFlow()

    private val _zoomLevel = MutableStateFlow(1f)
    val zoomLevel: StateFlow<Float> = _zoomLevel.asStateFlow()

    private var playbackJob: Job? = null
    private var inspectJob: Job? = null
    private var searchJob: Job? = null
    private var hasUserChangedBasemap = false
    private var hasUserChangedLayer = false

    companion object {
        fun createHttpClient(): HttpClient {
            return HttpClient {
                install(ContentNegotiation) {
                    json(Json { ignoreUnknownKeys = true; isLenient = true })
                }
                install(HttpTimeout) {
                    requestTimeoutMillis = 12000
                    connectTimeoutMillis = 8000
                }
            }
        }
    }

    init {
        viewModelScope.launch {
            repository.userPreferencesFlow.collect { prefs ->
                if (!hasUserChangedBasemap) {
                    _selectedBasemap.value = when (prefs.defaultBasemap) {
                        DefaultBasemapPref.STREET -> BasemapType.OPEN_STREET_MAP
                        DefaultBasemapPref.DARK -> BasemapType.ESRI_TOPO
                        DefaultBasemapPref.SATELLITE -> BasemapType.ESRI_IMAGERY
                    }
                }
                if (!hasUserChangedLayer) {
                    _selectedLayer.value = when (prefs.defaultRadarLayer) {
                        DefaultRadarLayerPref.PRECIPITATION -> RadarLayer.PRECIPITATION
                        DefaultRadarLayerPref.WIND -> RadarLayer.WIND
                        DefaultRadarLayerPref.CLOUDS -> RadarLayer.CLOUDS
                        DefaultRadarLayerPref.TEMPERATURE -> RadarLayer.TEMPERATURE
                    }
                }
            }
        }
        viewModelScope.launch {
            combine(
                repository.savedLocationsFlow,
                repository.selectedLocationIdFlow
            ) { locations, selectedId ->
                locations.find { it.id == selectedId } ?: locations.firstOrNull()
            }.distinctUntilChanged().collect { target ->
                _selectedLocation.value = target
                if (target != null) {
                    if (!hasCameraMovedByUser) {
                        lastCameraLat = target.latitude
                        lastCameraLon = target.longitude
                        lastCameraZoom = if (target.isCurrentLocation) 10.5f else 9.0f
                        _cameraTarget.value = MapCameraTarget(
                            latitude = target.latitude,
                            longitude = target.longitude,
                            zoom = lastCameraZoom
                        )
                    }
                    if (target.isCurrentLocation) {
                        _myDeviceLocation.value = DeviceGpsPoint(
                            latitude = target.latitude,
                            longitude = target.longitude,
                            accuracyMeters = 50f,
                            label = target.name
                        )
                    }
                    fetchRegionalGrid(target.latitude, target.longitude)
                }
            }
        }
        viewModelScope.launch {
            fetchLiveRadarFrames()
        }
    }

    fun updateCameraPosition(lat: Double, lon: Double, zoom: Float, byUser: Boolean = true) {
        lastCameraLat = lat
        lastCameraLon = lon
        lastCameraZoom = zoom
        if (byUser) {
            hasCameraMovedByUser = true
        }
    }

    fun flyToCoordinate(lat: Double, lon: Double, zoom: Float) {
        lastCameraLat = lat
        lastCameraLon = lon
        lastCameraZoom = zoom
        _cameraTarget.value = MapCameraTarget(lat, lon, zoom)
    }

    fun onRadarSearchQueryChange(query: String) {
        _radarSearchQuery.value = query
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _radarSearchResults.value = emptyList()
            _isSearchingMap.value = false
            return
        }
        searchJob = viewModelScope.launch {
            _isSearchingMap.value = true
            delay(320)
            val result = repository.searchCities(query)
            _radarSearchResults.value = result.getOrDefault(emptyList())
            _isSearchingMap.value = false
        }
    }

    fun clearRadarSearch() {
        searchJob?.cancel()
        _radarSearchQuery.value = ""
        _radarSearchResults.value = emptyList()
        _isSearchingMap.value = false
    }

    fun selectSearchResult(context: android.content.Context, location: LocationItem) {
        clearRadarSearch()
        flyToCoordinate(location.latitude, location.longitude, 10.5f)
        inspectMapCoordinate(context, location.latitude, location.longitude)
        viewModelScope.launch {
            fetchRegionalGrid(location.latitude, location.longitude)
        }
    }

    fun selectBasemap(basemap: BasemapType) {
        hasUserChangedBasemap = true
        _selectedBasemap.value = basemap
    }

    fun selectLayer(layer: RadarLayer) {
        hasUserChangedLayer = true
        _selectedLayer.value = layer
        if ((layer == RadarLayer.WIND || layer == RadarLayer.TEMPERATURE) && _gridPoints.value.isEmpty()) {
            val center = _myDeviceLocation.value?.let { it.latitude to it.longitude }
                ?: _selectedLocation.value?.let { it.latitude to it.longitude }
            center?.let { (lat, lon) ->
                viewModelScope.launch { fetchRegionalGrid(lat, lon) }
            }
        }
    }

    fun locateMyDevice(
        context: android.content.Context,
        saveAndSelectGpsCity: Boolean = false,
        recenterMap: Boolean = true,
        onError: ((String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _isLocatingGps.value = true
            try {
                val fix = app.atmos.weather.data.location.LocationHelper.acquireBestDeviceLocation(context)
                if (fix != null) {
                    val resolved = app.atmos.weather.data.location.LocationHelper.reverseGeocode(
                        context = context,
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        httpClient = httpClient
                    )
                    _myDeviceLocation.value = DeviceGpsPoint(
                        latitude = fix.latitude,
                        longitude = fix.longitude,
                        accuracyMeters = if (fix.hasAccuracy()) fix.accuracy else 45f,
                        label = resolved.name
                    )
                    if (saveAndSelectGpsCity) {
                        repository.addLocation(resolved)
                        repository.setSelectedLocation(resolved.id)
                        repository.updatePreferences { it.copy(useGpsLocation = true) }
                    }
                    if (recenterMap) {
                        flyToCoordinate(fix.latitude, fix.longitude, 11.0f)
                        _recenterToGpsEvent.value = _recenterToGpsEvent.value + 1
                    }
                    fetchRegionalGrid(fix.latitude, fix.longitude)
                } else {
                    onError?.invoke("GPS location unavailable. Check device Location settings.")
                }
            } catch (e: Exception) {
                onError?.invoke("Unable to detect location: ${e.localizedMessage ?: "error"}")
            } finally {
                _isLocatingGps.value = false
            }
        }
    }

    fun inspectMapCoordinate(
        context: android.content.Context,
        lat: Double,
        lon: Double
    ) {
        inspectJob?.cancel()
        val placeholderLoc = LocationItem(
            id = "map_probe_${(lat * 1000).toInt()}_${(lon * 1000).toInt()}",
            name = "%.2f, %.2f".format(Locale.US, lat, lon),
            country = "",
            latitude = lat,
            longitude = lon,
            timezone = "auto"
        )
        _inspectedMapPoint.value = InspectedMapPoint(
            location = placeholderLoc,
            isLoading = true
        )

        inspectJob = viewModelScope.launch {
            try {
                val resolved = app.atmos.weather.data.location.LocationHelper.reverseGeocode(
                    context = context,
                    latitude = lat,
                    longitude = lon,
                    httpClient = httpClient
                ).copy(
                    id = "map_${(lat * 1000).toInt()}_${(lon * 1000).toInt()}",
                    isCurrentLocation = false
                )

                val spotResp = withContext(Dispatchers.IO) {
                    httpClient.get("https://api.open-meteo.com/v1/forecast") {
                        parameter("latitude", lat)
                        parameter("longitude", lon)
                        parameter("current", "temperature_2m,weather_code,wind_speed_10m,precipitation")
                    }.body<OpenMeteoGridItem>()
                }

                val cur = spotResp.current
                _inspectedMapPoint.value = InspectedMapPoint(
                    location = resolved,
                    isLoading = false,
                    tempCelsius = cur?.temperature2m,
                    windKmh = cur?.windSpeed10m,
                    precipMm = cur?.precipitation,
                    weatherCode = cur?.weatherCode ?: 0
                )
            } catch (_: Exception) {
                _inspectedMapPoint.value = InspectedMapPoint(
                    location = placeholderLoc,
                    isLoading = false
                )
            }
        }
    }

    fun clearInspectedPoint() {
        inspectJob?.cancel()
        _inspectedMapPoint.value = null
    }

    fun saveAndSelectLocation(location: LocationItem) {
        viewModelScope.launch {
            repository.addLocation(location)
            repository.setSelectedLocation(location.id)
        }
    }

    fun selectSavedLocationById(locationId: String) {
        viewModelScope.launch {
            val target = savedLocations.value.find { it.id == locationId }
            if (target != null) {
                flyToCoordinate(
                    lat = target.latitude,
                    lon = target.longitude,
                    zoom = if (target.isCurrentLocation) 11.0f else 9.5f
                )
            }
            repository.setSelectedLocation(locationId)
        }
    }

    fun selectFrame(index: Int) {
        val total = _frames.value.size
        if (total > 0) {
            _currentFrameIndex.value = index.coerceIn(0, total - 1)
        }
    }

    fun stepForward() {
        val total = _frames.value.size
        if (total > 0) {
            _currentFrameIndex.value = (_currentFrameIndex.value + 1) % total
        }
    }

    fun stepBackward() {
        val total = _frames.value.size
        if (total > 0) {
            _currentFrameIndex.value = if (_currentFrameIndex.value <= 0) total - 1 else _currentFrameIndex.value - 1
        }
    }

    fun togglePlayPause() {
        if (_isPlaying.value) {
            pause()
        } else {
            play()
        }
    }

    fun refreshRadar() {
        tileLoader.clearFailureBackoffs()
        viewModelScope.launch {
            fetchLiveRadarFrames()
            val center = _myDeviceLocation.value?.let { it.latitude to it.longitude }
                ?: _selectedLocation.value?.let { it.latitude to it.longitude }
            center?.let { (lat, lon) -> fetchRegionalGrid(lat, lon) }
        }
    }

    fun zoomIn() {
        _zoomLevel.value = (_zoomLevel.value + 0.5f).coerceAtMost(4f)
    }

    fun zoomOut() {
        _zoomLevel.value = (_zoomLevel.value - 0.5f).coerceAtLeast(0.5f)
    }

    fun resetView() {
        _zoomLevel.value = 1f
    }

    private fun play() {
        _isPlaying.value = true
        playbackJob = viewModelScope.launch {
            while (_isPlaying.value) {
                val frameDelay = userPreferences.value.radarPlaybackSpeed.delayMillis
                delay(frameDelay)
                val total = _frames.value.size
                if (total > 0) {
                    _currentFrameIndex.value = (_currentFrameIndex.value + 1) % total
                }
            }
        }
    }

    private fun pause() {
        _isPlaying.value = false
        playbackJob?.cancel()
        playbackJob = null
    }

    private suspend fun fetchLiveRadarFrames() = withContext(Dispatchers.IO) {
        _isLoadingRadar.value = true
        _radarError.value = null
        try {
            val response: RainViewerApiResponse = httpClient.get("https://api.rainviewer.com/public/weather-maps.json").body()
            _radarHost.value = response.host.ifBlank { "https://tilecache.rainviewer.com" }

            val parsedFrames = mutableListOf<RealRadarFrame>()
            val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())

            val past = response.radar?.past.orEmpty()
            val nowcast = response.radar?.nowcast.orEmpty()
            val satFrames = response.satellite?.infrared.orEmpty()
            val latestSatPath = satFrames.lastOrNull()?.path.orEmpty()

            var id = 0
            val pastSlice = past.takeLast(7)
            pastSlice.forEachIndexed { idx, frame ->
                val timeStr = formatter.format(Date(frame.time * 1000))
                val satIdx = (satFrames.size - pastSlice.size + idx).coerceAtLeast(0)
                val satPath = satFrames.getOrNull(satIdx)?.path ?: latestSatPath
                parsedFrames.add(
                    RealRadarFrame(
                        id = id++,
                        timestampSeconds = frame.time,
                        timeLabel = if (nowcast.isEmpty() && idx == pastSlice.lastIndex) "Now" else timeStr,
                        isPast = idx < pastSlice.lastIndex || nowcast.isNotEmpty(),
                        isNowcast = false,
                        path = frame.path,
                        satellitePath = satPath
                    )
                )
            }

            nowcast.take(3).forEachIndexed { idx, frame ->
                val label = if (idx == 0) "Now" else "+${(idx + 1) * 10}m"
                parsedFrames.add(
                    RealRadarFrame(
                        id = id++,
                        timestampSeconds = frame.time,
                        timeLabel = label,
                        isPast = false,
                        isNowcast = true,
                        path = frame.path,
                        satellitePath = latestSatPath
                    )
                )
            }

            if (parsedFrames.isNotEmpty()) {
                _frames.value = parsedFrames
                val nowIndex = parsedFrames.indexOfFirst { it.isNowcast }.let {
                    if (it >= 0) it else parsedFrames.lastIndex
                }
                _currentFrameIndex.value = nowIndex
            }
        } catch (e: Exception) {
            _radarError.value = "Radar feed offline • Tap retry"
        } finally {
            _isLoadingRadar.value = false
        }
    }

    private suspend fun fetchRegionalGrid(centerLat: Double, centerLon: Double) = withContext(Dispatchers.IO) {
        try {
            val offsets = listOf(-1.6, -0.8, 0.0, 0.8, 1.6)
            val lats = mutableListOf<Double>()
            val lons = mutableListOf<Double>()
            for (dLat in offsets) {
                for (dLon in offsets) {
                    val lat = (centerLat + dLat).coerceIn(-85.0, 85.0)
                    val lon = ((centerLon + dLon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0
                    lats.add(lat)
                    lons.add(lon)
                }
            }

            val items: List<OpenMeteoGridItem> = httpClient.get("https://api.open-meteo.com/v1/forecast") {
                parameter("latitude", lats.joinToString(",") { "%.2f".format(Locale.US, it) })
                parameter("longitude", lons.joinToString(",") { "%.2f".format(Locale.US, it) })
                parameter("current", "temperature_2m,wind_speed_10m,wind_direction_10m")
            }.body()

            _gridPoints.value = items.mapNotNull { item ->
                val cur = item.current ?: return@mapNotNull null
                RadarGridPoint(
                    lat = item.latitude,
                    lon = item.longitude,
                    tempC = cur.temperature2m,
                    windKmh = cur.windSpeed10m,
                    windDirDeg = cur.windDirection10m
                )
            }
        } catch (_: Exception) {
            // Non-fatal: precipitation & satellite layers still operate normally
        }
    }

    private fun getDefaultFrames(): List<RealRadarFrame> {
        val now = System.currentTimeMillis() / 1000
        return listOf(
            RealRadarFrame(0, now - 5400, "-90m", isPast = true, isNowcast = false),
            RealRadarFrame(1, now - 3600, "-60m", isPast = true, isNowcast = false),
            RealRadarFrame(2, now - 1800, "-30m", isPast = true, isNowcast = false),
            RealRadarFrame(3, now - 600, "-10m", isPast = true, isNowcast = false),
            RealRadarFrame(4, now, "Now", isPast = false, isNowcast = false),
            RealRadarFrame(5, now + 1200, "+20m", isPast = false, isNowcast = true),
            RealRadarFrame(6, now + 2400, "+40m", isPast = false, isNowcast = true)
        )
    }

    override fun onCleared() {
        super.onCleared()
        pause()
    }

    class Factory(private val repository: WeatherRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RadarViewModel(repository) as T
        }
    }
}
