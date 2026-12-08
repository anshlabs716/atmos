package app.atmos.weather.auto

import android.text.SpannableString
import android.text.Spanned
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarLocation
import androidx.car.app.model.Distance
import androidx.car.app.model.DistanceSpan
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Metadata
import androidx.car.app.model.Place
import androidx.car.app.model.PlaceListMapTemplate
import androidx.car.app.model.PlaceMarker
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import app.atmos.weather.data.model.LocationItem
import app.atmos.weather.data.model.UserPreferences
import app.atmos.weather.data.model.WeatherOverview

class CarWeatherRadarScreen(
    carContext: CarContext,
    private val cities: List<LocationItem>,
    private val previews: Map<String, WeatherOverview>,
    private val activeOverview: WeatherOverview?,
    private val prefs: UserPreferences,
    private val onCitySelected: (LocationItem) -> Unit
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val anchorLoc = activeOverview?.location ?: cities.firstOrNull()
        val limit = runCatching {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_PLACE_LIST)
        }.getOrDefault(6).coerceAtLeast(2)

        val itemList = ItemList.Builder()
        cities.take(limit).forEach { city ->
            val preview = previews[city.id] ?: activeOverview?.takeIf { it.location.id == city.id }
            val labelText = if (preview != null) {
                CarWeatherFormatter.shortMarkerTemp(preview.current.temperature, prefs)
            } else {
                city.name.take(2).uppercase()
            }

            val marker = PlaceMarker.Builder()
                .setLabel(labelText)
                .setColor(if (city.id == anchorLoc?.id) CarColor.PRIMARY else CarColor.SECONDARY)
                .build()

            val place = Place.Builder(CarLocation.create(city.latitude, city.longitude))
                .setMarker(marker)
                .build()

            val distKm = if (anchorLoc != null) {
                CarWeatherFormatter.distanceKm(
                    anchorLoc.latitude,
                    anchorLoc.longitude,
                    city.latitude,
                    city.longitude
                )
            } else 0.1

            val conditionSummary = if (preview != null) {
                "${prefs.tempUnit.formatWithUnit(preview.current.temperature)} • ${preview.current.condition.title}"
            } else {
                city.displayName
            }
            val distanceSpannable = SpannableString("   • $conditionSummary").apply {
                setSpan(
                    DistanceSpan.create(Distance.create(distKm, Distance.UNIT_KILOMETERS)),
                    0,
                    1,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }

            itemList.addItem(
                Row.Builder()
                    .setTitle(city.name)
                    .addText(distanceSpannable)
                    .setMetadata(Metadata.Builder().setPlace(place).build())
                    .setOnClickListener {
                        onCitySelected(city)
                        screenManager.pop()
                    }
                    .build()
            )
        }

        if (cities.isEmpty()) {
            itemList.setNoItemsMessage("No saved locations yet")
        }

        val builder = PlaceListMapTemplate.Builder()
            .setTitle("Weather Map")
            .setHeaderAction(Action.BACK)
            .setItemList(itemList.build())

        if (anchorLoc != null) {
            builder.setAnchor(
                Place.Builder(CarLocation.create(anchorLoc.latitude, anchorLoc.longitude)).build()
            )
        }

        return builder.build()
    }
}

class CarHourlyScreen(
    carContext: CarContext,
    private val overview: WeatherOverview,
    private val prefs: UserPreferences
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val limit = runCatching {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        }.getOrDefault(6).coerceAtLeast(4)

        val listBuilder = ItemList.Builder()
        overview.hourly.take(limit).forEach { hour ->
            listBuilder.addItem(
                Row.Builder()
                    .setTitle(CarWeatherFormatter.formatHourlyTitle(hour, prefs))
                    .addText(CarWeatherFormatter.formatHourlySubtitle(hour, prefs))
                    .setImage(
                        CarWeatherFormatter.conditionCarIcon(carContext, hour.condition.group, hour.isDay),
                        Row.IMAGE_TYPE_SMALL
                    )
                    .setOnClickListener {
                        CarToast.makeText(carContext, hour.condition.title, CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )
        }

        return ListTemplate.Builder()
            .setTitle("${overview.location.name} Hourly")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}

class CarDailyScreen(
    carContext: CarContext,
    private val overview: WeatherOverview,
    private val prefs: UserPreferences
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val limit = runCatching {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        }.getOrDefault(6).coerceAtLeast(4)

        val listBuilder = ItemList.Builder()
        overview.daily.take(limit).forEach { day ->
            listBuilder.addItem(
                Row.Builder()
                    .setTitle(CarWeatherFormatter.formatDailyTitle(day, prefs))
                    .addText(CarWeatherFormatter.formatDailySubtitle(day))
                    .setImage(
                        CarWeatherFormatter.conditionCarIcon(carContext, day.condition.group, isDay = true),
                        Row.IMAGE_TYPE_SMALL
                    )
                    .setOnClickListener {
                        CarToast.makeText(carContext, day.condition.title, CarToast.LENGTH_SHORT).show()
                    }
                    .build()
            )
        }

        return ListTemplate.Builder()
            .setTitle("${overview.location.name} ${overview.daily.size}-Day")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}

class CarCitiesScreen(
    carContext: CarContext,
    private val cities: List<LocationItem>,
    private val previews: Map<String, WeatherOverview>,
    private val activeCityId: String?,
    private val prefs: UserPreferences,
    private val onSelectCity: (LocationItem) -> Unit,
    private val onUseGps: () -> Unit
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val limit = runCatching {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        }.getOrDefault(6).coerceAtLeast(4)

        val listBuilder = ItemList.Builder()
        listBuilder.addItem(
            Row.Builder()
                .setTitle("Use Current GPS Location")
                .addText("Acquire latest GPS weather")
                .setOnClickListener {
                    onUseGps()
                    screenManager.pop()
                }
                .build()
        )

        cities.take((limit - 1).coerceAtLeast(1)).forEach { city ->
            val preview = previews[city.id]
            val subtitle = if (preview != null) {
                "${prefs.tempUnit.formatWithUnit(preview.current.temperature)} • ${preview.current.condition.title}"
            } else {
                city.displayName
            }
            val activeTag = if (city.id == activeCityId) " (Active)" else ""
            listBuilder.addItem(
                Row.Builder()
                    .setTitle("${city.name}$activeTag")
                    .addText(subtitle)
                    .setOnClickListener {
                        onSelectCity(city)
                        screenManager.pop()
                    }
                    .build()
            )
        }

        return ListTemplate.Builder()
            .setTitle("Saved Cities")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}
