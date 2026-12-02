package app.atmos.weather.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.WbCloudy
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.Thunderstorm
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbCloudy
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Thunderstorm
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.atmos.weather.data.model.HourlyForecast
import app.atmos.weather.data.model.PrecipitationUnit
import app.atmos.weather.data.model.TemperatureUnit
import app.atmos.weather.data.model.TimeFormat
import app.atmos.weather.data.model.WeatherConditionGroup
import app.atmos.weather.data.model.WeatherIconStyle
import kotlinx.coroutines.launch

@Composable
fun HourlyForecastSection(
    hourly: List<HourlyForecast>,
    tempUnit: TemperatureUnit,
    timeFormat: TimeFormat = TimeFormat.H24,
    precipUnit: PrecipitationUnit = PrecipitationUnit.MILLIMETERS,
    iconStyle: WeatherIconStyle = WeatherIconStyle.ROUNDED,
    onHaptic: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (hourly.isEmpty()) return

    var selectedHourIndex by remember { mutableIntStateOf(0) }
    var showHourDetailDialog by remember { mutableStateOf(false) }
    val safeIndex = selectedHourIndex.coerceIn(0, hourly.lastIndex)
    val selectedItem = hourly[safeIndex]
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Hourly Forecast",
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
                        selectedHourIndex = 0
                        scope.launch { listState.animateScrollToItem(0) }
                    }
                    .testTag("hourly_jump_now_btn")
            ) {
                Text(
                    text = if (safeIndex == 0) "Next 24h • Tap hour" else "Back to Now",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 4.dp),
            modifier = Modifier.testTag("hourly_forecast_row")
        ) {
            itemsIndexed(hourly) { index, item ->
                HourlyCard(
                    item = item,
                    tempUnit = tempUnit,
                    timeFormat = timeFormat,
                    iconStyle = iconStyle,
                    isCurrent = index == 0,
                    isSelected = index == safeIndex,
                    onClick = {
                        onHaptic()
                        if (selectedHourIndex == index) {
                            showHourDetailDialog = true
                        } else {
                            selectedHourIndex = index
                        }
                    }
                )
            }
        }

        // Interactive 24-Hour Temperature Trend Curve
        if (hourly.size >= 3) {
            Spacer(modifier = Modifier.height(10.dp))
            HourlyTemperatureCurve(
                hourly = hourly,
                selectedIndex = safeIndex,
                tempUnit = tempUnit,
                onSelectHour = { idx ->
                    onHaptic()
                    selectedHourIndex = idx
                    scope.launch { listState.animateScrollToItem(idx) }
                }
            )
        }

        // Clickable Detailed Line for Selected Hour
        Spacer(modifier = Modifier.height(10.dp))
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true),
                    onClick = {
                        onHaptic()
                        showHourDetailDialog = true
                    }
                )
                .testTag("selected_hour_detail_pill"),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            shape = MaterialTheme.shapes.medium
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    val icon = getWeatherIcon(selectedItem.condition.group, selectedItem.isDay, iconStyle)
                    Icon(
                        imageVector = icon,
                        contentDescription = selectedItem.condition.title,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        val formattedTime = timeFormat.formatTimeString(selectedItem.hourText)
                        Text(
                            text = if (safeIndex == 0) "Now ($formattedTime)" else formattedTime,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${selectedItem.condition.title} • Tap for breakdown",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (selectedItem.precipitationProbability > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WaterDrop,
                                contentDescription = "Rain probability",
                                tint = Color(0xFF0288D1),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${selectedItem.precipitationProbability}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF0288D1)
                            )
                        }
                    }

                    Text(
                        text = tempUnit.format(selectedItem.temperature),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    if (showHourDetailDialog) {
        val timeDisplay = timeFormat.formatTimeString(selectedItem.hourText)
        AlertDialog(
            onDismissRequest = { showHourDetailDialog = false },
            title = { Text(if (safeIndex == 0) "Now ($timeDisplay)" else "Forecast for $timeDisplay") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${tempUnit.formatWithUnit(selectedItem.temperature)} • ${selectedItem.condition.title}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "• Precipitation Probability: ${selectedItem.precipitationProbability}%\n• Expected Amount: ${precipUnit.format(selectedItem.precipitationAmount)}\n• Period: ${if (selectedItem.isDay) "Daylight hours" else "Evening / Night"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (safeIndex > 0) {
                        TextButton(onClick = {
                            onHaptic()
                            selectedHourIndex = safeIndex - 1
                        }) {
                            Text("Prev")
                        }
                    }
                    if (safeIndex < hourly.lastIndex) {
                        TextButton(onClick = {
                            onHaptic()
                            selectedHourIndex = safeIndex + 1
                        }) {
                            Text("Next")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHourDetailDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun HourlyTemperatureCurve(
    hourly: List<HourlyForecast>,
    selectedIndex: Int,
    tempUnit: TemperatureUnit,
    onSelectHour: (Int) -> Unit
) {
    val points = remember(hourly) { hourly.take(24) }
    val minTemp = remember(points) { points.minOfOrNull { it.temperature } ?: 0.0 }
    val maxTemp = remember(points) { points.maxOfOrNull { it.temperature } ?: 1.0 }
    val lineColor = MaterialTheme.colorScheme.primary
    val peakColor = Color(0xFFFF8A65)
    val troughColor = Color(0xFF64B5F6)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .testTag("hourly_temp_curve"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        ),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "24h Temperature Curve",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Low ${tempUnit.format(minTemp)}  •  Peak ${tempUnit.format(maxTemp)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            if (points.size > 1 && size.width > 0) {
                                val fraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                val idx = Math.round(fraction * (points.size - 1)).coerceIn(0, points.lastIndex)
                                onSelectHour(idx)
                            }
                        }
                    }
            ) {
                val w = size.width
                val h = size.height
                val topPad = 10f
                val bottomPad = 10f
                val usableH = (h - topPad - bottomPad).coerceAtLeast(8f)
                val tempRange = (maxTemp - minTemp).coerceAtLeast(1.0)

                val coords = points.mapIndexed { idx, item ->
                    val x = if (points.size <= 1) w / 2f else (idx.toFloat() / (points.size - 1)) * w
                    val normY = ((item.temperature - minTemp) / tempRange).toFloat()
                    val y = h - bottomPad - (normY * usableH)
                    Offset(x, y)
                }

                if (coords.size >= 2) {
                    val linePath = Path().apply { moveTo(coords.first().x, coords.first().y) }
                    val fillPath = Path().apply {
                        moveTo(coords.first().x, h)
                        lineTo(coords.first().x, coords.first().y)
                    }

                    for (i in 0 until coords.lastIndex) {
                        val p0 = coords[i]
                        val p1 = coords[i + 1]
                        val cx = (p0.x + p1.x) / 2f
                        linePath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                        fillPath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                    }
                    fillPath.lineTo(coords.last().x, h)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                lineColor.copy(alpha = 0.28f),
                                Color.Transparent
                            ),
                            startY = topPad,
                            endY = h
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                    )

                    // Subtle peak & trough markers
                    val maxIdx = points.indices.maxByOrNull { points[it].temperature } ?: 0
                    val minIdx = points.indices.minByOrNull { points[it].temperature } ?: 0
                    drawCircle(color = peakColor, radius = 4.5f, center = coords[maxIdx])
                    drawCircle(color = troughColor, radius = 4.5f, center = coords[minIdx])

                    // Active selected hour dot with glow halo
                    val safeCoord = coords.getOrNull(selectedIndex)
                    if (safeCoord != null) {
                        drawCircle(
                            color = lineColor.copy(alpha = 0.25f),
                            radius = 12f,
                            center = safeCoord
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 6f,
                            center = safeCoord
                        )
                        drawCircle(
                            color = lineColor,
                            radius = 4f,
                            center = safeCoord
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HourlyCard(
    item: HourlyForecast,
    tempUnit: TemperatureUnit,
    timeFormat: TimeFormat = TimeFormat.H24,
    iconStyle: WeatherIconStyle = WeatherIconStyle.ROUNDED,
    isCurrent: Boolean,
    isSelected: Boolean = false,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cardShape = MaterialTheme.shapes.large
    val cardColors = if (isSelected) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    } else if (isCurrent) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    } else {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    val borderModifier = if (isSelected) {
        Modifier.border(
            width = 2.dp,
            color = MaterialTheme.colorScheme.primary,
            shape = cardShape
        )
    } else if (isCurrent) {
        Modifier.border(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
            shape = cardShape
        )
    } else Modifier

    Card(
        modifier = modifier
            .width(78.dp)
            .clip(cardShape)
            .then(borderModifier)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = onClick
            )
            .testTag("hourly_card_${item.hourText}"),
        colors = cardColors,
        shape = cardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 4.dp else 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Now",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontSize = 11.sp
                    )
                }
            } else {
                Text(
                    text = timeFormat.formatTimeString(item.hourText),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            val icon = getWeatherIcon(item.condition.group, item.isDay, iconStyle)
            val iconTint = if (item.isDay && item.condition.group == WeatherConditionGroup.CLEAR) {
                Color(0xFFFFA000)
            } else if (!item.isDay && item.condition.group == WeatherConditionGroup.CLEAR) {
                Color(0xFF90CAF9)
            } else if (item.condition.group == WeatherConditionGroup.RAIN) {
                Color(0xFF42A5F5)
            } else {
                MaterialTheme.colorScheme.primary
            }

            Icon(
                imageVector = icon,
                contentDescription = item.condition.title,
                tint = iconTint,
                modifier = Modifier.size(28.dp)
            )

            Text(
                text = tempUnit.format(item.temperature),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (item.precipitationProbability > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WaterDrop,
                        contentDescription = "Precipitation probability",
                        tint = Color(0xFF29B6F6),
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "${item.precipitationProbability}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF0288D1),
                        fontSize = 10.sp
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

fun getWeatherIcon(
    group: WeatherConditionGroup,
    isDay: Boolean,
    iconStyle: WeatherIconStyle = WeatherIconStyle.ROUNDED
): ImageVector {
    return when (iconStyle) {
        WeatherIconStyle.ROUNDED -> when (group) {
            WeatherConditionGroup.CLEAR -> if (isDay) Icons.Rounded.WbSunny else Icons.Rounded.Nightlight
            WeatherConditionGroup.PARTLY_CLOUDY -> if (isDay) Icons.Rounded.WbCloudy else Icons.Rounded.Cloud
            WeatherConditionGroup.CLOUDY, WeatherConditionGroup.FOG -> Icons.Rounded.Cloud
            WeatherConditionGroup.DRIZZLE, WeatherConditionGroup.RAIN -> Icons.Rounded.Grain
            WeatherConditionGroup.SNOW -> Icons.Rounded.Grain
            WeatherConditionGroup.THUNDERSTORM -> Icons.Rounded.Thunderstorm
        }
        WeatherIconStyle.OUTLINED -> when (group) {
            WeatherConditionGroup.CLEAR -> if (isDay) Icons.Outlined.WbSunny else Icons.Outlined.Nightlight
            WeatherConditionGroup.PARTLY_CLOUDY -> if (isDay) Icons.Outlined.WbCloudy else Icons.Outlined.Cloud
            WeatherConditionGroup.CLOUDY, WeatherConditionGroup.FOG -> Icons.Outlined.Cloud
            WeatherConditionGroup.DRIZZLE, WeatherConditionGroup.RAIN -> Icons.Outlined.Grain
            WeatherConditionGroup.SNOW -> Icons.Outlined.Grain
            WeatherConditionGroup.THUNDERSTORM -> Icons.Outlined.Thunderstorm
        }
        WeatherIconStyle.FILLED -> when (group) {
            WeatherConditionGroup.CLEAR -> if (isDay) Icons.Filled.WbSunny else Icons.Filled.Nightlight
            WeatherConditionGroup.PARTLY_CLOUDY -> if (isDay) Icons.Filled.WbCloudy else Icons.Filled.Cloud
            WeatherConditionGroup.CLOUDY, WeatherConditionGroup.FOG -> Icons.Filled.Cloud
            WeatherConditionGroup.DRIZZLE, WeatherConditionGroup.RAIN -> Icons.Filled.Grain
            WeatherConditionGroup.SNOW -> Icons.Filled.Grain
            WeatherConditionGroup.THUNDERSTORM -> Icons.Filled.Thunderstorm
        }
    }
}
