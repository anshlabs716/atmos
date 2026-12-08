package app.atmos.weather.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterDrama
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.atmos.weather.data.model.AirQualityData
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.atmos.weather.data.model.formatOneDecimal

@Composable
fun AirQualityCard(
    airQuality: AirQualityData?,
    aqiScale: app.atmos.weather.data.model.AqiScale = app.atmos.weather.data.model.AqiScale.US_EPA,
    onHaptic: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (airQuality == null) return

    var showDialog by remember { mutableStateOf(false) }
    val category = airQuality.category
    val catColor = category.color
    val aqiBadgeText = when (aqiScale) {
        app.atmos.weather.data.model.AqiScale.US_EPA -> "US AQI ${airQuality.aqi}"
        app.atmos.weather.data.model.AqiScale.EUROPEAN_EAQI -> {
            val eaqi = when {
                airQuality.pm25 <= 10.0 -> "1 • Good"
                airQuality.pm25 <= 20.0 -> "2 • Fair"
                airQuality.pm25 <= 25.0 -> "3 • Mod"
                airQuality.pm25 <= 50.0 -> "4 • Poor"
                else -> "5 • Very Poor"
            }
            "EAQI $eaqi"
        }
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = {
                    onHaptic()
                    showDialog = true
                }
            )
            .testTag("air_quality_card"),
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
                            .background(catColor.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FilterDrama,
                            contentDescription = "Air quality",
                            tint = catColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = "Air Quality",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // AQI Number Pill
                SurfaceBadge(
                    text = aqiBadgeText,
                    badgeColor = catColor
                )
            }

            // Category and description
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.titleLarge,
                    color = catColor
                )
                Text(
                    text = category.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Metric pills (PM2.5, PM10)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricPill(
                    label = "PM2.5",
                    value = "${formatOneDecimal(airQuality.pm25)} µg/m³",
                    modifier = Modifier.weight(1f)
                )
                MetricPill(
                    label = "PM10",
                    value = "${formatOneDecimal(airQuality.pm10)} µg/m³",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Air Quality Guide")
                    SurfaceBadge(text = "AQI ${airQuality.aqi}", badgeColor = catColor)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${category.label}: ${category.description}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = catColor
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Pollutant Concentrations:",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "• PM2.5: ${formatOneDecimal(airQuality.pm25)} µg/m³ (Fine respirable particles)\n• PM10: ${formatOneDecimal(airQuality.pm10)} µg/m³ (Inhalable dust and pollen)${airQuality.ozone?.let { "\n• Ozone (O₃): ${formatOneDecimal(it)} µg/m³" } ?: ""}${airQuality.nitrogenDioxide?.let { "\n• NO₂: ${formatOneDecimal(it)} µg/m³" } ?: ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Health & Activity Advice:",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val adviceText = when (category) {
                        app.atmos.weather.data.model.AqiCategory.GOOD -> "Ideal air quality for all outdoor sports, running, and ventilation."
                        app.atmos.weather.data.model.AqiCategory.MODERATE -> "Acceptable for most people. Unusually sensitive individuals should monitor respiratory symptoms."
                        app.atmos.weather.data.model.AqiCategory.UNHEALTHY_SENSITIVE -> "People with asthma, children, and elderly should reduce strenuous outdoor exertion."
                        app.atmos.weather.data.model.AqiCategory.UNHEALTHY -> "Avoid prolonged outdoor workouts. Wear an N95/FFP2 mask if commuting along busy roadways."
                        app.atmos.weather.data.model.AqiCategory.VERY_UNHEALTHY,
                        app.atmos.weather.data.model.AqiCategory.HAZARDOUS -> "Stay indoors with windows closed. Run an indoor HEPA air purifier."
                        else -> "Monitor air quality conditions before planning outdoor activities."
                    }
                    Text(
                        text = adviceText,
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

@Composable
private fun SurfaceBadge(
    text: String,
    badgeColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(badgeColor.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = badgeColor,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun MetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
