package app.atmos.weather.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.WaterDrop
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.atmos.weather.data.model.DailyForecast
import app.atmos.weather.data.model.HourlyForecast
import app.atmos.weather.data.model.PrecipitationUnit
import app.atmos.weather.data.model.TimeFormat

@Composable
fun PrecipitationSection(
    todayDaily: DailyForecast?,
    upcomingHourly: List<HourlyForecast>,
    precipUnit: PrecipitationUnit,
    timeFormat: TimeFormat = TimeFormat.H24,
    onHaptic: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val maxProb = todayDaily?.precipitationProbabilityMax ?: 0
    val totalAmount = todayDaily?.precipitationSum ?: 0.0
    var showDialog by remember { mutableStateOf(false) }
    var focusedHour by remember { mutableStateOf<HourlyForecast?>(null) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = {
                    onHaptic()
                    focusedHour = null
                    showDialog = true
                }
            )
            .testTag("precipitation_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color(0xFFE1F5FE), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WaterDrop,
                            contentDescription = "Precipitation",
                            tint = Color(0xFF0288D1),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Precipitation",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (maxProb > 0) "$maxProb% chance today • Tap bar for hourly" else "No rain expected • Tap for guide",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (totalAmount > 0.0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = precipUnit.format(totalAmount),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Total expected",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Individually Clickable Next 6-Hour Precipitation Bars
            val next6Hours = upcomingHourly.take(6)
            if (next6Hours.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    next6Hours.forEachIndexed { idx, hour ->
                        val isSelectedBar = focusedHour?.time == hour.time
                        Surface(
                            color = if (isSelectedBar) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onHaptic()
                                    focusedHour = hour
                                    showDialog = true
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .testTag("precip_hour_bar_$idx")
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = timeFormat.formatTimeString(hour.hourText),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp
                                )

                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    val fillRatio = (hour.precipitationProbability / 100f).coerceIn(0f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((52 * fillRatio).dp)
                                            .background(Color(0xFF29B6F6))
                                    )
                                }

                                Text(
                                    text = "${hour.precipitationProbability}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hour.precipitationProbability > 20) Color(0xFF0288D1) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDialog) {
        val targetHour = focusedHour
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WaterDrop,
                        contentDescription = "Precipitation",
                        tint = Color(0xFF0288D1),
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = if (targetHour != null) {
                            "Rain at ${timeFormat.formatTimeString(targetHour.hourText)}"
                        } else {
                            "Precipitation Outlook"
                        }
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (targetHour != null) {
                        Text(
                            text = "${targetHour.precipitationProbability}% chance • ${precipUnit.format(targetHour.precipitationAmount)} (${targetHour.condition.title})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Text(
                            text = if (totalAmount > 0.0) {
                                "Expected Daily Total: ${precipUnit.format(totalAmount)} with peak probability of $maxProb%."
                            } else {
                                "No significant rain or snow expected today ($maxProb% maximum chance)."
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    val next6 = upcomingHourly.take(6)
                    if (next6.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        next6.forEach { h ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = timeFormat.formatTimeString(h.hourText),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${h.precipitationProbability}% • ${precipUnit.format(h.precipitationAmount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (h.precipitationProbability >= 40) Color(0xFF0288D1) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Rainfall Rate Guide:\n• Light (<2.5 mm/hr): Mist or gentle drizzle.\n• Moderate (2.5 - 7.6 mm/hr): Steady showers.\n• Heavy (>7.6 mm/hr): Heavy downpour.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}
