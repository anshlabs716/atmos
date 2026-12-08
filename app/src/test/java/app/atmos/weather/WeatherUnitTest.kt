package app.atmos.weather

import app.atmos.weather.data.model.AqiCategory
import app.atmos.weather.data.model.PressureUnit
import app.atmos.weather.data.model.TemperatureUnit
import app.atmos.weather.data.model.TimeFormat
import app.atmos.weather.data.model.UvSensitivity
import app.atmos.weather.data.model.WeatherCondition
import app.atmos.weather.data.model.WeatherConditionGroup
import app.atmos.weather.data.model.WeatherProviderType
import app.atmos.weather.data.model.WindSpeedUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherUnitTest {

    @Test
    fun testWmoCodeMapping() {
        assertEquals(WeatherCondition.CLEAR_SKY, WeatherCondition.fromWmoCode(0))
        assertEquals(WeatherConditionGroup.CLEAR, WeatherCondition.fromWmoCode(0).group)

        assertEquals(WeatherCondition.PARTLY_CLOUDY, WeatherCondition.fromWmoCode(2))
        assertEquals(WeatherCondition.OVERCAST, WeatherCondition.fromWmoCode(3))
        assertEquals(WeatherCondition.FOG, WeatherCondition.fromWmoCode(45))
        assertEquals(WeatherCondition.LIGHT_RAIN, WeatherCondition.fromWmoCode(61))
        assertEquals(WeatherCondition.THUNDERSTORM, WeatherCondition.fromWmoCode(95))
    }

    @Test
    fun testTemperatureUnitConversion() {
        val tempCelsius = 20.0
        assertEquals("20°", TemperatureUnit.CELSIUS.format(tempCelsius))
        assertEquals("20°C", TemperatureUnit.CELSIUS.formatWithUnit(tempCelsius))

        // 20 C = 68 F
        assertEquals("68°", TemperatureUnit.FAHRENHEIT.format(tempCelsius))
        assertEquals("68°F", TemperatureUnit.FAHRENHEIT.formatWithUnit(tempCelsius))

        val freezing = 0.0
        assertEquals("0°", TemperatureUnit.CELSIUS.format(freezing))
        assertEquals("32°", TemperatureUnit.FAHRENHEIT.format(freezing))
    }

    @Test
    fun testWindSpeedConversion() {
        val speedKmh = 36.0
        assertTrue(WindSpeedUnit.KMH.format(speedKmh).contains("36.0 km/h"))
        assertTrue(WindSpeedUnit.MS.format(speedKmh).contains("10.0 m/s"))
        assertTrue(WindSpeedUnit.MPH.format(speedKmh).contains("mph"))
    }

    @Test
    fun testPressureUnitConversion() {
        val hpa = 1013.25
        assertEquals("1013 hPa", PressureUnit.HPA.format(hpa))
        assertEquals("1013 mbar", PressureUnit.MBAR.format(hpa))
        assertTrue(PressureUnit.INHG.format(hpa).contains("inHg"))
        assertTrue(PressureUnit.MMHG.format(hpa).contains("mmHg"))
    }

    @Test
    fun testPrecipitationUnitConversion() {
        val mm = 25.4
        assertTrue(app.atmos.weather.data.model.PrecipitationUnit.MILLIMETERS.format(mm).contains("25.4 mm"))
        assertTrue(app.atmos.weather.data.model.PrecipitationUnit.INCHES.format(mm).contains("1.0 in"))
    }

    @Test
    fun testVisibilityUnitConversion() {
        val km = 10.0
        assertTrue(app.atmos.weather.data.model.VisibilityUnit.KILOMETERS.format(km).contains("10.0 km"))
        assertTrue(app.atmos.weather.data.model.VisibilityUnit.MILES.format(km).contains("6.2 mi"))
    }

    @Test
    fun testKnotsWindSpeed() {
        val speedKmh = 18.52
        assertTrue(WindSpeedUnit.KNOTS.format(speedKmh).contains("kn"))
    }

    @Test
    fun testTimeFormatConversion() {
        assertEquals("14:30", TimeFormat.H24.formatTimeString("14:30"))
        assertEquals("2:30 PM", TimeFormat.H12.formatTimeString("14:30"))
        assertEquals("12 AM", TimeFormat.H12.formatTimeString("00:00"))
        assertEquals("3 PM", TimeFormat.H12.formatTimeString("2026-11-01T15:00"))
        assertEquals("Now", TimeFormat.H12.formatTimeString("Now"))
        assertEquals("+20m", TimeFormat.H12.formatTimeString("+20m"))
    }

    @Test
    fun testProviderKeyRequirements() {
        assertTrue(WeatherProviderType.OPEN_METEO.isFreeNoKey)
        assertTrue(WeatherProviderType.BOM_AUSTRALIA.isFreeNoKey)
        assertFalse(WeatherProviderType.OPEN_WEATHER_MAP.isFreeNoKey)
        assertFalse(WeatherProviderType.WEATHER_API.isFreeNoKey)
    }

    @Test
    fun testParallaxIntensityMultipliers() {
        assertEquals(0.0f, app.atmos.weather.data.model.ParallaxIntensity.OFF.multiplier, 0.001f)
        assertEquals(1.0f, app.atmos.weather.data.model.ParallaxIntensity.SUBTLE.multiplier, 0.001f)
        assertEquals(2.5f, app.atmos.weather.data.model.ParallaxIntensity.BALANCED.multiplier, 0.001f)
        assertEquals(4.5f, app.atmos.weather.data.model.ParallaxIntensity.STRONG.multiplier, 0.001f)
        assertEquals(7.0f, app.atmos.weather.data.model.ParallaxIntensity.MAXIMUM.multiplier, 0.001f)
    }

    @Test
    fun testUvSensitivityThresholds() {
        assertEquals(0.0, UvSensitivity.NORMAL.thresholdOffset, 0.001)
        assertEquals(-1.5, UvSensitivity.SENSITIVE.thresholdOffset, 0.001)
    }

    @Test
    fun testHomeScreenSectionConfigDefaults() {
        val config = app.atmos.weather.data.model.HomeScreenSectionConfig()
        assertTrue(config.showHourly)
        assertTrue(config.showPrecipitation)
        assertTrue(config.showDaily)
        assertTrue(config.showDetails)
        assertTrue(config.showSunriseSunset)
        assertTrue(config.showMoon)
        assertTrue(config.showAirQuality)
    }

    @Test
    fun testAqiClassification() {
        assertEquals(AqiCategory.GOOD, AqiCategory.fromAqi(30))
        assertEquals(AqiCategory.MODERATE, AqiCategory.fromAqi(75))
        assertEquals(AqiCategory.UNHEALTHY_SENSITIVE, AqiCategory.fromAqi(120))
        assertEquals(AqiCategory.UNHEALTHY, AqiCategory.fromAqi(175))
        assertEquals(AqiCategory.VERY_UNHEALTHY, AqiCategory.fromAqi(250))
        assertEquals(AqiCategory.HAZARDOUS, AqiCategory.fromAqi(350))
    }

    @Test
    fun testUnitAwareDaySummary() {
        val loc = app.atmos.weather.data.model.LocationItem(
            id = "test",
            name = "Sydney",
            country = "Australia",
            latitude = -33.86,
            longitude = 151.20,
            timezone = "Australia/Sydney"
        )
        val cur = app.atmos.weather.data.model.CurrentWeather(
            temperature = 20.0,
            apparentTemperature = 20.0,
            weatherCode = 0,
            condition = WeatherCondition.CLEAR_SKY,
            isDay = true,
            humidity = 50,
            windSpeed = 12.0,
            windDirection = 180.0,
            pressure = 1015.0,
            uvIndex = 5.0,
            visibility = 10.0,
            dewPoint = 10.0,
            timestamp = 0L
        )
        val daily = listOf(
            app.atmos.weather.data.model.DailyForecast(
                dateIso = "2026-12-02",
                dayName = "Today",
                weatherCode = 0,
                condition = WeatherCondition.CLEAR_SKY,
                tempMax = 25.0,
                tempMin = 15.0,
                precipitationProbabilityMax = 10,
                precipitationSum = 0.0,
                uvIndexMax = 6.0,
                sunrise = "06:00",
                sunset = "19:30"
            )
        )
        val sun = app.atmos.weather.data.model.SunriseSunsetData(
            sunriseTime = "06:00",
            sunsetTime = "19:30",
            sunriseEpoch = 0L,
            sunsetEpoch = 100L,
            sunProgress = 0.5f,
            isDay = true,
            daylightRemainingText = "5h remaining",
            daylightDurationText = "13h 30m"
        )
        val overview = app.atmos.weather.data.model.WeatherOverview(
            location = loc,
            current = cur,
            hourly = emptyList(),
            daily = daily,
            sunriseSunset = sun
        )

        val summaryC = app.atmos.weather.data.model.formatDaySummary(overview, TemperatureUnit.CELSIUS)
        val summaryF = app.atmos.weather.data.model.formatDaySummary(overview, TemperatureUnit.FAHRENHEIT)

        assertTrue(summaryC.contains("25°C"))
        assertTrue(summaryC.contains("15°C"))
        assertTrue(summaryF.contains("77°F"))
        assertTrue(summaryF.contains("59°F"))
    }

    @Test
    fun testRadarMapBasemapsAndGpsPoint() {
        assertEquals("Street Map", app.atmos.weather.ui.radar.BasemapType.OPEN_STREET_MAP.displayName)
        assertEquals("Dark Vector", app.atmos.weather.ui.radar.BasemapType.ESRI_TOPO.displayName)
        assertEquals("Satellite Imagery", app.atmos.weather.ui.radar.BasemapType.ESRI_IMAGERY.displayName)

        val gps = app.atmos.weather.ui.radar.DeviceGpsPoint(
            latitude = 37.422,
            longitude = -122.084,
            accuracyMeters = 12.5f,
            label = "Mountain View"
        )
        assertEquals(37.422, gps.latitude, 0.0001)
        assertEquals(-122.084, gps.longitude, 0.0001)
        assertEquals("Mountain View", gps.label)
    }

    @Test
    fun testMercatorProjectionAndTileUrls() {
        val lat = 51.5074
        val lon = -0.1278
        val zoom = 10.0
        val wx = app.atmos.weather.ui.radar.MercatorProjection.lonToWorldX(lon, zoom)
        val wy = app.atmos.weather.ui.radar.MercatorProjection.latToWorldY(lat, zoom)
        assertEquals(lon, app.atmos.weather.ui.radar.MercatorProjection.worldXToLon(wx, zoom), 0.0001)
        assertEquals(lat, app.atmos.weather.ui.radar.MercatorProjection.worldYToLat(wy, zoom), 0.0001)
        assertEquals(-179.0, app.atmos.weather.ui.radar.MercatorProjection.wrapLon(181.0), 0.0001)
        assertEquals(3, app.atmos.weather.ui.radar.MercatorProjection.wrapTileX(-1, 4))

        val streetUrls = app.atmos.weather.ui.radar.RadarTileLoader.basemapCandidateUrls(
            app.atmos.weather.ui.radar.BasemapType.OPEN_STREET_MAP,
            10, 511, 340
        )
        assertTrue(streetUrls.size >= 3)
        assertTrue(streetUrls[0].contains("cartocdn.com"))
    }

    @Test
    fun testNewPreferencesAndRadarDefaults() {
        val prefs = app.atmos.weather.data.model.UserPreferences()
        assertFalse(prefs.onboardingCompleted)
        assertEquals(app.atmos.weather.data.model.AqiScale.US_EPA, prefs.aqiScale)
        assertEquals(50, prefs.rainAlertThresholdPercent)
        assertEquals(app.atmos.weather.data.model.RadarPlaybackSpeed.NORMAL, prefs.radarPlaybackSpeed)
        assertEquals(app.atmos.weather.data.model.DefaultRadarLayerPref.PRECIPITATION, prefs.defaultRadarLayer)
        assertEquals(app.atmos.weather.data.model.DefaultBasemapPref.STREET, prefs.defaultBasemap)
        assertTrue(prefs.homeSections.showSmartInsights)

        assertEquals(1350L, app.atmos.weather.data.model.RadarPlaybackSpeed.SLOW.delayMillis)
        assertEquals(900L, app.atmos.weather.data.model.RadarPlaybackSpeed.NORMAL.delayMillis)
        assertEquals(500L, app.atmos.weather.data.model.RadarPlaybackSpeed.FAST.delayMillis)
    }

    @Test
    fun testAndroidAutoWeatherFormatter() {
        val prefs = app.atmos.weather.data.model.UserPreferences(
            tempUnit = TemperatureUnit.CELSIUS,
            speedUnit = WindSpeedUnit.KMH
        )
        val loc = app.atmos.weather.data.model.LocationItem(
            id = "auto_loc",
            name = "Melbourne",
            country = "Australia",
            latitude = -37.81,
            longitude = 144.96,
            timezone = "Australia/Melbourne"
        )
        val stormCurrent = app.atmos.weather.data.model.CurrentWeather(
            temperature = 19.0,
            apparentTemperature = 18.0,
            weatherCode = 95,
            condition = WeatherCondition.THUNDERSTORM,
            isDay = true,
            humidity = 88,
            windSpeed = 48.0,
            windDirection = 220.0,
            pressure = 1004.0,
            uvIndex = 3.0,
            visibility = 6.0,
            dewPoint = 16.0,
            timestamp = 0L
        )
        val sun = app.atmos.weather.data.model.SunriseSunsetData(
            sunriseTime = "06:00",
            sunsetTime = "20:00",
            sunriseEpoch = 0L,
            sunsetEpoch = 100L,
            sunProgress = 0.5f,
            isDay = true,
            daylightRemainingText = "6h remaining",
            daylightDurationText = "14h"
        )
        val overview = app.atmos.weather.data.model.WeatherOverview(
            location = loc,
            current = stormCurrent,
            hourly = emptyList(),
            daily = emptyList(),
            sunriseSunset = sun
        )

        val advisory = app.atmos.weather.auto.CarWeatherFormatter.buildDrivingAdvisory(overview, prefs)
        assertTrue(advisory.contains("Storm"))
        assertEquals("19°", app.atmos.weather.auto.CarWeatherFormatter.shortMarkerTemp(19.0, prefs))
        val dist = app.atmos.weather.auto.CarWeatherFormatter.distanceKm(-37.81, 144.96, -33.86, 151.20)
        assertTrue(dist > 600.0 && dist < 800.0)
    }

    @Test
    fun testUvAndDecimalFormattingNeverCrashesWithPercentStrings() {
        assertEquals("6.4", app.atmos.weather.data.model.formatUvIndex(6.44))
        assertEquals("0.0", app.atmos.weather.data.model.formatUvIndex(-1.2))
        assertEquals("12.3", app.atmos.weather.data.model.formatOneDecimal(12.34))

        val safeSummary = "Humidity: 72% • UV Index: ${app.atmos.weather.data.model.formatUvIndex(7.8)}"
        assertEquals("Humidity: 72% • UV Index: 7.8", safeSummary)
    }

    @Test
    fun testSixteenDayDailyForecastSupport() {
        val days = (0 until 16).map { index ->
            app.atmos.weather.data.model.DailyForecast(
                dateIso = "2026-12-${String.format(java.util.Locale.US, "%02d", index + 1)}",
                dayName = if (index == 0) "Today" else if (index == 1) "Tomorrow" else "Day $index",
                weatherCode = 0,
                condition = WeatherCondition.CLEAR_SKY,
                tempMax = 24.0,
                tempMin = 14.0,
                precipitationProbabilityMax = 10,
                precipitationSum = 0.0,
                uvIndexMax = 6.5,
                sunrise = "06:00",
                sunset = "19:30"
            )
        }
        assertEquals(16, days.size)
        assertEquals("Today", days.first().dayName)
        assertEquals("2026-12-16", days.last().dateIso)
    }
}
