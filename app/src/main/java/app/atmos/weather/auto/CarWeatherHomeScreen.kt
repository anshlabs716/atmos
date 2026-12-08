package app.atmos.weather.auto

import android.Manifest
import android.content.pm.PackageManager
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Tab
import androidx.car.app.model.TabContents
import androidx.car.app.model.TabTemplate
import androidx.car.app.model.Template
import androidx.car.app.versioning.CarAppApiLevels
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import app.atmos.weather.AtmosApplication
import app.atmos.weather.R
import app.atmos.weather.data.location.LocationHelper
import app.atmos.weather.data.model.LocationItem
import app.atmos.weather.data.model.UserPreferences
import app.atmos.weather.data.model.WeatherOverview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

class CarWeatherHomeScreen(carContext: CarContext) : Screen(carContext) {

    private var activeTabId: String = TAB_NOW
    private var currentOverview: WeatherOverview? = null
    private var savedCities: List<LocationItem> = emptyList()
    private var cityWeatherMap: Map<String, WeatherOverview> = emptyMap()
    private var prefs: UserPreferences = UserPreferences()
    private var isLoading: Boolean = true
    private var errorMessage: String? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                observeWeatherState()
                refreshWeather(force = false)
            }
        })
    }

    private fun observeWeatherState() {
        val repo = (carContext.applicationContext as? AtmosApplication)?.weatherRepository ?: return
        lifecycleScope.launch {
            combine(
                repo.savedLocationsFlow,
                repo.selectedLocationIdFlow,
                repo.userPreferencesFlow
            ) { locations, selectedId, userPrefs ->
                Triple(locations, selectedId, userPrefs)
            }.collect { (locations, selectedId, userPrefs) ->
                savedCities = locations
                prefs = userPrefs
                val target = locations.find { it.id == selectedId } ?: locations.firstOrNull()
                if (target != null) {
                    val cached = repo.getCachedWeatherOrNull(target)
                    if (cached != null) {
                        currentOverview = cached
                        isLoading = false
                    }
                    invalidate()
                }
            }
        }
    }

    private fun refreshWeather(force: Boolean) {
        val repo = (carContext.applicationContext as? AtmosApplication)?.weatherRepository ?: return
        lifecycleScope.launch {
            if (currentOverview == null) {
                isLoading = true
                invalidate()
            }
            errorMessage = null

            val selected = repo.getSelectedLocation()
            val result = repo.fetchWeather(selected, forceRefresh = force)
            result.onSuccess { fresh ->
                currentOverview = fresh
                errorMessage = null
            }.onFailure { err ->
                if (currentOverview == null) {
                    errorMessage = err.localizedMessage ?: "Unable to fetch weather"
                } else {
                    CarToast.makeText(carContext, "Showing cached forecast", CarToast.LENGTH_SHORT).show()
                }
            }

            // Quietly populate city cache previews for Cities tab & Map markers
            val cities = repo.savedLocationsFlow.first()
            savedCities = cities
            supervisorScope {
                val previews = cities.take(6).map { loc ->
                    async {
                        val cached = repo.getCachedWeatherOrNull(loc)
                            ?: repo.fetchWeather(loc, forceRefresh = false).getOrNull()
                        cached?.let { loc.id to it }
                    }
                }.awaitAll().filterNotNull().toMap()
                if (previews.isNotEmpty()) {
                    cityWeatherMap = cityWeatherMap + previews
                }
            }

            isLoading = false
            invalidate()
        }
    }

    private fun updateGpsAndRefresh() {
        val hasLocation = ContextCompat.checkSelfPermission(
            carContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
            carContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasLocation) {
            CarToast.makeText(
                carContext,
                "Grant Location permission on phone for GPS weather",
                CarToast.LENGTH_LONG
            ).show()
            return
        }

        val repo = (carContext.applicationContext as? AtmosApplication)?.weatherRepository ?: return
        lifecycleScope.launch {
            isLoading = true
            invalidate()
            val fix = LocationHelper.acquireBestDeviceLocation(carContext)
            if (fix != null) {
                val resolved = LocationHelper.reverseGeocode(
                    context = carContext,
                    latitude = fix.latitude,
                    longitude = fix.longitude
                )
                repo.addLocation(resolved)
                repo.setSelectedLocation(resolved.id)
                CarToast.makeText(carContext, "Updated GPS: ${resolved.name}", CarToast.LENGTH_SHORT).show()
                refreshWeather(force = true)
            } else {
                isLoading = false
                CarToast.makeText(carContext, "GPS signal unavailable", CarToast.LENGTH_SHORT).show()
                invalidate()
            }
        }
    }

    private fun switchCity(location: LocationItem) {
        val repo = (carContext.applicationContext as? AtmosApplication)?.weatherRepository ?: return
        lifecycleScope.launch {
            repo.setSelectedLocation(location.id)
            activeTabId = TAB_NOW
            refreshWeather(force = false)
        }
    }

    private fun listRowLimit(): Int {
        return runCatching {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        }.getOrDefault(6).coerceAtLeast(4)
    }

    private fun openRadarMap() {
        screenManager.push(
            CarWeatherRadarScreen(
                carContext = carContext,
                cities = savedCities,
                previews = cityWeatherMap,
                activeOverview = currentOverview,
                prefs = prefs,
                onCitySelected = { loc -> switchCity(loc) }
            )
        )
    }

    override fun onGetTemplate(): Template {
        return if (carContext.carAppApiLevel >= CarAppApiLevels.LEVEL_6) {
            buildTabbedDashboardTemplate()
        } else {
            buildLegacyHubListTemplate()
        }
    }

    private fun buildTabbedDashboardTemplate(): Template {
        val overview = currentOverview
        val contentTemplate: Template = when (activeTabId) {
            TAB_HOURLY -> buildHourlyListTemplate(overview, embeddedInTab = true)
            TAB_DAILY -> buildDailyListTemplate(overview, embeddedInTab = true)
            TAB_CITIES -> buildCitiesListTemplate(embeddedInTab = true)
            else -> buildNowPaneTemplate(overview, embeddedInTab = true)
        }

        val nowIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_widget_sun)
        ).build()
        val hourlyIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_widget_partly_cloudy)
        ).build()
        val dailyIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_widget_cloud)
        ).build()
        val citiesIcon = CarIcon.Builder(
            IconCompat.createWithResource(carContext, R.drawable.ic_widget_refresh)
        ).build()

        return TabTemplate.Builder(object : TabTemplate.TabCallback {
            override fun onTabSelected(tabContentId: String) {
                activeTabId = tabContentId
                invalidate()
            }
        })
            .setHeaderAction(Action.APP_ICON)
            .addTab(
                Tab.Builder()
                    .setTitle("Now")
                    .setIcon(nowIcon)
                    .setContentId(TAB_NOW)
                    .build()
            )
            .addTab(
                Tab.Builder()
                    .setTitle("Hourly")
                    .setIcon(hourlyIcon)
                    .setContentId(TAB_HOURLY)
                    .build()
            )
            .addTab(
                Tab.Builder()
                    .setTitle("16-Day")
                    .setIcon(dailyIcon)
                    .setContentId(TAB_DAILY)
                    .build()
            )
            .addTab(
                Tab.Builder()
                    .setTitle("Cities")
                    .setIcon(citiesIcon)
                    .setContentId(TAB_CITIES)
                    .build()
            )
            .setActiveTabContentId(activeTabId)
            .setTabContents(TabContents.Builder(contentTemplate).build())
            .build()
    }

    private fun buildNowPaneTemplate(overview: WeatherOverview?, embeddedInTab: Boolean): PaneTemplate {
        val paneBuilder = Pane.Builder()

        if (isLoading && overview == null) {
            paneBuilder.setLoading(true)
        } else if (overview == null) {
            paneBuilder.addRow(
                Row.Builder()
                    .setTitle("Weather Unavailable")
                    .addText(errorMessage ?: "Connect to a network and tap Refresh.")
                    .build()
            )
            paneBuilder.addAction(
                Action.Builder()
                    .setTitle("Refresh")
                    .setFlags(Action.FLAG_PRIMARY)
                    .setOnClickListener { refreshWeather(force = true) }
                    .build()
            )
        } else {
            val today = overview.daily.firstOrNull()
            val tempStr = prefs.tempUnit.formatWithUnit(overview.current.temperature)
            val feelsStr = prefs.tempUnit.formatWithUnit(overview.current.apparentTemperature)
            val rangeStr = if (today != null) {
                " • H:${prefs.tempUnit.format(today.tempMax)} L:${prefs.tempUnit.format(today.tempMin)}"
            } else ""

            val heroIcon = CarWeatherFormatter.conditionCarIcon(
                carContext,
                overview.current.condition.group,
                overview.current.isDay
            )
            paneBuilder.setImage(heroIcon)

            paneBuilder.addRow(
                Row.Builder()
                    .setTitle("${overview.location.name}  •  $tempStr")
                    .addText("${overview.current.condition.title} • Feels $feelsStr$rangeStr")
                    .build()
            )

            paneBuilder.addRow(
                Row.Builder()
                    .setTitle("Road & Driving")
                    .addText(CarWeatherFormatter.buildDrivingAdvisory(overview, prefs))
                    .build()
            )

            val aqiPart = CarWeatherFormatter.buildAqiSummary(overview, prefs)?.let { " • $it" }.orEmpty()
            paneBuilder.addRow(
                Row.Builder()
                    .setTitle("Atmosphere")
                    .addText(
                        "Wind ${prefs.speedUnit.format(overview.current.windSpeed)} • Humidity ${overview.current.humidity}%$aqiPart"
                    )
                    .build()
            )

            paneBuilder.addRow(
                Row.Builder()
                    .setTitle("Precipitation")
                    .addText(CarWeatherFormatter.buildRainOutlookSummary(overview, prefs))
                    .build()
            )

            paneBuilder.addAction(
                Action.Builder()
                    .setTitle("Refresh")
                    .setFlags(Action.FLAG_PRIMARY)
                    .setOnClickListener { refreshWeather(force = true) }
                    .build()
            )
            paneBuilder.addAction(
                Action.Builder()
                    .setTitle("Weather Map")
                    .setBackgroundColor(CarColor.SECONDARY)
                    .setOnClickListener { openRadarMap() }
                    .build()
            )
        }

        val builder = PaneTemplate.Builder(paneBuilder.build())
        if (!embeddedInTab) {
            builder.setTitle(overview?.location?.name ?: "Atmos Weather")
            builder.setHeaderAction(Action.APP_ICON)
        }
        return builder.build()
    }

    private fun buildHourlyListTemplate(overview: WeatherOverview?, embeddedInTab: Boolean): ListTemplate {
        val listBuilder = ItemList.Builder()
        val limit = listRowLimit()
        if (overview != null && overview.hourly.isNotEmpty()) {
            overview.hourly.take(limit).forEach { hour ->
                val icon = CarWeatherFormatter.conditionCarIcon(
                    carContext,
                    hour.condition.group,
                    hour.isDay
                )
                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(CarWeatherFormatter.formatHourlyTitle(hour, prefs))
                        .addText(CarWeatherFormatter.formatHourlySubtitle(hour, prefs))
                        .setImage(icon, Row.IMAGE_TYPE_SMALL)
                        .setOnClickListener {
                            CarToast.makeText(
                                carContext,
                                "${prefs.timeFormat.formatTimeString(hour.hourText)}: ${hour.condition.title}, ${prefs.precipUnit.format(hour.precipitationAmount)}",
                                CarToast.LENGTH_SHORT
                            ).show()
                        }
                        .build()
                )
            }
        } else {
            listBuilder.setNoItemsMessage("Hourly forecast loading…")
        }

        val builder = ListTemplate.Builder()
            .setSingleList(listBuilder.build())
        if (!embeddedInTab) {
            builder.setTitle("Hourly Forecast")
            builder.setHeaderAction(Action.BACK)
        }
        return builder.build()
    }

    private fun buildDailyListTemplate(overview: WeatherOverview?, embeddedInTab: Boolean): ListTemplate {
        val listBuilder = ItemList.Builder()
        val limit = listRowLimit()
        if (overview != null && overview.daily.isNotEmpty()) {
            overview.daily.take(limit).forEach { day ->
                val icon = CarWeatherFormatter.conditionCarIcon(
                    carContext,
                    day.condition.group,
                    isDay = true
                )
                listBuilder.addItem(
                    Row.Builder()
                        .setTitle(CarWeatherFormatter.formatDailyTitle(day, prefs))
                        .addText(CarWeatherFormatter.formatDailySubtitle(day))
                        .setImage(icon, Row.IMAGE_TYPE_SMALL)
                        .setOnClickListener {
                            CarToast.makeText(
                                carContext,
                                "${day.dayName}: Sunrise ${prefs.timeFormat.formatTimeString(day.sunrise)} • Sunset ${prefs.timeFormat.formatTimeString(day.sunset)}",
                                CarToast.LENGTH_SHORT
                            ).show()
                        }
                        .build()
                )
            }
        } else {
            listBuilder.setNoItemsMessage("Extended forecast loading…")
        }

        val builder = ListTemplate.Builder()
            .setSingleList(listBuilder.build())
        if (!embeddedInTab) {
            builder.setTitle("Extended Outlook")
            builder.setHeaderAction(Action.BACK)
        }
        return builder.build()
    }

    private fun buildCitiesListTemplate(embeddedInTab: Boolean): ListTemplate {
        val listBuilder = ItemList.Builder()
        val limit = listRowLimit()

        listBuilder.addItem(
            Row.Builder()
                .setTitle("Use Current GPS Location")
                .addText("Refresh road & local weather at your vehicle")
                .setOnClickListener { updateGpsAndRefresh() }
                .build()
        )

        listBuilder.addItem(
            Row.Builder()
                .setTitle("Open Weather Map")
                .addText("View temperatures across saved cities on map")
                .setBrowsable(true)
                .setOnClickListener { openRadarMap() }
                .build()
        )

        val remainingSlots = (limit - 2).coerceAtLeast(1)
        savedCities.take(remainingSlots).forEach { city ->
            val preview = cityWeatherMap[city.id]
            val subtitle = if (preview != null) {
                "${prefs.tempUnit.formatWithUnit(preview.current.temperature)} • ${preview.current.condition.title}"
            } else {
                city.displayName
            }
            val titleSuffix = if (city.id == currentOverview?.location?.id) " (Active)" else ""
            val rowBuilder = Row.Builder()
                .setTitle("${city.name}$titleSuffix")
                .addText(subtitle)
                .setOnClickListener { switchCity(city) }
            if (preview != null) {
                rowBuilder.setImage(
                    CarWeatherFormatter.conditionCarIcon(
                        carContext,
                        preview.current.condition.group,
                        preview.current.isDay
                    ),
                    Row.IMAGE_TYPE_SMALL
                )
            }
            listBuilder.addItem(rowBuilder.build())
        }

        val builder = ListTemplate.Builder()
            .setSingleList(listBuilder.build())
        if (!embeddedInTab) {
            builder.setTitle("Saved Cities")
            builder.setHeaderAction(Action.BACK)
        }
        return builder.build()
    }

    private fun buildLegacyHubListTemplate(): Template {
        val overview = currentOverview
        val builder = ListTemplate.Builder()
            .setTitle(overview?.location?.name ?: "Atmos Weather")
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(
                        Action.Builder()
                            .setTitle("GPS")
                            .setOnClickListener { updateGpsAndRefresh() }
                            .build()
                    )
                    .addAction(
                        Action.Builder()
                            .setTitle("Refresh")
                            .setOnClickListener { refreshWeather(force = true) }
                            .build()
                    )
                    .build()
            )

        if (isLoading && overview == null) {
            return builder.setLoading(true).build()
        }

        val itemList = ItemList.Builder()
        if (overview != null) {
            itemList.addItem(
                Row.Builder()
                    .setTitle(
                        "${prefs.tempUnit.formatWithUnit(overview.current.temperature)} • ${overview.current.condition.title}"
                    )
                    .addText(CarWeatherFormatter.buildDrivingAdvisory(overview, prefs))
                    .setImage(
                        CarWeatherFormatter.conditionCarIcon(
                            carContext,
                            overview.current.condition.group,
                            overview.current.isDay
                        ),
                        Row.IMAGE_TYPE_SMALL
                    )
                    .build()
            )
            itemList.addItem(
                Row.Builder()
                    .setTitle("Hourly Forecast")
                    .addText(CarWeatherFormatter.buildRainOutlookSummary(overview, prefs))
                    .setBrowsable(true)
                    .setOnClickListener {
                        screenManager.push(CarHourlyScreen(carContext, overview, prefs))
                    }
                    .build()
            )
            itemList.addItem(
                Row.Builder()
                    .setTitle("${overview.daily.size}-Day Forecast")
                    .addText("Daily temperatures and rain probabilities")
                    .setBrowsable(true)
                    .setOnClickListener {
                        screenManager.push(CarDailyScreen(carContext, overview, prefs))
                    }
                    .build()
            )
        }

        itemList.addItem(
            Row.Builder()
                .setTitle("Weather Map")
                .addText("View live city temperatures on map")
                .setBrowsable(true)
                .setOnClickListener { openRadarMap() }
                .build()
        )
        itemList.addItem(
            Row.Builder()
                .setTitle("Saved Cities (${savedCities.size})")
                .addText("Switch active forecast location")
                .setBrowsable(true)
                .setOnClickListener {
                    screenManager.push(
                        CarCitiesScreen(
                            carContext = carContext,
                            cities = savedCities,
                            previews = cityWeatherMap,
                            activeCityId = overview?.location?.id,
                            prefs = prefs,
                            onSelectCity = { loc -> switchCity(loc) },
                            onUseGps = { updateGpsAndRefresh() }
                        )
                    )
                }
                .build()
        )

        return builder.setSingleList(itemList.build()).build()
    }

    companion object {
        private const val TAB_NOW = "tab_now"
        private const val TAB_HOURLY = "tab_hourly"
        private const val TAB_DAILY = "tab_daily"
        private const val TAB_CITIES = "tab_cities"
    }
}
