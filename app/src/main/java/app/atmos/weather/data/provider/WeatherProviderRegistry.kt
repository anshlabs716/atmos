package app.atmos.weather.data.provider

import app.atmos.weather.data.astronomy.MoonCalculator
import app.atmos.weather.data.model.AirQualityData
import app.atmos.weather.data.model.AlertSeverity
import app.atmos.weather.data.model.AqiCategory
import app.atmos.weather.data.model.CurrentWeather
import app.atmos.weather.data.model.DailyForecast
import app.atmos.weather.data.model.HourlyForecast
import app.atmos.weather.data.model.LocationItem
import app.atmos.weather.data.model.PressureTrend
import app.atmos.weather.data.model.SunriseSunsetData
import app.atmos.weather.data.model.WeatherAlert
import app.atmos.weather.data.model.WeatherCondition
import app.atmos.weather.data.model.WeatherOverview
import app.atmos.weather.data.model.WeatherProviderType
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ln
import kotlin.math.roundToInt

class WeatherProviderRegistry(
    private val httpClient: HttpClient = OpenMeteoProvider.createDefaultHttpClient()
) {
    val openMeteo = OpenMeteoProvider(httpClient)
    val bomAustralia = BomWeatherProvider(httpClient, openMeteo)
    val openWeatherMap = OpenWeatherMapWeatherProvider(httpClient, openMeteo)
    val weatherApi = WeatherApiWeatherProvider(httpClient, openMeteo)

    fun getProvider(type: WeatherProviderType): WeatherProvider {
        return when (type) {
            WeatherProviderType.OPEN_METEO -> openMeteo
            WeatherProviderType.BOM_AUSTRALIA -> bomAustralia
            WeatherProviderType.OPEN_WEATHER_MAP -> openWeatherMap
            WeatherProviderType.WEATHER_API -> weatherApi
        }
    }
}

class BomWeatherProvider(
    private val client: HttpClient,
    private val delegate: OpenMeteoProvider
) : WeatherProvider {
    override val type: WeatherProviderType = WeatherProviderType.BOM_AUSTRALIA
    override val providerName: String = "Bureau of Meteorology (BOM)"
    override val attributionText: String = "Data from Australian Bureau of Meteorology (ACCESS models)"
    override val attributionUrl: String = "http://www.bom.gov.au/"
    override val requiresApiKey: Boolean = false

    override suspend fun getFullWeather(location: LocationItem, apiKey: String): Result<WeatherOverview> {
        val bomRes = delegate.getFullWeatherWithModel(location, modelOverride = "bom_access_global")
        return if (bomRes.isSuccess) bomRes else delegate.getFullWeather(location, apiKey)
    }

    override suspend fun searchLocations(query: String, apiKey: String): Result<List<LocationItem>> {
        return delegate.searchLocations(query, apiKey)
    }

    override suspend fun getAirQuality(latitude: Double, longitude: Double, apiKey: String): Result<AirQualityData> {
        return delegate.getAirQuality(latitude, longitude, apiKey)
    }

    override suspend fun getWeatherAlerts(latitude: Double, longitude: Double, apiKey: String): Result<List<WeatherAlert>> {
        return delegate.getWeatherAlerts(latitude, longitude, apiKey)
    }

    override suspend fun testConnection(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val response = client.get("https://api.open-meteo.com/v1/forecast") {
                parameter("latitude", -33.86)
                parameter("longitude", 151.20)
                parameter("models", "bom_access_global")
                parameter("current", "temperature_2m")
            }
            val elapsed = System.currentTimeMillis() - start
            if (response.status.value in 200..299) {
                Result.success("Connected to BOM ACCESS model successfully (${elapsed}ms)")
            } else {
                Result.failure(Exception("BOM service responded with HTTP ${response.status.value}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

// ==========================================
// OpenWeatherMap Live API Integration
// ==========================================
@Serializable
private data class OwmCurrentResponse(
    val weather: List<OwmWeatherDesc> = emptyList(),
    val main: OwmMain? = null,
    val visibility: Int? = 10000,
    val wind: OwmWind? = null,
    val sys: OwmSys? = null,
    val timezone: Int = 0,
    val dt: Long = 0L
)

@Serializable
private data class OwmWeatherDesc(val id: Int = 800, val main: String = "Clear", val description: String = "clear sky")

@Serializable
private data class OwmMain(
    val temp: Double = 20.0,
    @SerialName("feels_like") val feelsLike: Double = 20.0,
    @SerialName("temp_min") val tempMin: Double = 16.0,
    @SerialName("temp_max") val tempMax: Double = 24.0,
    val pressure: Double = 1013.0,
    val humidity: Int = 50
)

@Serializable
private data class OwmWind(val speed: Double = 0.0, val deg: Double = 0.0)

@Serializable
private data class OwmSys(val sunrise: Long = 0L, val sunset: Long = 0L)

@Serializable
private data class OwmForecastResponse(val list: List<OwmForecastItem> = emptyList())

@Serializable
private data class OwmForecastItem(
    val dt: Long = 0L,
    val main: OwmMain? = null,
    val weather: List<OwmWeatherDesc> = emptyList(),
    val pop: Double = 0.0,
    val rain: OwmRain? = null,
    val sys: OwmItemSys? = null
)

@Serializable
private data class OwmRain(@SerialName("3h") val threeHours: Double = 0.0)

@Serializable
private data class OwmItemSys(val pod: String = "d")

@Serializable
private data class OwmAirResponse(val list: List<OwmAirItem> = emptyList())

@Serializable
private data class OwmAirItem(val main: OwmAirMain? = null, val components: OwmAirComponents? = null)

@Serializable
private data class OwmAirMain(val aqi: Int = 1)

@Serializable
private data class OwmAirComponents(
    @SerialName("pm2_5") val pm25: Double = 5.0,
    val pm10: Double = 10.0,
    val o3: Double? = null,
    val no2: Double? = null
)

@Serializable
private data class OwmGeoItem(
    val name: String,
    val lat: Double,
    val lon: Double,
    val country: String = "",
    val state: String? = null
)

class OpenWeatherMapWeatherProvider(
    private val client: HttpClient,
    private val fallbackDelegate: OpenMeteoProvider
) : WeatherProvider {
    override val type: WeatherProviderType = WeatherProviderType.OPEN_WEATHER_MAP
    override val providerName: String = "OpenWeatherMap"
    override val attributionText: String = "Weather data by OpenWeatherMap.org"
    override val attributionUrl: String = "https://openweathermap.org/"
    override val requiresApiKey: Boolean = true

    override suspend fun getFullWeather(location: LocationItem, apiKey: String): Result<WeatherOverview> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("OpenWeatherMap API key is required. Add it in Settings → Weather Providers.")
                )
            }
            try {
                val curResp: OwmCurrentResponse = client.get("https://api.openweathermap.org/data/2.5/weather") {
                    parameter("lat", location.latitude)
                    parameter("lon", location.longitude)
                    parameter("appid", apiKey)
                    parameter("units", "metric")
                }.body()

                val forecastResp: OwmForecastResponse = client.get("https://api.openweathermap.org/data/2.5/forecast") {
                    parameter("lat", location.latitude)
                    parameter("lon", location.longitude)
                    parameter("appid", apiKey)
                    parameter("units", "metric")
                }.body()

                val main = curResp.main ?: throw IllegalStateException("Invalid OpenWeatherMap response")
                val owmCode = curResp.weather.firstOrNull()?.id ?: 800
                val wmoCode = mapOwmIdToWmo(owmCode)
                val zoneOffset = ZoneOffset.ofTotalSeconds(curResp.timezone)
                val nowEpoch = Instant.now().epochSecond
                val sunriseEpoch = curResp.sys?.sunrise ?: (nowEpoch - 14400)
                val sunsetEpoch = curResp.sys?.sunset ?: (nowEpoch + 14400)
                val isDay = nowEpoch in sunriseEpoch..sunsetEpoch

                val windSpeedKmh = (curResp.wind?.speed ?: 0.0) * 3.6
                val dewPoint = estimateDewPoint(main.temp, main.humidity)
                val visibilityKm = (curResp.visibility ?: 10000) / 1000.0

                val firstPop = ((forecastResp.list.firstOrNull()?.pop ?: 0.0) * 100).roundToInt()
                val currentWeather = CurrentWeather(
                    temperature = main.temp,
                    apparentTemperature = main.feelsLike,
                    weatherCode = wmoCode,
                    condition = WeatherCondition.fromWmoCode(wmoCode),
                    isDay = isDay,
                    humidity = main.humidity,
                    windSpeed = windSpeedKmh,
                    windDirection = curResp.wind?.deg ?: 0.0,
                    pressure = main.pressure,
                    uvIndex = if (isDay) 4.0 else 0.0,
                    visibility = visibilityKm,
                    dewPoint = dewPoint,
                    timestamp = System.currentTimeMillis(),
                    pressureTrend = PressureTrend.STEADY,
                    plainEnglishDescription = WeatherCondition.toPlainEnglishDescription(
                        code = wmoCode,
                        isDay = isDay,
                        precipProb = firstPop,
                        tempCelsius = main.temp
                    )
                )

                val timeFmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
                val hourly = forecastResp.list.take(8).mapIndexed { idx, item ->
                    val dt = Instant.ofEpochSecond(item.dt).atOffset(zoneOffset).toLocalDateTime()
                    val code = mapOwmIdToWmo(item.weather.firstOrNull()?.id ?: 800)
                    HourlyForecast(
                        time = item.dt,
                        hourText = if (idx == 0) "Now" else dt.format(timeFmt),
                        temperature = item.main?.temp ?: main.temp,
                        weatherCode = code,
                        condition = WeatherCondition.fromWmoCode(code),
                        precipitationProbability = (item.pop * 100).roundToInt(),
                        precipitationAmount = item.rain?.threeHours ?: 0.0,
                        isDay = item.sys?.pod != "n"
                    )
                }

                val sunriseFormatted = Instant.ofEpochSecond(sunriseEpoch).atOffset(zoneOffset).format(timeFmt)
                val sunsetFormatted = Instant.ofEpochSecond(sunsetEpoch).atOffset(zoneOffset).format(timeFmt)

                val groupedDays = forecastResp.list.groupBy {
                    Instant.ofEpochSecond(it.dt).atOffset(zoneOffset).toLocalDate()
                }
                val daily = groupedDays.entries.take(7).mapIndexed { idx, (date, items) ->
                    val maxT = items.maxOfOrNull { it.main?.tempMax ?: main.tempMax } ?: main.tempMax
                    val minT = items.minOfOrNull { it.main?.tempMin ?: main.tempMin } ?: main.tempMin
                    val maxPop = items.maxOfOrNull { (it.pop * 100).roundToInt() } ?: 0
                    val sumRain = items.sumOf { it.rain?.threeHours ?: 0.0 }
                    val repCode = mapOwmIdToWmo(items[items.size / 2].weather.firstOrNull()?.id ?: 800)
                    val dayName = when (idx) {
                        0 -> "Today"
                        1 -> "Tomorrow"
                        else -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    }
                    DailyForecast(
                        dateIso = date.toString(),
                        dayName = dayName,
                        weatherCode = repCode,
                        condition = WeatherCondition.fromWmoCode(repCode),
                        tempMax = maxT,
                        tempMin = minT,
                        precipitationProbabilityMax = maxPop,
                        precipitationSum = sumRain,
                        uvIndexMax = 4.0,
                        sunrise = sunriseFormatted,
                        sunset = sunsetFormatted
                    )
                }

                val sunProgress = if (sunsetEpoch > sunriseEpoch) {
                    ((nowEpoch - sunriseEpoch).toFloat() / (sunsetEpoch - sunriseEpoch)).coerceIn(-1f, 2f)
                } else 0.5f
                val daySeconds = (sunsetEpoch - sunriseEpoch).coerceAtLeast(0)
                val remaining = (sunsetEpoch - nowEpoch).coerceAtLeast(0)
                val sunriseSunset = SunriseSunsetData(
                    sunriseTime = sunriseFormatted,
                    sunsetTime = sunsetFormatted,
                    sunriseEpoch = sunriseEpoch,
                    sunsetEpoch = sunsetEpoch,
                    sunProgress = sunProgress,
                    isDay = isDay,
                    daylightRemainingText = if (isDay) "${remaining / 3600}h ${(remaining % 3600) / 60}m until sunset" else "Nighttime",
                    daylightDurationText = "${daySeconds / 3600}h ${(daySeconds % 3600) / 60}m daylight"
                )

                val airQuality = getAirQuality(location.latitude, location.longitude, apiKey).getOrNull()
                val moonData = MoonCalculator.calculateMoonData(System.currentTimeMillis(), zoneOffset.id)

                Result.success(
                    WeatherOverview(
                        location = location,
                        current = currentWeather,
                        hourly = hourly,
                        daily = daily,
                        sunriseSunset = sunriseSunset,
                        airQuality = airQuality,
                        alerts = emptyList(),
                        isCached = false,
                        fetchedAtEpochMillis = System.currentTimeMillis(),
                        moonData = moonData,
                        daySummary = currentWeather.plainEnglishDescription
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override suspend fun searchLocations(query: String, apiKey: String): Result<List<LocationItem>> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) return@withContext fallbackDelegate.searchLocations(query, apiKey)
            try {
                val items: List<OwmGeoItem> = client.get("https://api.openweathermap.org/geo/1.0/direct") {
                    parameter("q", query.trim())
                    parameter("limit", 8)
                    parameter("appid", apiKey)
                }.body()
                Result.success(items.mapIndexed { idx, res ->
                    LocationItem(
                        id = "owm_${res.name.lowercase()}_${idx}_${(res.lat * 100).toInt()}",
                        name = res.name,
                        country = res.country,
                        admin1 = res.state,
                        latitude = res.lat,
                        longitude = res.lon,
                        timezone = "auto"
                    )
                })
            } catch (_: Exception) {
                fallbackDelegate.searchLocations(query, apiKey)
            }
        }

    override suspend fun getAirQuality(latitude: Double, longitude: Double, apiKey: String): Result<AirQualityData> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) return@withContext fallbackDelegate.getAirQuality(latitude, longitude, apiKey)
            try {
                val resp: OwmAirResponse = client.get("https://api.openweathermap.org/data/2.5/air_pollution") {
                    parameter("lat", latitude)
                    parameter("lon", longitude)
                    parameter("appid", apiKey)
                }.body()
                val item = resp.list.firstOrNull() ?: throw IllegalStateException("No OWM air data")
                val owmScale = item.main?.aqi ?: 1 // 1..5
                val usApproxAqi = when (owmScale) {
                    1 -> 25
                    2 -> 65
                    3 -> 115
                    4 -> 165
                    else -> 220
                }
                Result.success(
                    AirQualityData(
                        aqi = usApproxAqi,
                        category = AqiCategory.fromAqi(usApproxAqi),
                        pm25 = item.components?.pm25 ?: 5.0,
                        pm10 = item.components?.pm10 ?: 10.0,
                        ozone = item.components?.o3,
                        nitrogenDioxide = item.components?.no2
                    )
                )
            } catch (e: Exception) {
                fallbackDelegate.getAirQuality(latitude, longitude, apiKey)
            }
        }

    override suspend fun getWeatherAlerts(latitude: Double, longitude: Double, apiKey: String): Result<List<WeatherAlert>> {
        return Result.success(emptyList())
    }

    override suspend fun testConnection(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter a valid API key"))
        }
        val start = System.currentTimeMillis()
        try {
            val response = client.get("https://api.openweathermap.org/data/2.5/weather?lat=51.5&lon=0.0&appid=$apiKey")
            val elapsed = System.currentTimeMillis() - start
            if (response.status.value in 200..299) {
                Result.success("OpenWeatherMap API key validated (${elapsed}ms)")
            } else {
                val errorBody = response.bodyAsText()
                Result.failure(Exception("Provider rejected key (HTTP ${response.status.value}): $errorBody"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun mapOwmIdToWmo(id: Int): Int = when (id) {
        in 200..232 -> 95
        in 300..321 -> 51
        in 500..501 -> 61
        in 502..531 -> 65
        in 600..601 -> 71
        in 602..622 -> 75
        in 701..781 -> 45
        800 -> 0
        801 -> 1
        802 -> 2
        803, 804 -> 3
        else -> 2
    }
}

// ==========================================
// WeatherAPI.com Live API Integration
// ==========================================
@Serializable
private data class WApiForecastResponse(
    val location: WApiLocation? = null,
    val current: WApiCurrent? = null,
    val forecast: WApiForecast? = null,
    val alerts: WApiAlerts? = null
)

@Serializable
private data class WApiLocation(@SerialName("tz_id") val tzId: String = "UTC")

@Serializable
private data class WApiCurrent(
    @SerialName("temp_c") val tempC: Double = 20.0,
    @SerialName("feelslike_c") val feelslikeC: Double = 20.0,
    @SerialName("is_day") val isDay: Int = 1,
    val condition: WApiCondition? = null,
    @SerialName("wind_kph") val windKph: Double = 0.0,
    @SerialName("wind_degree") val windDegree: Double = 0.0,
    @SerialName("pressure_mb") val pressureMb: Double = 1013.0,
    val humidity: Int = 50,
    @SerialName("vis_km") val visKm: Double = 10.0,
    val uv: Double = 1.0,
    @SerialName("air_quality") val airQuality: WApiAirQuality? = null
)

@Serializable
private data class WApiCondition(val code: Int = 1000, val text: String = "Sunny")

@Serializable
private data class WApiAirQuality(
    val pm2_5: Double = 5.0,
    val pm10: Double = 10.0,
    val o3: Double? = null,
    val no2: Double? = null,
    @SerialName("us-epa-index") val usEpaIndex: Int = 1
)

@Serializable
private data class WApiForecast(val forecastday: List<WApiForecastDay> = emptyList())

@Serializable
private data class WApiForecastDay(
    val date: String = "",
    val day: WApiDay? = null,
    val astro: WApiAstro? = null,
    val hour: List<WApiHour> = emptyList()
)

@Serializable
private data class WApiDay(
    @SerialName("maxtemp_c") val maxtempC: Double = 22.0,
    @SerialName("mintemp_c") val mintempC: Double = 14.0,
    @SerialName("totalprecip_mm") val totalprecipMm: Double = 0.0,
    @SerialName("daily_chance_of_rain") val chanceOfRain: Int = 0,
    val uv: Double = 2.0,
    val condition: WApiCondition? = null
)

@Serializable
private data class WApiAstro(
    val sunrise: String = "06:30 AM",
    val sunset: String = "06:30 PM",
    val moonrise: String = "08:00 PM",
    val moonset: String = "07:00 AM"
)

@Serializable
private data class WApiHour(
    @SerialName("time_epoch") val timeEpoch: Long = 0L,
    val time: String = "",
    @SerialName("temp_c") val tempC: Double = 20.0,
    @SerialName("is_day") val isDay: Int = 1,
    val condition: WApiCondition? = null,
    @SerialName("chance_of_rain") val chanceOfRain: Int = 0,
    @SerialName("precip_mm") val precipMm: Double = 0.0,
    @SerialName("dewpoint_c") val dewpointC: Double? = null
)

@Serializable
private data class WApiAlerts(val alert: List<WApiAlertItem> = emptyList())

@Serializable
private data class WApiAlertItem(
    val headline: String? = null,
    val severity: String? = null,
    val areas: String? = null,
    val event: String? = null,
    val effective: String? = null,
    val expires: String? = null,
    val desc: String? = null,
    val instruction: String? = null
)

@Serializable
private data class WApiSearchItem(
    val id: Long = 0L,
    val name: String = "",
    val region: String = "",
    val country: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0
)

class WeatherApiWeatherProvider(
    private val client: HttpClient,
    private val fallbackDelegate: OpenMeteoProvider
) : WeatherProvider {
    override val type: WeatherProviderType = WeatherProviderType.WEATHER_API
    override val providerName: String = "WeatherAPI"
    override val attributionText: String = "Weather data by WeatherAPI.com"
    override val attributionUrl: String = "https://www.weatherapi.com/"
    override val requiresApiKey: Boolean = true

    override suspend fun getFullWeather(location: LocationItem, apiKey: String): Result<WeatherOverview> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("WeatherAPI key is required. Add it in Settings → Weather Providers.")
                )
            }
            try {
                val resp: WApiForecastResponse = client.get("https://api.weatherapi.com/v1/forecast.json") {
                    parameter("key", apiKey)
                    parameter("q", "${location.latitude},${location.longitude}")
                    parameter("days", 7)
                    parameter("aqi", "yes")
                    parameter("alerts", "yes")
                }.body()

                val cur = resp.current ?: throw IllegalStateException("WeatherAPI current data missing")
                val tzId = resp.location?.tzId ?: "UTC"
                val wmoCode = mapWApiCodeToWmo(cur.condition?.code ?: 1000)
                val isDay = cur.isDay == 1
                val nowEpoch = Instant.now().epochSecond

                val allHours = resp.forecast?.forecastday.orEmpty().flatMap { it.hour }
                val upcomingHours = allHours.filter { it.timeEpoch >= nowEpoch - 3600 }.take(24)
                val firstDewPoint = upcomingHours.firstOrNull()?.dewpointC ?: estimateDewPoint(cur.tempC, cur.humidity)
                val firstPop = upcomingHours.firstOrNull()?.chanceOfRain ?: 0

                val currentWeather = CurrentWeather(
                    temperature = cur.tempC,
                    apparentTemperature = cur.feelslikeC,
                    weatherCode = wmoCode,
                    condition = WeatherCondition.fromWmoCode(wmoCode),
                    isDay = isDay,
                    humidity = cur.humidity,
                    windSpeed = cur.windKph,
                    windDirection = cur.windDegree,
                    pressure = cur.pressureMb,
                    uvIndex = cur.uv,
                    visibility = cur.visKm,
                    dewPoint = firstDewPoint,
                    timestamp = System.currentTimeMillis(),
                    pressureTrend = PressureTrend.STEADY,
                    plainEnglishDescription = WeatherCondition.toPlainEnglishDescription(
                        code = wmoCode,
                        isDay = isDay,
                        precipProb = firstPop,
                        tempCelsius = cur.tempC
                    )
                )

                val hourly = upcomingHours.mapIndexed { idx, h ->
                    val code = mapWApiCodeToWmo(h.condition?.code ?: 1000)
                    HourlyForecast(
                        time = h.timeEpoch,
                        hourText = if (idx == 0) "Now" else h.time.substringAfter(" ").take(5),
                        temperature = h.tempC,
                        weatherCode = code,
                        condition = WeatherCondition.fromWmoCode(code),
                        precipitationProbability = h.chanceOfRain,
                        precipitationAmount = h.precipMm,
                        isDay = h.isDay == 1
                    )
                }

                val todayAstro = resp.forecast?.forecastday?.firstOrNull()?.astro
                val sunriseStr = to24Hour(todayAstro?.sunrise ?: "06:30 AM")
                val sunsetStr = to24Hour(todayAstro?.sunset ?: "06:30 PM")

                val daily = resp.forecast?.forecastday.orEmpty().mapIndexed { idx, d ->
                    val code = mapWApiCodeToWmo(d.day?.condition?.code ?: 1000)
                    val date = runCatching { LocalDate.parse(d.date) }.getOrNull()
                    val dayName = when (idx) {
                        0 -> "Today"
                        1 -> "Tomorrow"
                        else -> date?.dayOfWeek?.getDisplayName(TextStyle.SHORT, Locale.getDefault()) ?: d.date
                    }
                    DailyForecast(
                        dateIso = d.date,
                        dayName = dayName,
                        weatherCode = code,
                        condition = WeatherCondition.fromWmoCode(code),
                        tempMax = d.day?.maxtempC ?: cur.tempC,
                        tempMin = d.day?.mintempC ?: cur.tempC,
                        precipitationProbabilityMax = d.day?.chanceOfRain ?: 0,
                        precipitationSum = d.day?.totalprecipMm ?: 0.0,
                        uvIndexMax = d.day?.uv ?: cur.uv,
                        sunrise = to24Hour(d.astro?.sunrise ?: "06:30 AM"),
                        sunset = to24Hour(d.astro?.sunset ?: "06:30 PM")
                    )
                }

                val sunriseSunset = SunriseSunsetData(
                    sunriseTime = sunriseStr,
                    sunsetTime = sunsetStr,
                    sunriseEpoch = nowEpoch - 14400,
                    sunsetEpoch = nowEpoch + 14400,
                    sunProgress = if (isDay) 0.5f else 1.2f,
                    isDay = isDay,
                    daylightRemainingText = if (isDay) "Daylight active" else "Nighttime",
                    daylightDurationText = "$sunriseStr – $sunsetStr"
                )

                val aq = cur.airQuality?.let {
                    val aqiVal = when (it.usEpaIndex) {
                        1 -> 28
                        2 -> 70
                        3 -> 125
                        4 -> 170
                        5 -> 240
                        else -> 320
                    }
                    AirQualityData(
                        aqi = aqiVal,
                        category = AqiCategory.fromAqi(aqiVal),
                        pm25 = it.pm2_5,
                        pm10 = it.pm10,
                        ozone = it.o3,
                        nitrogenDioxide = it.no2
                    )
                }

                val alerts = resp.alerts?.alert.orEmpty().mapIndexed { idx, a ->
                    val sev = when {
                        a.severity.equals("Extreme", true) -> AlertSeverity.CRITICAL
                        a.severity.equals("Severe", true) -> AlertSeverity.WARNING
                        a.severity.equals("Moderate", true) -> AlertSeverity.WATCH
                        else -> AlertSeverity.ADVISORY
                    }
                    WeatherAlert(
                        id = "wapi_alert_$idx",
                        title = a.event ?: a.headline ?: "Weather Advisory",
                        severity = sev,
                        description = a.desc ?: a.headline.orEmpty(),
                        source = "WeatherAPI Alerts",
                        effectiveTime = a.effective.orEmpty(),
                        expiresTime = a.expires.orEmpty(),
                        affectedArea = a.areas ?: location.displayName,
                        instruction = a.instruction ?: "Follow local weather guidance.",
                        officialUrl = "https://www.weatherapi.com/"
                    )
                }

                val moonData = MoonCalculator.calculateMoonData(System.currentTimeMillis(), tzId).let { base ->
                    base.copy(
                        moonriseTime = to24Hour(todayAstro?.moonrise ?: base.moonriseTime),
                        moonsetTime = to24Hour(todayAstro?.moonset ?: base.moonsetTime)
                    )
                }

                Result.success(
                    WeatherOverview(
                        location = location,
                        current = currentWeather,
                        hourly = hourly,
                        daily = daily,
                        sunriseSunset = sunriseSunset,
                        airQuality = aq,
                        alerts = alerts,
                        isCached = false,
                        fetchedAtEpochMillis = System.currentTimeMillis(),
                        moonData = moonData,
                        daySummary = currentWeather.plainEnglishDescription
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    override suspend fun searchLocations(query: String, apiKey: String): Result<List<LocationItem>> =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) return@withContext fallbackDelegate.searchLocations(query, apiKey)
            try {
                val items: List<WApiSearchItem> = client.get("https://api.weatherapi.com/v1/search.json") {
                    parameter("key", apiKey)
                    parameter("q", query.trim())
                }.body()
                Result.success(items.map { res ->
                    LocationItem(
                        id = "wapi_${res.id}",
                        name = res.name,
                        country = res.country,
                        admin1 = res.region.takeIf { it.isNotBlank() },
                        latitude = res.lat,
                        longitude = res.lon,
                        timezone = "auto"
                    )
                })
            } catch (_: Exception) {
                fallbackDelegate.searchLocations(query, apiKey)
            }
        }

    override suspend fun getAirQuality(latitude: Double, longitude: Double, apiKey: String): Result<AirQualityData> {
        return fallbackDelegate.getAirQuality(latitude, longitude, apiKey)
    }

    override suspend fun getWeatherAlerts(latitude: Double, longitude: Double, apiKey: String): Result<List<WeatherAlert>> {
        return Result.success(emptyList())
    }

    override suspend fun testConnection(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter a valid API key"))
        }
        val start = System.currentTimeMillis()
        try {
            val response = client.get("https://api.weatherapi.com/v1/current.json?q=London&key=$apiKey")
            val elapsed = System.currentTimeMillis() - start
            if (response.status.value in 200..299) {
                Result.success("WeatherAPI key validated (${elapsed}ms)")
            } else {
                val errorBody = response.bodyAsText()
                Result.failure(Exception("Provider rejected key (HTTP ${response.status.value}): $errorBody"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun to24Hour(time12: String): String {
        val clean = time12.trim()
        if (!clean.contains("AM", true) && !clean.contains("PM", true)) return clean.take(5)
        val isPm = clean.endsWith("PM", true)
        val parts = clean.substringBefore(" ").split(":")
        val hRaw = parts.getOrNull(0)?.toIntOrNull() ?: return clean
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val h24 = when {
            isPm && hRaw < 12 -> hRaw + 12
            !isPm && hRaw == 12 -> 0
            else -> hRaw
        }
        return "%02d:%02d".format(h24, m)
    }

    private fun mapWApiCodeToWmo(code: Int): Int = when (code) {
        1000 -> 0
        1003 -> 2
        1006, 1009 -> 3
        1030, 1135, 1147 -> 45
        1063, 1150, 1153 -> 51
        1180, 1183, 1240 -> 61
        1186, 1189, 1192, 1195, 1243, 1246 -> 65
        1066, 1210, 1213 -> 71
        1216, 1219, 1222, 1225, 1255, 1258 -> 75
        1087, 1273, 1276, 1279, 1282 -> 95
        else -> 2
    }
}

private fun estimateDewPoint(tempC: Double, humidity: Int): Double {
    val rh = humidity.coerceIn(1, 100) / 100.0
    val a = 17.27
    val b = 237.7
    val alpha = ((a * tempC) / (b + tempC)) + ln(rh)
    return (b * alpha) / (a - alpha)
}
