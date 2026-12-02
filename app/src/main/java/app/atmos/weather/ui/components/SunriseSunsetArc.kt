package app.atmos.weather.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.atmos.weather.R
import app.atmos.weather.data.model.SunriseSunsetData
import app.atmos.weather.data.model.TimeFormat
import app.atmos.weather.sensors.ParallaxOffset

@Composable
fun SunriseSunsetArc(
    data: SunriseSunsetData,
    parallax: ParallaxOffset,
    timeFormat: TimeFormat = TimeFormat.H24,
    onHaptic: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val parallaxOffset = IntOffset(
        x = (parallax.effectiveRoll * 8).toInt(),
        y = (parallax.effectivePitch * 6).toInt()
    )

    var showSunDialog by remember { mutableStateOf(false) }
    var dialogFocus by remember { mutableStateOf("Sun Schedule") }

    val sunBitmap = ImageBitmap.imageResource(id = R.drawable.img_sun_radiant)
    val moonBitmap = ImageBitmap.imageResource(id = R.drawable.img_moon_astronomy)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = {
                    onHaptic()
                    dialogFocus = "Solar Timeline & Golden Hour"
                    showSunDialog = true
                }
            )
            .testTag("sunrise_sunset_card"),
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WbTwilight,
                        contentDescription = "Sunrise and sunset",
                        tint = Color(0xFFFFB300),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Sun Schedule",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onHaptic()
                            dialogFocus = "Daylight Window"
                            showSunDialog = true
                        }
                        .testTag("daylight_remaining_pill")
                ) {
                    Text(
                        text = data.daylightRemainingText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // Visual Arc Canvas with Parallax Layer & Clipped Circular Sun/Moon Discs
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(136.dp)
                        .offset { parallaxOffset }
                ) {
                    val w = size.width
                    val h = size.height
                    val horizonY = h * 0.80f

                    val p0 = Offset(w * 0.12f, horizonY)
                    val p1 = Offset(w * 0.28f, h * 0.08f)
                    val p2 = Offset(w * 0.72f, h * 0.08f)
                    val p3 = Offset(w * 0.88f, horizonY)

                    // Horizon baseline
                    drawLine(
                        color = Color(0xFF90A4AE).copy(alpha = 0.35f),
                        start = Offset(w * 0.04f, horizonY),
                        end = Offset(w * 0.96f, horizonY),
                        strokeWidth = 2.5f,
                        cap = StrokeCap.Round
                    )

                    // Full dashed trajectory arc
                    val arcPath = Path().apply {
                        moveTo(p0.x, p0.y)
                        cubicTo(p1.x, p1.y, p2.x, p2.y, p3.x, p3.y)
                    }
                    drawPath(
                        path = arcPath,
                        color = Color(0xFFFFD54F).copy(alpha = 0.38f),
                        style = Stroke(
                            width = 3.5f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                        )
                    )

                    val progress = data.sunProgress.coerceIn(0f, 1f)
                    fun bezierAt(t: Float): Offset {
                        val u = 1f - t
                        val bx = (u * u * u * p0.x) + (3 * u * u * t * p1.x) + (3 * u * t * t * p2.x) + (t * t * t * p3.x)
                        val by = (u * u * u * p0.y) + (3 * u * u * t * p1.y) + (3 * u * t * t * p2.y) + (t * t * t * p3.y)
                        return Offset(bx, by)
                    }

                    // Lit daylight progress curve & soft gradient wedge when daytime
                    if (data.isDay && progress > 0.01f) {
                        val steps = 28
                        val maxStep = (progress * steps).toInt().coerceAtLeast(1)
                        val litLinePath = Path().apply { moveTo(p0.x, p0.y) }
                        val litFillPath = Path().apply { moveTo(p0.x, horizonY) }
                        var lastPt = p0
                        for (s in 1..maxStep) {
                            val pt = bezierAt((s.toFloat() / steps).coerceAtMost(progress))
                            litLinePath.lineTo(pt.x, pt.y)
                            litFillPath.lineTo(pt.x, pt.y)
                            lastPt = pt
                        }
                        litFillPath.lineTo(lastPt.x, horizonY)
                        litFillPath.close()

                        drawPath(
                            path = litFillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFFFFD54F).copy(alpha = 0.26f),
                                    Color(0xFFFFB300).copy(alpha = 0.03f)
                                ),
                                startY = h * 0.1f,
                                endY = horizonY
                            )
                        )
                        drawPath(
                            path = litLinePath,
                            color = Color(0xFFFFCA28),
                            style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                        )
                    }

                    // Horizon sunrise & sunset marker dots
                    drawCircle(color = Color(0xFFFFB74D), radius = 6f, center = p0)
                    drawCircle(color = Color(0xFFFF8A65), radius = 6f, center = p3)

                    val bodyPos = if (data.isDay) {
                        bezierAt(progress)
                    } else {
                        val nightX = if (data.sunProgress < 0f) p0.x else p3.x
                        Offset(nightX, horizonY)
                    }

                    val diameter = if (data.isDay) 46 else 36
                    val radiusPx = diameter / 2f
                    val glowRadius = if (data.isDay) 44f else 30f
                    val glowColor = if (data.isDay) Color(0xFFFFD54F).copy(alpha = 0.55f) else Color(0xFF90CAF9).copy(alpha = 0.45f)

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor, Color.Transparent),
                            center = bodyPos,
                            radius = glowRadius
                        ),
                        radius = glowRadius,
                        center = bodyPos
                    )

                    val ovalRect = Rect(
                        left = bodyPos.x - radiusPx,
                        top = bodyPos.y - radiusPx,
                        right = bodyPos.x + radiusPx,
                        bottom = bodyPos.y + radiusPx
                    )
                    val clipOval = Path().apply { addOval(ovalRect) }
                    clipPath(clipOval) {
                        drawImage(
                            image = if (data.isDay) sunBitmap else moonBitmap,
                            dstOffset = IntOffset(ovalRect.left.toInt(), ovalRect.top.toInt()),
                            dstSize = IntSize(diameter, diameter)
                        )
                    }
                    drawCircle(
                        color = if (data.isDay) Color(0xFFFFE082).copy(alpha = 0.85f) else Color(0xFFBBDEFB).copy(alpha = 0.7f),
                        radius = radiusPx,
                        center = bodyPos,
                        style = Stroke(width = 2f)
                    )
                }
            }

            // Clickable Sunrise and Sunset Lines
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
                            dialogFocus = "Sunrise & Morning Light"
                            showSunDialog = true
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("sunrise_time_item")
                ) {
                    Text(
                        text = "Sunrise",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = timeFormat.formatTimeString(data.sunriseTime),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Text(
                    text = data.daylightDurationText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )

                Column(
                    horizontalAlignment = Alignment.End,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onHaptic()
                            dialogFocus = "Sunset & Dusk"
                            showSunDialog = true
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("sunset_time_item")
                ) {
                    Text(
                        text = "Sunset",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = timeFormat.formatTimeString(data.sunsetTime),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    if (showSunDialog) {
        val formattedSunrise = timeFormat.formatTimeString(data.sunriseTime)
        val formattedSunset = timeFormat.formatTimeString(data.sunsetTime)
        val solarNoonMillis = if (data.sunriseEpoch > 0 && data.sunsetEpoch > data.sunriseEpoch) {
            (data.sunriseEpoch + data.sunsetEpoch) / 2
        } else 0L
        val solarNoonText = if (solarNoonMillis > 0L) timeFormat.formatEpochMillis(solarNoonMillis) else "Midday"

        AlertDialog(
            onDismissRequest = { showSunDialog = false },
            title = { Text(dialogFocus) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "$formattedSunrise — $formattedSunset",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = data.daylightRemainingText,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "• Total Daylight: ${data.daylightDurationText}\n• Solar Noon (Peak Elevation): $solarNoonText\n• Golden Hour Window: ~45 mins after sunrise ($formattedSunrise) and before sunset ($formattedSunset).\n• Current Sky State: ${if (data.isDay) "Sun is above the horizon" else "Sun is below the horizon"}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSunDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}
