package app.atmos.weather.data.model

import kotlinx.serialization.Serializable

@Serializable
enum class WeatherConditionGroup {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    FOG,
    DRIZZLE,
    RAIN,
    SNOW,
    THUNDERSTORM
}

@Serializable
enum class WeatherCondition(
    val title: String,
    val group: WeatherConditionGroup
) {
    CLEAR_SKY("Sunny & clear", WeatherConditionGroup.CLEAR),
    MAINLY_CLEAR("Mostly sunny", WeatherConditionGroup.CLEAR),
    PARTLY_CLOUDY("Sun & clouds", WeatherConditionGroup.PARTLY_CLOUDY),
    OVERCAST("Cloudy skies", WeatherConditionGroup.CLOUDY),
    FOG("Foggy & hazy", WeatherConditionGroup.FOG),
    DEPOSITING_RIME_FOG("Freezing fog", WeatherConditionGroup.FOG),
    LIGHT_DRIZZLE("Light drizzle", WeatherConditionGroup.DRIZZLE),
    MODERATE_DRIZZLE("Steady drizzle", WeatherConditionGroup.DRIZZLE),
    DENSE_DRIZZLE("Dense drizzle", WeatherConditionGroup.DRIZZLE),
    LIGHT_RAIN("Light rain", WeatherConditionGroup.RAIN),
    MODERATE_RAIN("Rain showers", WeatherConditionGroup.RAIN),
    HEAVY_RAIN("Heavy downpours", WeatherConditionGroup.RAIN),
    LIGHT_SNOW("Snow flurries", WeatherConditionGroup.SNOW),
    MODERATE_SNOW("Snow showers", WeatherConditionGroup.SNOW),
    HEAVY_SNOW("Heavy snowfall", WeatherConditionGroup.SNOW),
    THUNDERSTORM("Thunderstorms", WeatherConditionGroup.THUNDERSTORM),
    THUNDERSTORM_HAIL("Hail & thunderstorms", WeatherConditionGroup.THUNDERSTORM);

    companion object {
        fun fromWmoCode(code: Int): WeatherCondition {
            return when (code) {
                0 -> CLEAR_SKY
                1 -> MAINLY_CLEAR
                2 -> PARTLY_CLOUDY
                3 -> OVERCAST
                45, 48 -> FOG
                51, 53 -> LIGHT_DRIZZLE
                55 -> DENSE_DRIZZLE
                56, 57 -> LIGHT_DRIZZLE
                61 -> LIGHT_RAIN
                63 -> MODERATE_RAIN
                65, 66, 67, 80, 81, 82 -> HEAVY_RAIN
                71, 77, 85 -> LIGHT_SNOW
                73 -> MODERATE_SNOW
                75, 86 -> HEAVY_SNOW
                95 -> THUNDERSTORM
                96, 99 -> THUNDERSTORM_HAIL
                else -> PARTLY_CLOUDY
            }
        }

        fun toPlainEnglishDescription(
            code: Int,
            isDay: Boolean,
            precipProb: Int = 0,
            tempCelsius: Double = 20.0
        ): String {
            return when (code) {
                0 -> when {
                    !isDay -> "Starry, clear skies tonight"
                    tempCelsius >= 30.0 -> "Hot sunny day, stay hydrated"
                    tempCelsius >= 22.0 -> "Warm and sunny with clear blue skies"
                    tempCelsius <= 8.0 -> "Crisp, cold and sunny"
                    else -> "Bright sunny day with clear skies"
                }
                1 -> when {
                    !isDay -> "Mostly clear skies tonight"
                    precipProb > 30 -> "Mostly sunny with a slight chance of showers"
                    tempCelsius >= 28.0 -> "Warm with sunny intervals"
                    else -> "Mostly sunny day with a gentle breeze"
                }
                2 -> when {
                    !isDay -> "Passing clouds with moonlight"
                    precipProb >= 40 -> "Sunny with a chance of passing showers"
                    else -> "Pleasant mix of sunshine and clouds"
                }
                3 -> when {
                    !isDay -> "Cloudy and overcast tonight"
                    precipProb >= 50 -> "Gloomy overcast day with rain likely"
                    else -> "Cloudy and overcast, but mostly dry"
                }
                45, 48 -> "Foggy and hazy with reduced visibility"
                51, 53 -> "Light patchy drizzle, damp outside"
                55 -> "Steady dense drizzle, grab an umbrella"
                56, 57 -> "Freezing drizzle with icy patches"
                61 -> if (precipProb < 40) "Passing light showers" else "Light rain, umbrella advised"
                63 -> "Steady rain showers throughout the day"
                65 -> "Heavy downpours, wet roads ahead"
                66, 67 -> "Freezing rain with slick road conditions"
                71, 77 -> "Light gentle snow flurries"
                73 -> "Steady snow showers falling"
                75 -> "Heavy snowfall with snow on ground"
                80, 81 -> "Scattered rain showers passing by"
                82 -> "Heavy torrential rain downpours"
                85, 86 -> "Passing snow squalls"
                95 -> "Thunderstorms with lightning flashes"
                96, 99 -> "Severe storm with hail and heavy wind"
                else -> if (isDay) "Pleasant partly sunny day" else "Partly cloudy tonight"
            }
        }
    }
}

@Serializable
enum class PressureTrend(val label: String, val shortDescription: String) {
    RISING("Rising", "Generally brings improving, more settled weather"),
    FALLING("Falling", "Often accompanies incoming clouds, wind, or rain"),
    STEADY("Steady", "Stable atmospheric conditions persisting"),
    UNKNOWN("Steady", "Atmospheric baseline")
}

@Serializable
data class CurrentWeather(
    val temperature: Double,
    val apparentTemperature: Double,
    val weatherCode: Int,
    val condition: WeatherCondition,
    val isDay: Boolean,
    val humidity: Int,
    val windSpeed: Double,
    val windDirection: Double,
    val pressure: Double,
    val uvIndex: Double,
    val visibility: Double,
    val dewPoint: Double,
    val timestamp: Long,
    val pressureTrend: PressureTrend = PressureTrend.STEADY,
    val plainEnglishDescription: String = ""
)

@Serializable
data class HourlyForecast(
    val time: Long,
    val hourText: String,
    val temperature: Double,
    val weatherCode: Int,
    val condition: WeatherCondition,
    val precipitationProbability: Int,
    val precipitationAmount: Double,
    val isDay: Boolean
)

@Serializable
data class DailyForecast(
    val dateIso: String,
    val dayName: String,
    val weatherCode: Int,
    val condition: WeatherCondition,
    val tempMax: Double,
    val tempMin: Double,
    val precipitationProbabilityMax: Int,
    val precipitationSum: Double,
    val uvIndexMax: Double,
    val sunrise: String,
    val sunset: String
)

@Serializable
data class SunriseSunsetData(
    val sunriseTime: String,
    val sunsetTime: String,
    val sunriseEpoch: Long,
    val sunsetEpoch: Long,
    val sunProgress: Float, // 0.0f at sunrise, 1.0f at sunset, or negative/above 1 for night
    val isDay: Boolean,
    val daylightRemainingText: String,
    val daylightDurationText: String
)

@Serializable
data class WeatherOverview(
    val location: LocationItem,
    val current: CurrentWeather,
    val hourly: List<HourlyForecast>,
    val daily: List<DailyForecast>,
    val sunriseSunset: SunriseSunsetData,
    val airQuality: AirQualityData? = null,
    val alerts: List<WeatherAlert> = emptyList(),
    val isCached: Boolean = false,
    val fetchedAtEpochMillis: Long = System.currentTimeMillis(),
    val moonData: MoonData? = null,
    val daySummary: String = ""
)

fun formatDaySummary(overview: WeatherOverview, tempUnit: TemperatureUnit): String {
    val todayForecast = overview.daily.firstOrNull()
    val maxCelsius = todayForecast?.tempMax ?: overview.current.temperature
    val minCelsius = todayForecast?.tempMin ?: overview.current.temperature
    val formattedHigh = tempUnit.formatWithUnit(maxCelsius)
    val formattedLow = tempUnit.formatWithUnit(minCelsius)
    val precipProb = todayForecast?.precipitationProbabilityMax ?: 0
    val code = overview.current.weatherCode
    val uv = overview.current.uvIndex
    val wind = overview.current.windSpeed

    return when {
        code in listOf(95, 96, 99) ->
            "Thunderstorms active nearby with highs near $formattedHigh. Stay indoors if thunder is heard."
        precipProb >= 65 ->
            "Rain is likely today with highs near $formattedHigh and lows around $formattedLow."
        uv >= 8.0 && overview.current.isDay ->
            "Hot and sunny with highs around $formattedHigh and high UV — protect your skin."
        precipProb in 30..64 ->
            "A few passing showers possible today with highs near $formattedHigh."
        code in listOf(71, 73, 75, 77, 85, 86) ->
            "Snowy conditions today ranging from $formattedLow to $formattedHigh."
        wind >= 40.0 ->
            "Breezy conditions with strong gusts and highs near $formattedHigh."
        code == 0 || code == 1 ->
            "Clear, bright skies today with highs around $formattedHigh and lows near $formattedLow."
        else ->
            "A mix of sun and clouds with highs near $formattedHigh and lows around $formattedLow."
    }
}

