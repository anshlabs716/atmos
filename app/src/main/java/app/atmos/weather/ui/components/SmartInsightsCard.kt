package app.atmos.weather.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material.icons.outlined.WbTwilight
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.atmos.weather.data.model.TemperatureUnit
import app.atmos.weather.data.model.TimeFormat
import app.atmos.weather.data.model.WeatherOverview

private data class WeatherInsight(
    val title: String,
    val detail: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun SmartInsightsCard(
    overview: WeatherOverview,
    tempUnit: TemperatureUnit,
    timeFormat: TimeFormat,
    onHaptic: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedInsight by remember { mutableStateOf<WeatherInsight?>(null) }

    val insights = remember(overview, tempUnit, timeFormat) {
        val list = mutableListOf<WeatherInsight>()
        val next12 = overview.hourly.take(12)
        val rainHour = next12.firstOrNull { it.precipitationProbability >= 45 || it.precipitationAmount >= 0.4 }
        if (rainHour != null) {
            val timeStr = timeFormat.formatTimeString(rainHour.hourText)
            list.add(
                WeatherInsight(
                    title = "Rain Window • $timeStr",
                    detail = "${rainHour.precipitationProbability}% chance around $timeStr (${rainHour.condition.title}). Carry a light umbrella.",
                    icon = Icons.Outlined.Umbrella,
                    accent = Color(0xFF0288D1)
                )
            )
        } else {
            list.add(
                WeatherInsight(
                    title = "Dry Outdoor Window",
                    detail = "No significant rainfall expected over the next 12 hours — great for walks, cycling, or errands.",
                    icon = Icons.Outlined.DirectionsWalk,
                    accent = Color(0xFF2E7D32)
                )
            )
        }

        val feelsC = overview.current.apparentTemperature
        val feelsFormatted = tempUnit.formatWithUnit(feelsC)
        val outfitTip = when {
            feelsC <= 2.0 -> "Heavy coat, gloves & warm layers (Feels like $feelsFormatted)."
            feelsC <= 11.0 -> "Warm jacket or sweater recommended (Feels like $feelsFormatted)."
            feelsC <= 19.0 -> "Light jacket or long sleeves ideal (Feels like $feelsFormatted)."
            feelsC <= 27.0 -> "Comfortable short sleeves & breathable fabric (Feels like $feelsFormatted)."
            else -> "Light, airy clothing & frequent water breaks (Feels like $feelsFormatted)."
        }
        list.add(
            WeatherInsight(
                title = "Comfort & Attire",
                detail = outfitTip,
                icon = Icons.Outlined.Checkroom,
                accent = Color(0xFFE65100)
            )
        )

        val sunText = if (overview.sunriseSunset.isDay) {
            "Sunset at ${timeFormat.formatTimeString(overview.sunriseSunset.sunsetTime)} • ${overview.sunriseSunset.daylightRemainingText}."
        } else {
            "Sunrise at ${timeFormat.formatTimeString(overview.sunriseSunset.sunriseTime)} • Clear breaks bring good night visibility."
        }
        list.add(
            WeatherInsight(
                title = if (overview.sunriseSunset.isDay) "Daylight Timing" else "Overnight Outlook",
                detail = sunText,
                icon = Icons.Outlined.WbTwilight,
                accent = Color(0xFF6A1B9A)
            )
        )
        list
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("smart_insights_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Daily Planning & Insights",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            insights.forEachIndexed { idx, insight ->
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = ripple(bounded = true),
                            onClick = {
                                onHaptic()
                                selectedInsight = insight
                            }
                        )
                        .testTag("smart_insight_row_$idx")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(insight.accent.copy(alpha = 0.14f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = insight.icon,
                                contentDescription = insight.title,
                                tint = insight.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = insight.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = insight.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    selectedInsight?.let { insight ->
        AlertDialog(
            onDismissRequest = { selectedInsight = null },
            title = { Text(insight.title) },
            text = { Text(insight.detail, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { selectedInsight = null }) {
                    Text("Got It")
                }
            }
        )
    }
}
