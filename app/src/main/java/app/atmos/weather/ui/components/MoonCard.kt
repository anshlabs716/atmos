package app.atmos.weather.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.atmos.weather.R
import app.atmos.weather.data.model.MoonData
import app.atmos.weather.data.model.MoonPhase
import app.atmos.weather.data.model.TimeFormat
import app.atmos.weather.sensors.ParallaxOffset

@Composable
fun MoonCard(
    moonData: MoonData,
    parallax: ParallaxOffset,
    timeFormat: TimeFormat = TimeFormat.H24,
    onHaptic: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val parallaxOffset = IntOffset(
        x = (parallax.effectiveRoll * 10).toInt(),
        y = (parallax.effectivePitch * 8).toInt()
    )

    var showMoonDialog by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = {
                    onHaptic()
                    showMoonDialog = true
                }
            )
            .testTag("moon_schedule_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Row: Icon + Title + Clickable Horizon Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bedtime,
                        contentDescription = "Moon Phase",
                        tint = Color(0xFF90CAF9),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Moon & Astronomy",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    color = if (moonData.isMoonAboveHorizon) Color(0xFF1E88E5).copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onHaptic()
                            showMoonDialog = true
                        }
                        .testTag("moon_visibility_badge")
                ) {
                    Text(
                        text = if (moonData.isMoonAboveHorizon) "Moon Visible" else "Below Horizon",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (moonData.isMoonAboveHorizon) Color(0xFF90CAF9) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 11.sp
                    )
                }
            }

            // Visual Moon Illustration & Phase Display
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = moonData.phase.title,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${moonData.illuminationPercent}% illuminated • ${moonData.nextEventName} in ${moonData.nextEventDays}d",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = moonData.phase.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }

                // High-Definition Illustrated Moon with Dynamic Curved Phase Mask & Parallax
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF0A111C),
                    border = BorderStroke(1.dp, Color(0xFF90CAF9).copy(alpha = 0.35f)),
                    modifier = Modifier
                        .size(92.dp)
                        .offset { parallaxOffset }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(id = R.drawable.img_moon_astronomy),
                            contentDescription = "Realistic Moon - ${moonData.phase.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                        )

                        if (moonData.phase != MoonPhase.FULL_MOON) {
                            Canvas(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(CircleShape)
                            ) {
                                drawPhaseShadowMask(moonData)
                            }
                        }
                    }
                }
            }

            // Clickable Moonrise and Moonset Lines
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onHaptic()
                            showMoonDialog = true
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("moonrise_time_item")
                ) {
                    Text(
                        text = "Moonrise",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = timeFormat.formatTimeString(moonData.moonriseTime),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = "${moonData.dateText} (${moonData.timezone})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontSize = 11.sp
                )

                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onHaptic()
                            showMoonDialog = true
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("moonset_time_item")
                ) {
                    Text(
                        text = "Moonset",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = timeFormat.formatTimeString(moonData.moonsetTime),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    if (showMoonDialog) {
        val stargazingTip = when {
            moonData.illuminationPercent <= 25 -> "Dark lunar skies — ideal conditions for viewing faint constellations and stars."
            moonData.illuminationPercent >= 75 -> "Bright moonlit night — the Moon's surface features stand out clearly."
            else -> "Balanced moonlight — great evening visibility along the lunar terminator."
        }
        AlertDialog(
            onDismissRequest = { showMoonDialog = false },
            title = { Text("${moonData.phase.title} • Astronomy Guide") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${moonData.illuminationPercent}% Illuminated • ${if (moonData.isMoonAboveHorizon) "Currently Visible" else "Below Horizon"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = moonData.phase.description,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "• Moonrise: ${timeFormat.formatTimeString(moonData.moonriseTime)}\n• Moonset: ${timeFormat.formatTimeString(moonData.moonsetTime)}\n• Upcoming Phase: ${moonData.nextEventName} in ${moonData.nextEventDays} days\n• Night Sky Note: $stargazingTip",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoonDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

private fun DrawScope.drawPhaseShadowMask(moonData: MoonData) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val r = w / 2f
    val shadowColor = Color(0xFF060B14).copy(alpha = 0.86f)
    val fullBounds = Rect(0f, 0f, w, h)

    when (moonData.phase) {
        MoonPhase.NEW_MOON -> {
            drawCircle(color = shadowColor, radius = r, center = Offset(cx, cy))
        }
        MoonPhase.FIRST_QUARTER -> {
            val leftHalf = Path().apply {
                arcTo(fullBounds, startAngleDegrees = 90f, sweepAngleDegrees = 180f, forceMoveTo = true)
                close()
            }
            drawPath(leftHalf, color = shadowColor)
        }
        MoonPhase.LAST_QUARTER -> {
            val rightHalf = Path().apply {
                arcTo(fullBounds, startAngleDegrees = -90f, sweepAngleDegrees = 180f, forceMoveTo = true)
                close()
            }
            drawPath(rightHalf, color = shadowColor)
        }
        MoonPhase.WAXING_CRESCENT -> {
            val path = Path().apply {
                moveTo(cx, 0f)
                arcTo(fullBounds, startAngleDegrees = -90f, sweepAngleDegrees = -180f, forceMoveTo = false)
                quadraticTo(cx + r * 0.65f, cy, cx, 0f)
                close()
            }
            drawPath(path, color = shadowColor)
        }
        MoonPhase.WAXING_GIBBOUS -> {
            val path = Path().apply {
                moveTo(cx, 0f)
                arcTo(fullBounds, startAngleDegrees = -90f, sweepAngleDegrees = -180f, forceMoveTo = false)
                quadraticTo(cx - r * 0.55f, cy, cx, 0f)
                close()
            }
            drawPath(path, color = shadowColor)
        }
        MoonPhase.WANING_CRESCENT -> {
            val path = Path().apply {
                moveTo(cx, 0f)
                arcTo(fullBounds, startAngleDegrees = -90f, sweepAngleDegrees = 180f, forceMoveTo = false)
                quadraticTo(cx - r * 0.65f, cy, cx, 0f)
                close()
            }
            drawPath(path, color = shadowColor)
        }
        MoonPhase.WANING_GIBBOUS -> {
            val path = Path().apply {
                moveTo(cx, 0f)
                arcTo(fullBounds, startAngleDegrees = -90f, sweepAngleDegrees = 180f, forceMoveTo = false)
                quadraticTo(cx + r * 0.55f, cy, cx, 0f)
                close()
            }
            drawPath(path, color = shadowColor)
        }
        MoonPhase.FULL_MOON -> Unit
    }
}
