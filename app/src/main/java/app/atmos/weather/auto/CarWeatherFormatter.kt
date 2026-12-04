package app.atmos.weather.auto

import android.content.Context
import androidx.car.app.model.CarIcon
import androidx.core.graphics.drawable.IconCompat
import app.atmos.weather.R
import app.atmos.weather.data.model.AqiScale
import app.atmos.weather.data.model.DailyForecast
import app.atmos.weather.data.model.HourlyForecast
import app.atmos.weather.data.model.UserPreferences
import app.atmos.weather.data.model.WeatherConditionGroup
import app.atmos.weather.data.model.WeatherOverview
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object CarWeatherFormatter {

    fun conditionDrawableRes(group: WeatherConditionGroup, isDay: Boolean): Int {
        return when (group) {
            WeatherConditionGroup.CLEAR -> if (isDay) R.drawable.ic_widget_sun else R.drawable.ic_widget_moon
            WeatherConditionGroup.PARTLY_CLOUDY -> R.drawable.ic_widget_partly_cloudy
            WeatherConditionGroup.CLOUDY, WeatherConditionGroup.FOG -> R.drawable.ic_widget_cloud
            WeatherConditionGroup.DRIZZLE, WeatherConditionGroup.RAIN -> R.drawable.ic_widget_rain
            WeatherConditionGroup.SNOW -> R.drawable.ic_widget_snow
            WeatherConditionGroup.THUNDERSTORM -> R.drawable.ic_widget_storm
        }
    }

    fun conditionCarIcon(
        context: Context,
        group: WeatherConditionGroup,
        isDay: Boolean
    ): CarIcon {
        val resId = conditionDrawableRes(group, isDay)
        return CarIcon.Builder(IconCompat.createWithResource(context, resId)).build()
    }

    fun buildDrivingAdvisory(overview: WeatherOverview, prefs: UserPreferences): String {
        val current = overview.current
        if (overview.alerts.isNotEmpty()) {
            val alert = overview.alerts.first()
            return "Alert: ${alert.title}"
        }
        return when {
            current.condition.group == WeatherConditionGroup.THUNDERSTORM ->
                "Storm Advisory — lightning, heavy gusts & slick roads"
            current.condition.group == WeatherConditionGroup.SNOW ->
                "Winter Risk — snow & possible icy road surfaces"
            current.condition.group == WeatherConditionGroup.FOG || current.visibility < 2.0 ->
                "Low Visibility — fog (${prefs.visibilityUnit.format(current.visibility)})"
            current.condition.group == WeatherConditionGroup.RAIN || current.condition.group == WeatherConditionGroup.DRIZZLE ->
                "Wet Roads — showers present, allow extra braking distance"
            current.windSpeed >= 40.0 ->
                "Strong Crosswinds — ${prefs.speedUnit.format(current.windSpeed)} gusts"
            current.temperature <= 1.0 ->
                "Near Freezing (${prefs.tempUnit.formatWithUnit(current.temperature)}) — watch bridges for ice"
            current.uvIndex >= 8.0 && current.isDay ->
                "High Glare & UV ${current.uvIndex.toInt()} — sunglasses advised"
            else ->
                "Clear Driving — visibility ${prefs.visibilityUnit.format(current.visibility)}"
        }
    }

    fun buildRainOutlookSummary(overview: WeatherOverview, prefs: UserPreferences): String {
        val nextRain = overview.hourly.take(6).maxByOrNull { it.precipitationProbability }
        return if (nextRain != null && nextRain.precipitationProbability >= 25) {
            val timeStr = prefs.timeFormat.formatTimeString(nextRain.hourText)
            "Rain peak ${nextRain.precipitationProbability}% around $timeStr"
        } else {
            "Dry roads expected over the next 6 hours"
        }
    }

    fun buildAqiSummary(overview: WeatherOverview, prefs: UserPreferences): String? {
        val aqi = overview.airQuality ?: return null
        return when (prefs.aqiScale) {
            AqiScale.US_EPA -> "AQI ${aqi.aqi} (${aqi.category.label})"
            AqiScale.EUROPEAN_EAQI -> {
                val band = when {
                    aqi.pm25 <= 10.0 -> "1 • Good"
                    aqi.pm25 <= 20.0 -> "2 • Fair"
                    aqi.pm25 <= 25.0 -> "3 • Mod"
                    aqi.pm25 <= 50.0 -> "4 • Poor"
                    else -> "5 • Very Poor"
                }
                "EAQI $band"
            }
        }
    }

    fun formatHourlyTitle(hour: HourlyForecast, prefs: UserPreferences): String {
        val time = prefs.timeFormat.formatTimeString(hour.hourText)
        val temp = prefs.tempUnit.formatWithUnit(hour.temperature)
        return "$time  •  $temp"
    }

    fun formatHourlySubtitle(hour: HourlyForecast, prefs: UserPreferences): String {
        val precip = prefs.precipUnit.format(hour.precipitationAmount)
        return "${hour.condition.title} • ${hour.precipitationProbability}% rain • $precip"
    }

    fun formatDailyTitle(day: DailyForecast, prefs: UserPreferences): String {
        val hi = prefs.tempUnit.format(day.tempMax)
        val lo = prefs.tempUnit.format(day.tempMin)
        return "${day.dayName}  •  $hi / $lo"
    }

    fun formatDailySubtitle(day: DailyForecast): String {
        return "${day.condition.title} • ${day.precipitationProbabilityMax}% chance of rain"
    }

    fun shortMarkerTemp(celsius: Double, prefs: UserPreferences): String {
        // Car App PlaceMarker text must be concise (<= 3 characters)
        val raw = prefs.tempUnit.format(celsius)
        return if (raw.length <= 3) raw else raw.take(3)
    }

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return (r * c).coerceAtLeast(0.1)
    }
}
