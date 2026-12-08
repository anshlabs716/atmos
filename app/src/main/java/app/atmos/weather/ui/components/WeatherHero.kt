package app.atmos.weather.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.atmos.weather.R
import app.atmos.weather.data.model.AnimationIntensity
import app.atmos.weather.data.model.CurrentWeather
import app.atmos.weather.data.model.DailyForecast
import app.atmos.weather.data.model.TemperatureUnit
import app.atmos.weather.data.model.WeatherConditionGroup
import app.atmos.weather.data.model.WindSpeedUnit
import app.atmos.weather.data.model.formatUvIndex
import app.atmos.weather.sensors.ParallaxOffset
import app.atmos.weather.ui.theme.OutfitFontFamily
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class HeroDialogType {
    CURRENT_SUMMARY,
    TEMPERATURE_RANGE,
    FEELS_AND_WIND
}

@Composable
fun WeatherHero(
    current: CurrentWeather,
    todayForecast: DailyForecast?,
    tempUnit: TemperatureUnit,
    speedUnit: WindSpeedUnit = WindSpeedUnit.KMH,
    parallax: ParallaxOffset,
    animationsEnabled: Boolean,
    animationIntensity: AnimationIntensity,
    reducedMotion: Boolean,
    onHaptic: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDay = current.isDay
    val group = current.condition.group
    var activeDialog by remember { mutableStateOf<HeroDialogType?>(null) }

    // Rich atmospheric gradients
    val skyColors = remember(isDay, group) {
        when {
            !isDay && (group == WeatherConditionGroup.CLEAR || group == WeatherConditionGroup.PARTLY_CLOUDY) ->
                listOf(Color(0xFF09121F), Color(0xFF132238), Color(0xFF263C5C))
            !isDay ->
                listOf(Color(0xFF0D1520), Color(0xFF192535), Color(0xFF2D3B4E))
            group == WeatherConditionGroup.THUNDERSTORM ->
                listOf(Color(0xFF1E2836), Color(0xFF2A3648), Color(0xFF1B222E))
            group == WeatherConditionGroup.RAIN || group == WeatherConditionGroup.DRIZZLE ->
                listOf(Color(0xFF38526B), Color(0xFF4C6B86), Color(0xFF6B8BA6))
            group == WeatherConditionGroup.SNOW ->
                listOf(Color(0xFF8FA7B8), Color(0xFFA5BDCC), Color(0xFFC8D9E3))
            group == WeatherConditionGroup.FOG ->
                listOf(Color(0xFF758592), Color(0xFF9AA7B2), Color(0xFFC0CAD1))
            group == WeatherConditionGroup.CLOUDY ->
                listOf(Color(0xFF4C6378), Color(0xFF6A849B), Color(0xFF91A9BD))
            group == WeatherConditionGroup.PARTLY_CLOUDY ->
                listOf(Color(0xFF2575DC), Color(0xFF4A94EE), Color(0xFF86BDF7))
            else ->
                listOf(Color(0xFF1E6FD9), Color(0xFF3E8EF5), Color(0xFF7CB8FC))
        }
    }

    val bgOffset = IntOffset(
        x = (parallax.effectiveRoll * 12).toInt(),
        y = (parallax.effectivePitch * 9).toInt()
    )
    val fgOffset = IntOffset(
        x = (parallax.effectiveRoll * 52).toInt(),
        y = (parallax.effectivePitch * 36).toInt()
    )

    val activeAnimations = animationsEnabled && !reducedMotion && animationIntensity != AnimationIntensity.OFF
    val speedMultiplier = when (animationIntensity) {
        AnimationIntensity.GENTLE -> 1.6f
        AnimationIntensity.NORMAL -> 1.0f
        AnimationIntensity.EXPRESSIVE -> 0.65f
        AnimationIntensity.OFF -> 1.0f
    }

    val infiniteTransition = rememberInfiniteTransition(label = "weather_motion")

    val cloudDriftProgress by if (activeAnimations) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween((26000 * speedMultiplier).toInt(), easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "cloud_continuous"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val precipitationProgress by if (activeAnimations) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween((850 * speedMultiplier).toInt(), easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "precip_fall"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    // Subtle condition saturation modulation + atmospheric scrim so rain/storms/fog feel distinct
    val heroColorFilter = remember(isDay, group) {
        when {
            group == WeatherConditionGroup.THUNDERSTORM ->
                ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.35f) })
            group == WeatherConditionGroup.RAIN || group == WeatherConditionGroup.DRIZZLE ->
                ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.55f) })
            group == WeatherConditionGroup.CLOUDY || group == WeatherConditionGroup.FOG || group == WeatherConditionGroup.SNOW ->
                ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.60f) })
            else -> null
        }
    }

    val conditionScrimColor = remember(isDay, group) {
        when {
            group == WeatherConditionGroup.THUNDERSTORM -> Color(0xFF0E1624).copy(alpha = 0.56f)
            group == WeatherConditionGroup.RAIN || group == WeatherConditionGroup.DRIZZLE -> Color(0xFF1F3347).copy(alpha = 0.40f)
            group == WeatherConditionGroup.CLOUDY -> Color(0xFF33475B).copy(alpha = 0.30f)
            group == WeatherConditionGroup.FOG -> Color(0xFF90A4AE).copy(alpha = 0.32f)
            group == WeatherConditionGroup.SNOW -> Color(0xFF78909C).copy(alpha = 0.25f)
            !isDay -> Color(0xFF070E1A).copy(alpha = 0.22f)
            else -> Color.Transparent
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(368.dp)
            .clip(MaterialTheme.shapes.extraLarge)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = {
                    onHaptic()
                    activeDialog = HeroDialogType.CURRENT_SUMMARY
                }
            )
            .testTag("weather_hero"),
        shape = MaterialTheme.shapes.extraLarge,
        tonalElevation = 6.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(skyColors))
        ) {
            // Illustrated Weather Landscape with Gyroscope Parallax & Condition Tone
            val heroDrawable = if (isDay) R.drawable.img_weather_day else R.drawable.img_weather_night
            Image(
                painter = painterResource(id = heroDrawable),
                contentDescription = if (isDay) "Day weather scenery" else "Night weather scenery",
                contentScale = ContentScale.Crop,
                colorFilter = heroColorFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .offset { bgOffset }
            )

            // Condition Atmospheric Tint Scrim
            if (conditionScrimColor != Color.Transparent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(conditionScrimColor)
                )
            }

            // Foreground Sky Accents, Volumetric Clouds & Particle Weather Systems
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { fgOffset }
            ) {
                if (!isDay && (group == WeatherConditionGroup.CLEAR || group == WeatherConditionGroup.PARTLY_CLOUDY)) {
                    drawTwinklingStars(cloudDriftProgress)
                } else if (isDay && (group == WeatherConditionGroup.CLEAR || group == WeatherConditionGroup.PARTLY_CLOUDY)) {
                    drawSolarCoronaGlow(cloudDriftProgress)
                }

                drawVolumetricClouds(group, isDay, cloudDriftProgress)

                when (group) {
                    WeatherConditionGroup.RAIN, WeatherConditionGroup.DRIZZLE ->
                        drawAngledRain(precipitationProgress, current.windSpeed)
                    WeatherConditionGroup.SNOW ->
                        drawCrystallineSnow(precipitationProgress)
                    WeatherConditionGroup.THUNDERSTORM -> {
                        drawAngledRain(precipitationProgress, current.windSpeed * 1.3)
                        drawDramaticLightning(cloudDriftProgress * 100f)
                    }
                    WeatherConditionGroup.FOG ->
                        drawAtmosphericFogBanks(cloudDriftProgress * 100f)
                    else -> Unit
                }
            }

            // Top & Bottom Contrast Gradient Protection
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.24f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )

            // Interactive Content (Condition Badge, Temperature, High/Low Pill, Feels-Like & Telemetry Chips)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Clickable Top Row: Condition Badge + Day/Night Indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.38f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                onHaptic()
                                activeDialog = HeroDialogType.CURRENT_SUMMARY
                            }
                            .testTag("weather_hero_condition_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        if (isDay) Color(0xFFFFD54F) else Color(0xFF90CAF9),
                                        CircleShape
                                    )
                            )
                            Text(
                                text = current.plainEnglishDescription.ifBlank { current.condition.title },
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = "Condition details",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                // Bottom: Large Temperature, Clickable High/Low Pill, & Clickable Feels-Like Line
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tempUnit.format(current.temperature),
                            fontFamily = OutfitFontFamily,
                            fontSize = 76.sp,
                            lineHeight = 80.sp,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    onHaptic()
                                    activeDialog = HeroDialogType.CURRENT_SUMMARY
                                }
                                .testTag("weather_hero_temp")
                        )

                        // Clickable High / Low Range Pill
                        if (todayForecast != null) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.36f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable {
                                        onHaptic()
                                        activeDialog = HeroDialogType.TEMPERATURE_RANGE
                                    }
                                    .testTag("weather_hero_range_pill")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowUpward,
                                            contentDescription = "High temperature",
                                            tint = Color(0xFFFFAB91),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = tempUnit.format(todayForecast.tempMax),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.ArrowDownward,
                                            contentDescription = "Low temperature",
                                            tint = Color(0xFF90CAF9),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = tempUnit.format(todayForecast.tempMin),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Clickable Feels Like & Wind Line
                    Surface(
                        color = Color.Black.copy(alpha = 0.30f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onHaptic()
                                activeDialog = HeroDialogType.FEELS_AND_WIND
                            }
                            .testTag("weather_hero_feels_wind_line")
                    ) {
                        Text(
                            text = "Feels like ${tempUnit.format(current.apparentTemperature)} • Wind ${speedUnit.format(current.windSpeed)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.96f),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Clickable Hero Telemetry Strip (Humidity, UV, Rain Chance)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeroMiniTelemetryPill(
                            icon = Icons.Outlined.WaterDrop,
                            label = "Humidity ${current.humidity}%",
                            tint = Color(0xFF81D4FA),
                            testTag = "hero_humidity_chip",
                            onClick = {
                                onHaptic()
                                activeDialog = HeroDialogType.FEELS_AND_WIND
                            }
                        )
                        HeroMiniTelemetryPill(
                            icon = Icons.Outlined.WbSunny,
                            label = "UV ${formatUvIndex(current.uvIndex)}",
                            tint = Color(0xFFFFD54F),
                            testTag = "hero_uv_chip",
                            onClick = {
                                onHaptic()
                                activeDialog = HeroDialogType.CURRENT_SUMMARY
                            }
                        )
                        if (todayForecast != null) {
                            HeroMiniTelemetryPill(
                                icon = Icons.Outlined.Grain,
                                label = "Rain ${todayForecast.precipitationProbabilityMax}%",
                                tint = Color(0xFFB3E5FC),
                                testTag = "hero_rain_chip",
                                onClick = {
                                    onHaptic()
                                    activeDialog = HeroDialogType.TEMPERATURE_RANGE
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    when (activeDialog) {
        HeroDialogType.CURRENT_SUMMARY -> {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text(current.condition.title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "${tempUnit.formatWithUnit(current.temperature)} (Feels like ${tempUnit.formatWithUnit(current.apparentTemperature)})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = current.plainEnglishDescription.ifBlank { current.condition.title },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "• Time of Day: ${if (isDay) "Daytime" else "Nighttime"}\n• Humidity: ${current.humidity}% (Dew Point ${tempUnit.formatWithUnit(current.dewPoint)})\n• Wind: ${speedUnit.format(current.windSpeed)}\n• UV Index: ${formatUvIndex(current.uvIndex)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Close") }
                }
            )
        }
        HeroDialogType.TEMPERATURE_RANGE -> {
            if (todayForecast != null) {
                val diffC = todayForecast.tempMax - todayForecast.tempMin
                val displaySwing = if (tempUnit == TemperatureUnit.FAHRENHEIT) {
                    "${(diffC * 9 / 5).roundToInt()}°F"
                } else {
                    "${diffC.roundToInt()}°C"
                }
                AlertDialog(
                    onDismissRequest = { activeDialog = null },
                    title = { Text("Today's Temperature Range") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "High ${tempUnit.formatWithUnit(todayForecast.tempMax)} • Low ${tempUnit.formatWithUnit(todayForecast.tempMin)}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Daily temperature swing of $displaySwing between overnight low and afternoon peak.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "• Current: ${tempUnit.formatWithUnit(current.temperature)}\n• Feels Like: ${tempUnit.formatWithUnit(current.apparentTemperature)}\n• Peak UV today: ${formatUvIndex(todayForecast.uvIndexMax)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { activeDialog = null }) { Text("Close") }
                    }
                )
            }
        }
        HeroDialogType.FEELS_AND_WIND -> {
            AlertDialog(
                onDismissRequest = { activeDialog = null },
                title = { Text("Comfort & Breeze Breakdown") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Feels like ${tempUnit.formatWithUnit(current.apparentTemperature)} • Wind ${speedUnit.format(current.windSpeed)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        val comfortNote = when {
                            current.apparentTemperature - current.temperature >= 2.0 ->
                                "High humidity makes the air feel warmer than the thermometer reading."
                            current.temperature - current.apparentTemperature >= 2.0 ->
                                "Cooling wind creates a crisp wind-chill effect on exposed skin."
                            else ->
                                "Comfortable balance between air temperature, humidity, and light wind."
                        }
                        Text(text = comfortNote, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "• Relative Humidity: ${current.humidity}%\n• Dew Point: ${tempUnit.formatWithUnit(current.dewPoint)}\n• Wind Bearing: ${current.windDirection.toInt()}°",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = null }) { Text("Close") }
                }
            )
        }
        null -> Unit
    }
}

private data class CloudLayerSpec(
    val startOffset: Float,
    val cyclesPerLoop: Int,
    val yRatio: Float,
    val scale: Float,
    val alphaFactor: Float,
    val variant: Int
)

private data class CloudPalette(
    val halo: Color,
    val crest: Color,
    val midtone: Color,
    val underbelly: Color,
    val highlight: Color
)

private fun DrawScope.drawVolumetricClouds(
    group: WeatherConditionGroup,
    isDay: Boolean,
    driftProgress: Float
) {
    val baseAlpha = when (group) {
        WeatherConditionGroup.CLEAR -> 0.34f
        WeatherConditionGroup.PARTLY_CLOUDY -> 0.78f
        WeatherConditionGroup.FOG -> 0.56f
        else -> 0.90f
    }

    val palette = when {
        group == WeatherConditionGroup.THUNDERSTORM -> CloudPalette(
            halo = Color(0xFF37474F),
            crest = Color(0xFF78909C),
            midtone = Color(0xFF455A64),
            underbelly = Color(0xFF1C2733),
            highlight = Color(0xFFB0BEC5)
        )
        group == WeatherConditionGroup.RAIN || group == WeatherConditionGroup.DRIZZLE -> CloudPalette(
            halo = Color(0xFF546E7A),
            crest = Color(0xFFB0BEC5),
            midtone = Color(0xFF607D8B),
            underbelly = Color(0xFF2E3F4B),
            highlight = Color(0xFFCFD8DC)
        )
        !isDay -> CloudPalette(
            halo = Color(0xFF34495E),
            crest = Color(0xFF7F99B2),
            midtone = Color(0xFF4A6078),
            underbelly = Color(0xFF1D2A3A),
            highlight = Color(0xFFB8D4F2)
        )
        group == WeatherConditionGroup.CLOUDY || group == WeatherConditionGroup.FOG -> CloudPalette(
            halo = Color(0xFFDDE5EC),
            crest = Color(0xFFF5F8FA),
            midtone = Color(0xFFD0DBE4),
            underbelly = Color(0xFF8CA0B3),
            highlight = Color(0xFFFFFFFF)
        )
        group == WeatherConditionGroup.SNOW -> CloudPalette(
            halo = Color(0xFFE3EDF5),
            crest = Color(0xFFFFFFFF),
            midtone = Color(0xFFDCE7F0),
            underbelly = Color(0xFF9FB4C7),
            highlight = Color(0xFFFFFFFF)
        )
        else -> CloudPalette(
            halo = Color(0xFFEBF5FF),
            crest = Color(0xFFFFFFFF),
            midtone = Color(0xFFF0F5FA),
            underbelly = Color(0xFFB8CBE0),
            highlight = Color(0xFFFFFFFF)
        )
    }

    val specs = when (group) {
        WeatherConditionGroup.CLEAR -> listOf(
            CloudLayerSpec(0.12f, 1, 0.24f, 0.85f, 0.70f, 0),
            CloudLayerSpec(0.62f, 1, 0.16f, 0.65f, 0.55f, 1)
        )
        WeatherConditionGroup.PARTLY_CLOUDY -> listOf(
            CloudLayerSpec(0.05f, 1, 0.17f, 0.70f, 0.65f, 1),
            CloudLayerSpec(0.42f, 1, 0.27f, 1.05f, 1.00f, 0),
            CloudLayerSpec(0.78f, 1, 0.22f, 0.82f, 0.80f, 2),
            CloudLayerSpec(0.24f, 2, 0.35f, 0.64f, 0.60f, 1)
        )
        else -> listOf(
            CloudLayerSpec(0.02f, 1, 0.14f, 0.86f, 0.68f, 1),
            CloudLayerSpec(0.35f, 1, 0.22f, 1.18f, 0.92f, 0),
            CloudLayerSpec(0.68f, 1, 0.19f, 1.02f, 0.85f, 2),
            CloudLayerSpec(0.16f, 2, 0.32f, 1.10f, 0.95f, 0),
            CloudLayerSpec(0.58f, 2, 0.29f, 0.94f, 0.82f, 2)
        )
    }

    val lightningFlash = group == WeatherConditionGroup.THUNDERSTORM && (((driftProgress * 100f).toInt() % 14) in 0..2)

    // Use integer cyclesPerLoop so clouds wrap seamlessly with zero jump when driftProgress resets
    val responsiveScale = (size.width / 920f).coerceIn(0.85f, 1.6f)
    val span = size.width + (620f * responsiveScale)
    for (spec in specs) {
        val progress = ((driftProgress * spec.cyclesPerLoop) + spec.startOffset) % 1.0f
        val effectiveScale = spec.scale * responsiveScale
        val cloudX = (progress * span) - (310f * responsiveScale)
        val bobOffset = sin((progress * Math.PI * 2.0).toFloat()) * (5f * effectiveScale)
        val cloudY = (size.height * spec.yRatio) + bobOffset
        val alpha = (baseAlpha * spec.alphaFactor).coerceIn(0.12f, 0.96f)

        drawSculptedVolumetricCloud(
            origin = Offset(cloudX, cloudY),
            scale = effectiveScale,
            alpha = alpha,
            variant = spec.variant,
            palette = palette,
            internalLightningGlow = lightningFlash && spec.variant == 0
        )
    }
}

private fun DrawScope.drawSculptedVolumetricCloud(
    origin: Offset,
    scale: Float,
    alpha: Float,
    variant: Int,
    palette: CloudPalette,
    internalLightningGlow: Boolean
) {
    val w = when (variant) {
        0 -> 240f * scale
        1 -> 195f * scale
        else -> 215f * scale
    }
    val h = when (variant) {
        0 -> 88f * scale
        1 -> 66f * scale
        else -> 78f * scale
    }

    val left = origin.x
    val base = origin.y + h * 0.32f
    val top = origin.y - h * 0.68f

    // 1. Soft atmospheric diffused aura behind the cloud silhouette
    val haloCenters = listOf(
        Triple(left + w * 0.24f, base - h * 0.34f, w * 0.34f),
        Triple(left + w * 0.50f, base - h * 0.48f, w * 0.40f),
        Triple(left + w * 0.76f, base - h * 0.32f, w * 0.32f)
    )
    for ((hx, hy, hr) in haloCenters) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.halo.copy(alpha = alpha * 0.26f),
                    palette.halo.copy(alpha = alpha * 0.08f),
                    Color.Transparent
                ),
                center = Offset(hx, hy),
                radius = hr
            ),
            radius = hr,
            center = Offset(hx, hy)
        )
    }

    // 2. Unified organic cumulus silhouette (continuous smooth cubic Bezier curve)
    val cloudPath = Path().apply {
        when (variant) {
            1 -> {
                // Sleeker elongated fair-weather puff
                moveTo(left + w * 0.08f, base)
                cubicTo(
                    left - w * 0.03f, base - h * 0.06f,
                    left - w * 0.01f, base - h * 0.44f,
                    left + w * 0.19f, base - h * 0.46f
                )
                cubicTo(
                    left + w * 0.22f, base - h * 0.88f,
                    left + w * 0.56f, base - h * 0.96f,
                    left + w * 0.64f, base - h * 0.56f
                )
                cubicTo(
                    left + w * 0.78f, base - h * 0.66f,
                    left + w * 0.96f, base - h * 0.44f,
                    left + w * 0.92f, base - h * 0.16f
                )
                cubicTo(
                    left + w * 0.91f, base + h * 0.02f,
                    left + w * 0.80f, base + h * 0.04f,
                    left + w * 0.68f, base + h * 0.03f
                )
                quadraticTo(
                    left + w * 0.42f, base + h * 0.06f,
                    left + w * 0.08f, base
                )
                close()
            }
            2 -> {
                // Asymmetrical trailing-crest cloud
                moveTo(left + w * 0.07f, base)
                cubicTo(
                    left - w * 0.04f, base - h * 0.05f,
                    left - w * 0.01f, base - h * 0.48f,
                    left + w * 0.18f, base - h * 0.52f
                )
                cubicTo(
                    left + w * 0.24f, base - h * 0.78f,
                    left + w * 0.46f, base - h * 0.82f,
                    left + w * 0.52f, base - h * 0.64f
                )
                cubicTo(
                    left + w * 0.58f, base - h * 1.04f,
                    left + w * 0.86f, base - h * 0.94f,
                    left + w * 0.88f, base - h * 0.46f
                )
                cubicTo(
                    left + w * 1.02f, base - h * 0.40f,
                    left + w * 1.01f, base - h * 0.04f,
                    left + w * 0.86f, base
                )
                quadraticTo(
                    left + w * 0.48f, base + h * 0.05f,
                    left + w * 0.07f, base
                )
                close()
            }
            else -> {
                // Classic full-bodied 4-lobe cumulus
                moveTo(left + w * 0.08f, base)
                cubicTo(
                    left - w * 0.05f, base - h * 0.02f,
                    left - w * 0.03f, base - h * 0.46f,
                    left + w * 0.16f, base - h * 0.50f
                )
                cubicTo(
                    left + w * 0.14f, base - h * 0.84f,
                    left + w * 0.36f, base - h * 0.90f,
                    left + w * 0.42f, base - h * 0.74f
                )
                cubicTo(
                    left + w * 0.48f, base - h * 1.08f,
                    left + w * 0.78f, base - h * 1.02f,
                    left + w * 0.80f, base - h * 0.56f
                )
                cubicTo(
                    left + w * 0.99f, base - h * 0.54f,
                    left + w * 1.03f, base - h * 0.08f,
                    left + w * 0.88f, base
                )
                quadraticTo(
                    left + w * 0.48f, base + h * 0.06f,
                    left + w * 0.08f, base
                )
                close()
            }
        }
    }

    // Main multi-stop vertical body fill (soft fading underbelly into sky)
    drawPath(
        path = cloudPath,
        brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to palette.crest.copy(alpha = alpha),
                0.52f to palette.midtone.copy(alpha = alpha * 0.92f),
                0.84f to palette.underbelly.copy(alpha = alpha * 0.72f),
                1.00f to palette.underbelly.copy(alpha = alpha * 0.18f)
            ),
            startY = top,
            endY = base + h * 0.06f
        )
    )

    // 3. Clipped internal volumetric highlights & storm-glow shading inside the cloud boundary
    clipPath(cloudPath) {
        val crownHighlightX = if (variant == 2) left + w * 0.68f else left + w * 0.52f
        val crownHighlightY = top + h * 0.22f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.highlight.copy(alpha = alpha * 0.52f),
                    palette.highlight.copy(alpha = alpha * 0.14f),
                    Color.Transparent
                ),
                center = Offset(crownHighlightX, crownHighlightY),
                radius = w * 0.34f
            ),
            radius = w * 0.34f,
            center = Offset(crownHighlightX, crownHighlightY)
        )

        val shoulderX = left + w * 0.24f
        val shoulderY = top + h * 0.42f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.highlight.copy(alpha = alpha * 0.36f),
                    Color.Transparent
                ),
                center = Offset(shoulderX, shoulderY),
                radius = w * 0.24f
            ),
            radius = w * 0.24f,
            center = Offset(shoulderX, shoulderY)
        )

        // Soft shaded underbelly pocket for 3D depth
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    palette.underbelly.copy(alpha = alpha * 0.34f)
                ),
                startY = base - h * 0.34f,
                endY = base + h * 0.08f
            ),
            topLeft = Offset(left - 10f, base - h * 0.34f),
            size = Size(w + 20f, h * 0.42f)
        )

        if (internalLightningGlow) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFF59D).copy(alpha = 0.55f),
                        Color.Transparent
                    ),
                    center = Offset(left + w * 0.52f, base - h * 0.24f),
                    radius = w * 0.35f
                ),
                radius = w * 0.35f,
                center = Offset(left + w * 0.52f, base - h * 0.24f)
            )
        }
    }
}

private fun DrawScope.drawAngledRain(progress: Float, windKmh: Double) {
    val dropColor = Color(0xFF81D4FA).copy(alpha = 0.80f)
    val dropLength = 26f
    val angleSlant = (windKmh.toFloat() / 8f).coerceIn(4f, 16f)
    val xSpans = listOf(0.15f, 0.28f, 0.40f, 0.52f, 0.65f, 0.76f, 0.88f, 0.34f, 0.58f)

    for ((idx, span) in xSpans.withIndex()) {
        val startX = size.width * span
        val staggered = (progress + (idx * 0.12f)) % 1f
        val startY = size.height * 0.45f + (staggered * size.height * 0.52f)
        drawLine(
            color = dropColor,
            start = Offset(startX, startY),
            end = Offset(startX - angleSlant, startY + dropLength),
            strokeWidth = 3f
        )
    }
}

private fun DrawScope.drawCrystallineSnow(progress: Float) {
    val flakeColor = Color.White.copy(alpha = 0.90f)
    val xSpans = listOf(0.15f, 0.26f, 0.38f, 0.50f, 0.62f, 0.74f, 0.85f, 0.44f, 0.68f)

    for ((idx, span) in xSpans.withIndex()) {
        val staggered = (progress + (idx * 0.13f)) % 1f
        val wave = sin(staggered * 6.28f + idx) * 18f
        val cx = size.width * span + wave
        val cy = size.height * 0.45f + (staggered * size.height * 0.50f)

        for (i in 0 until 3) {
            val rad = (i * 60f) * (3.14159f / 180f)
            val dx = cos(rad) * 4.5f
            val dy = sin(rad) * 4.5f
            drawLine(
                color = flakeColor,
                start = Offset(cx - dx, cy - dy),
                end = Offset(cx + dx, cy + dy),
                strokeWidth = 2f
            )
        }
    }
}

private fun DrawScope.drawDramaticLightning(drift: Float) {
    if ((drift.toInt() % 14) in 0..2) {
        val boltColor = Color(0xFFFFF9C4)
        val path = Path().apply {
            moveTo(size.width * 0.52f, size.height * 0.42f)
            lineTo(size.width * 0.48f, size.height * 0.58f)
            lineTo(size.width * 0.55f, size.height * 0.58f)
            lineTo(size.width * 0.50f, size.height * 0.78f)
        }
        drawPath(path, boltColor)
    }
}

private fun DrawScope.drawAtmosphericFogBanks(drift: Float) {
    val fogColor = Color.White.copy(alpha = 0.25f)
    for (i in 0 until 4) {
        val y = size.height * (0.50f + i * 0.10f)
        val shift = sin(drift * 0.05f + i) * 20f
        drawRoundRect(
            color = fogColor,
            topLeft = Offset(-40f + shift, y),
            size = Size(size.width + 80f, 24f),
            cornerRadius = CornerRadius(12f, 12f)
        )
    }
}

private fun DrawScope.drawTwinklingStars(progress: Float) {
    val stars = listOf(
        Triple(0.14f, 0.18f, 0.0f),
        Triple(0.28f, 0.12f, 1.2f),
        Triple(0.45f, 0.22f, 2.5f),
        Triple(0.63f, 0.10f, 0.8f),
        Triple(0.78f, 0.19f, 3.1f),
        Triple(0.89f, 0.13f, 1.9f),
        Triple(0.36f, 0.31f, 4.0f),
        Triple(0.71f, 0.28f, 2.1f)
    )
    stars.forEachIndexed { idx, (xr, yr, phase) ->
        val twinkle = 0.45f + 0.55f * ((sin(progress * 6.283f + phase) + 1f) / 2f)
        val radius = if (idx % 2 == 0) 3.2f else 2.2f
        drawCircle(
            color = Color(0xFFE3F2FD).copy(alpha = twinkle),
            radius = radius,
            center = Offset(size.width * xr, size.height * yr)
        )
    }
}

private fun DrawScope.drawSolarCoronaGlow(progress: Float) {
    val pulse = 1f + 0.08f * sin(progress * 6.283f)
    val sunCenter = Offset(size.width * 0.84f, size.height * 0.18f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFF59D).copy(alpha = 0.42f),
                Color(0xFFFFD54F).copy(alpha = 0.14f),
                Color.Transparent
            ),
            center = sunCenter,
            radius = 120f * pulse
        ),
        radius = 120f * pulse,
        center = sunCenter
    )
}

@Composable
private fun HeroMiniTelemetryPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = Color.Black.copy(alpha = 0.34f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}
