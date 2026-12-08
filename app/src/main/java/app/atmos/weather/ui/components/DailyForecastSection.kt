package app.atmos.weather.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.atmos.weather.data.model.DailyForecast
import app.atmos.weather.data.model.PrecipitationUnit
import app.atmos.weather.data.model.TemperatureUnit
import app.atmos.weather.data.model.TimeFormat
import app.atmos.weather.data.model.WeatherIconStyle
import app.atmos.weather.data.model.formatUvIndex
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun DailyForecastSection(
    daily: List<DailyForecast>,
    tempUnit: TemperatureUnit,
    timeFormat: TimeFormat = TimeFormat.H24,
    precipUnit: PrecipitationUnit = PrecipitationUnit.MILLIMETERS,
    iconStyle: WeatherIconStyle = WeatherIconStyle.ROUNDED,
    onHaptic: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (daily.isEmpty()) return

    val overallMin = daily.minOfOrNull { it.tempMin } ?: 0.0
    val overallMax = daily.maxOfOrNull { it.tempMax } ?: 30.0
    val totalRange = max(1.0, overallMax - overallMin)

    var expandedDays by remember { mutableStateOf<Set<String>>(emptySet()) }
    var detailDayForDialog by remember { mutableStateOf<DailyForecast?>(null) }
    val allExpanded = expandedDays.size == daily.size

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${daily.size}-Day Forecast",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        onHaptic()
                        expandedDays = if (allExpanded) emptySet() else daily.map { it.dateIso }.toSet()
                    }
                    .testTag("daily_toggle_all_btn")
            ) {
                Text(
                    text = if (allExpanded) "Collapse all" else "Expand all",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .testTag("daily_forecast_card"),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            shape = MaterialTheme.shapes.large
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp, horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                daily.forEachIndexed { index, item ->
                    val isExpanded = item.dateIso in expandedDays
                    DailyForecastRow(
                        item = item,
                        tempUnit = tempUnit,
                        timeFormat = timeFormat,
                        precipUnit = precipUnit,
                        iconStyle = iconStyle,
                        overallMin = overallMin,
                        overallMax = overallMax,
                        totalRange = totalRange,
                        isFirst = index == 0,
                        isExpanded = isExpanded,
                        onToggleExpand = {
                            onHaptic()
                            expandedDays = if (isExpanded) {
                                expandedDays - item.dateIso
                            } else {
                                expandedDays + item.dateIso
                            }
                        },
                        onInspectMetric = {
                            onHaptic()
                            detailDayForDialog = item
                        }
                    )
                }
            }
        }
    }

    detailDayForDialog?.let { day ->
        val uvCat = when {
            day.uvIndexMax >= 8.0 -> "Very High"
            day.uvIndexMax >= 6.0 -> "High"
            day.uvIndexMax >= 3.0 -> "Moderate"
            else -> "Low"
        }
        AlertDialog(
            onDismissRequest = { detailDayForDialog = null },
            title = { Text("${day.dayName} (${day.dateIso})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${day.condition.title} • High ${tempUnit.formatWithUnit(day.tempMax)} / Low ${tempUnit.formatWithUnit(day.tempMin)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "• Rain Chance: ${day.precipitationProbabilityMax}% (Expected ${precipUnit.format(day.precipitationSum)})\n• Peak UV Index: ${formatUvIndex(day.uvIndexMax)} ($uvCat)\n• Sunrise: ${timeFormat.formatTimeString(day.sunrise)}\n• Sunset: ${timeFormat.formatTimeString(day.sunset)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { detailDayForDialog = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun DailyForecastRow(
    item: DailyForecast,
    tempUnit: TemperatureUnit,
    timeFormat: TimeFormat,
    precipUnit: PrecipitationUnit,
    iconStyle: WeatherIconStyle,
    overallMin: Double,
    overallMax: Double,
    totalRange: Double,
    isFirst: Boolean,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onInspectMetric: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggleExpand)
            .animateContentSize()
            .padding(vertical = 6.dp, horizontal = 6.dp)
            .testTag("daily_row_${item.dayName}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val shortDate = remember(item.dateIso) {
                runCatching {
                    LocalDate.parse(item.dateIso)
                        .format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
                }.getOrDefault("")
            }
            Column(modifier = Modifier.width(64.dp)) {
                Text(
                    text = item.dayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isFirst) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                if (shortDate.isNotBlank()) {
                    Text(
                        text = shortDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                }
            }

            val icon = getWeatherIcon(item.condition.group, isDay = true, iconStyle = iconStyle)
            Icon(
                imageVector = icon,
                contentDescription = item.condition.title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(24.dp)
                    .padding(end = 4.dp)
            )

            Text(
                text = item.condition.title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
                maxLines = 1
            )

            Text(
                text = tempUnit.format(item.tempMin),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(34.dp)
            )

            Box(
                modifier = Modifier
                    .width(70.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            ) {
                val startRatio = ((item.tempMin - overallMin) / totalRange).toFloat().coerceIn(0f, 1f)
                val endRatio = ((item.tempMax - overallMin) / totalRange).toFloat().coerceIn(0f, 1f)
                val barWidth = max(0.12f, endRatio - startRatio)

                Box(
                    modifier = Modifier
                        .fillMaxWidth(barWidth)
                        .height(6.dp)
                        .align(Alignment.CenterStart)
                        .padding(start = (startRatio * 60).dp)
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xFF64B5F6), Color(0xFFFFB74D))
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = tempUnit.format(item.tempMax),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.width(34.dp)
            )

            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (isExpanded) "Collapse day" else "Expand day",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                modifier = Modifier.size(18.dp)
            )
        }

        // Expanded clickable telemetry line pills
        if (isExpanded) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onInspectMetric() }
                    .testTag("daily_expanded_drawer_${item.dayName}"),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                shape = RoundedCornerShape(16.dp),
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onInspectMetric() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WaterDrop,
                            contentDescription = "Rain",
                            tint = Color(0xFF29B6F6),
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                text = "${item.precipitationProbabilityMax}% rain",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (item.precipitationSum > 0) precipUnit.format(item.precipitationSum) else "No rain",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onInspectMetric() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WbSunny,
                            contentDescription = "UV",
                            tint = Color(0xFFFFA000),
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                text = "UV ${item.uvIndexMax.roundToInt()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val uvCat = when {
                                item.uvIndexMax >= 8.0 -> "Very High"
                                item.uvIndexMax >= 6.0 -> "High"
                                item.uvIndexMax >= 3.0 -> "Moderate"
                                else -> "Low"
                            }
                            Text(
                                text = uvCat,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onInspectMetric() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WbTwilight,
                            contentDescription = "Sun",
                            tint = Color(0xFFFFB300),
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            val riseShort = timeFormat.formatTimeString(item.sunrise)
                            val setShort = timeFormat.formatTimeString(item.sunset)
                            Text(
                                text = "$riseShort - $setShort",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Sun hours",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
