package app.atmos.weather.ui.radar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.atmos.weather.data.model.LocationItem
import app.atmos.weather.data.model.TemperatureUnit
import app.atmos.weather.data.model.WindSpeedUnit
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun InteractiveRadarMap(
    tileLoader: RadarTileLoader,
    basemap: BasemapType,
    selectedLayer: RadarLayer,
    radarHost: String,
    radarFrame: RealRadarFrame?,
    allRadarFrames: List<RealRadarFrame> = emptyList(),
    gridPoints: List<RadarGridPoint>,
    tempUnit: TemperatureUnit,
    speedUnit: WindSpeedUnit,
    myDeviceLocation: DeviceGpsPoint?,
    savedLocations: List<LocationItem>,
    selectedLocationId: String?,
    inspectedPoint: InspectedMapPoint?,
    initialLat: Double,
    initialLon: Double,
    initialZoom: Float,
    cameraTarget: MapCameraTarget?,
    zoomStepCommand: Pair<Int, Long>?,
    onCameraChanged: (lat: Double, lon: Double, zoom: Float) -> Unit,
    onMapTapped: (lat: Double, lon: Double) -> Unit,
    onCityPinTapped: (LocationItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val tileRevision by tileLoader.tileRevision.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var camLat by remember { mutableDoubleStateOf(MercatorProjection.clampLat(initialLat)) }
    var camLon by remember { mutableDoubleStateOf(MercatorProjection.wrapLon(initialLon)) }
    var camZoom by remember { mutableFloatStateOf(initialZoom.coerceIn(2.5f, 17.5f)) }

    val animLat = remember { Animatable(initialLat.toFloat()) }
    val animLon = remember { Animatable(initialLon.toFloat()) }
    val animZoom = remember { Animatable(initialZoom) }

    val currentLatState = rememberUpdatedState(camLat)
    val currentLonState = rememberUpdatedState(camLon)
    val currentZoomState = rememberUpdatedState(camZoom)
    val onCameraChangedState = rememberUpdatedState(onCameraChanged)
    val onMapTappedState = rememberUpdatedState(onMapTapped)

    fun smoothFlyTo(targetLat: Double, targetLon: Double, targetZoom: Float) {
        val clampedLat = MercatorProjection.clampLat(targetLat)
        val wrappedTargetLon = MercatorProjection.wrapLon(targetLon)
        val clampedZoom = targetZoom.coerceIn(2.5f, 17.5f)

        // Shortest-path longitude delta across +/-180
        var dLon = wrappedTargetLon - camLon
        if (dLon > 180.0) dLon -= 360.0
        if (dLon < -180.0) dLon += 360.0
        val startLon = camLon
        val endLon = startLon + dLon

        scope.launch {
            animLat.snapTo(camLat.toFloat())
            animLon.snapTo(startLon.toFloat())
            animZoom.snapTo(camZoom)
            val spec = tween<Float>(durationMillis = 420, easing = FastOutSlowInEasing)
            coroutineScope {
                launch {
                    animLat.animateTo(clampedLat.toFloat(), spec) {
                        camLat = value.toDouble()
                    }
                }
                launch {
                    animLon.animateTo(endLon.toFloat(), spec) {
                        camLon = MercatorProjection.wrapLon(value.toDouble())
                    }
                }
                launch {
                    animZoom.animateTo(clampedZoom, spec) {
                        camZoom = value
                    }
                }
            }
            onCameraChangedState.value(camLat, camLon, camZoom)
        }
    }

    var lastHandledToken by remember { mutableStateOf(cameraTarget?.token) }

    LaunchedEffect(cameraTarget?.token) {
        val target = cameraTarget ?: return@LaunchedEffect
        if (target.token != lastHandledToken) {
            lastHandledToken = target.token
            smoothFlyTo(target.latitude, target.longitude, target.zoom)
        }
    }

    LaunchedEffect(zoomStepCommand?.second) {
        val cmd = zoomStepCommand ?: return@LaunchedEffect
        val delta = cmd.first.toFloat()
        val targetZoom = (camZoom + delta).coerceIn(2.5f, 17.5f)
        smoothFlyTo(camLat, camLon, targetZoom)
    }

    // Pulsing GPS beacon animation
    val infiniteTransition = rememberInfiniteTransition(label = "gps_beacon")
    val gpsPulse by infiniteTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gps_pulse"
    )

    val bgColor = when (basemap) {
        BasemapType.OPEN_STREET_MAP -> Color(0xFFE7ECF0)
        BasemapType.ESRI_TOPO -> Color(0xFF121C26)
        BasemapType.ESRI_IMAGERY -> Color(0xFF0A141F)
    }
    val gridColor = when (basemap) {
        BasemapType.OPEN_STREET_MAP -> Color(0xFFCBD5DF).copy(alpha = 0.45f)
        BasemapType.ESRI_TOPO -> Color(0xFF26384A).copy(alpha = 0.45f)
        BasemapType.ESRI_IMAGERY -> Color(0xFF1D3145).copy(alpha = 0.45f)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .testTag("interactive_radar_map")
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        // Project geographic coordinates onto current screen pixel coordinates
        fun project(lat: Double, lon: Double): Offset {
            val z = camZoom.toDouble()
            val wSize = MercatorProjection.worldSize(z)
            val centerWX = MercatorProjection.lonToWorldX(camLon, z)
            val centerWY = MercatorProjection.latToWorldY(camLat, z)
            var dx = MercatorProjection.lonToWorldX(lon, z) - centerWX
            if (dx > wSize / 2.0) dx -= wSize
            if (dx < -wSize / 2.0) dx += wSize
            val dy = MercatorProjection.latToWorldY(lat, z) - centerWY
            return Offset((widthPx / 2.0 + dx).toFloat(), (heightPx / 2.0 + dy).toFloat())
        }

        // Prefetch visible radar tiles for all animation frames whenever frames load or camera settles
        LaunchedEffect(radarHost, allRadarFrames, selectedLayer, camLat, camLon, camZoom, widthPx, heightPx) {
            val isPrecipOrClouds = selectedLayer == RadarLayer.PRECIPITATION || selectedLayer == RadarLayer.CLOUDS
            if (!isPrecipOrClouds || radarHost.isBlank() || allRadarFrames.isEmpty() || widthPx <= 0f || heightPx <= 0f) {
                return@LaunchedEffect
            }
            kotlinx.coroutines.delay(140)
            val z = camZoom.toDouble()
            val baseZoom = floor(z).toInt().coerceIn(2, 17)
            val radarZoom = min(baseZoom, 6)
            val radarTileScale = 2.0.pow(z - radarZoom)
            val radarTilePx = MercatorProjection.TILE_SIZE * radarTileScale
            val radarTilesPerAxis = 1 shl radarZoom
            val centerWX = MercatorProjection.lonToWorldX(camLon, z)
            val centerWY = MercatorProjection.latToWorldY(camLat, z)
            val topLeftWX = centerWX - widthPx / 2.0
            val topLeftWY = centerWY - heightPx / 2.0

            val rStartX = floor(topLeftWX / radarTilePx).toInt()
            val rEndX = ceil((topLeftWX + widthPx) / radarTilePx).toInt()
            val rStartY = max(0, floor(topLeftWY / radarTilePx).toInt())
            val rEndY = min(radarTilesPerAxis - 1, ceil((topLeftWY + heightPx) / radarTilePx).toInt())
            val isClouds = selectedLayer == RadarLayer.CLOUDS

            allRadarFrames.forEach { frame ->
                val fPath = if (isClouds) frame.satellitePath else frame.path
                if (fPath.isNotBlank()) {
                    val fSourceId = "rv_${selectedLayer.name}_${fPath.hashCode()}"
                    for (rx in rStartX..rEndX) {
                        val wrappedRX = MercatorProjection.wrapTileX(rx, radarTilesPerAxis)
                        for (ry in rStartY..rEndY) {
                            val rKey = TileKey(fSourceId, radarZoom, wrappedRX, ry)
                            tileLoader.requestTile(
                                key = rKey,
                                candidateUrls = listOf(
                                    RadarTileLoader.radarTileUrl(radarHost, fPath, isClouds, radarZoom, wrappedRX, ry)
                                )
                            )
                        }
                    }
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(widthPx, heightPx) {
                    detectTransformGestures(panZoomLock = true) { centroid, pan, gestureZoom, _ ->
                        val curZ = currentZoomState.value.toDouble()
                        val curLat = currentLatState.value
                        val curLon = currentLonState.value

                        // Geographic point under pinch centroid before transform
                        val centerWX = MercatorProjection.lonToWorldX(curLon, curZ)
                        val centerWY = MercatorProjection.latToWorldY(curLat, curZ)
                        val focalWX = centerWX + (centroid.x - widthPx / 2.0)
                        val focalWY = centerWY + (centroid.y - heightPx / 2.0)
                        val focalLat = MercatorProjection.worldYToLat(focalWY, curZ)
                        val focalLon = MercatorProjection.worldXToLon(focalWX, curZ)

                        val zoomDelta = if (gestureZoom != 1f && gestureZoom > 0.01f) {
                            (ln(gestureZoom.toDouble()) / ln(2.0)).toFloat()
                        } else 0f
                        val newZ = (currentZoomState.value + zoomDelta).coerceIn(2.5f, 17.5f)
                        val newZD = newZ.toDouble()

                        val newFocalWX = MercatorProjection.lonToWorldX(focalLon, newZD)
                        val newFocalWY = MercatorProjection.latToWorldY(focalLat, newZD)

                        val newCenterWX = newFocalWX - (centroid.x + pan.x - widthPx / 2.0)
                        val newCenterWY = newFocalWY - (centroid.y + pan.y - heightPx / 2.0)

                        camZoom = newZ
                        camLat = MercatorProjection.worldYToLat(newCenterWY, newZD)
                        camLon = MercatorProjection.worldXToLon(newCenterWX, newZD)
                        onCameraChangedState.value(camLat, camLon, camZoom)
                    }
                }
                .pointerInput(widthPx, heightPx) {
                    detectTapGestures(
                        onTap = { tapOffset ->
                            val z = currentZoomState.value.toDouble()
                            val centerWX = MercatorProjection.lonToWorldX(currentLonState.value, z)
                            val centerWY = MercatorProjection.latToWorldY(currentLatState.value, z)
                            val tapWX = centerWX + (tapOffset.x - widthPx / 2.0)
                            val tapWY = centerWY + (tapOffset.y - heightPx / 2.0)
                            val tapLat = MercatorProjection.worldYToLat(tapWY, z)
                            val tapLon = MercatorProjection.worldXToLon(tapWX, z)
                            onMapTappedState.value(tapLat, tapLon)
                        },
                        onDoubleTap = { tapOffset ->
                            val z = currentZoomState.value.toDouble()
                            val centerWX = MercatorProjection.lonToWorldX(currentLonState.value, z)
                            val centerWY = MercatorProjection.latToWorldY(currentLatState.value, z)
                            val tapWX = centerWX + (tapOffset.x - widthPx / 2.0)
                            val tapWY = centerWY + (tapOffset.y - heightPx / 2.0)
                            val tapLat = MercatorProjection.worldYToLat(tapWY, z)
                            val tapLon = MercatorProjection.worldXToLon(tapWX, z)
                            smoothFlyTo(tapLat, tapLon, (currentZoomState.value + 1.5f).coerceAtMost(17.5f))
                        }
                    )
                }
        ) {
            // Observe tileRevision so Compose invalidates cleanly when any async tile arrives
            @Suppress("UNUSED_VARIABLE")
            val rev = tileRevision

            val z = camZoom.toDouble()
            val baseZoom = floor(z).toInt().coerceIn(2, 17)
            val tileScale = 2.0.pow(z - baseZoom)
            val tileScreenSize = MercatorProjection.TILE_SIZE * tileScale
            val tilesPerAxis = 1 shl baseZoom

            val centerWX = MercatorProjection.lonToWorldX(camLon, z)
            val centerWY = MercatorProjection.latToWorldY(camLat, z)
            val topLeftWX = centerWX - size.width / 2.0
            val topLeftWY = centerWY - size.height / 2.0

            val startTileX = floor(topLeftWX / tileScreenSize).toInt() - 1
            val endTileX = ceil((topLeftWX + size.width) / tileScreenSize).toInt() + 1
            val startTileY = max(0, floor(topLeftWY / tileScreenSize).toInt() - 1)
            val endTileY = min(tilesPerAxis - 1, ceil((topLeftWY + size.height) / tileScreenSize).toInt() + 1)

            // 1. Subtle cartographic graticule grid before tiles arrive
            for (tx in startTileX..endTileX) {
                val sx = (tx * tileScreenSize - topLeftWX).toFloat()
                drawLine(gridColor, Offset(sx, 0f), Offset(sx, size.height), strokeWidth = 1f)
            }
            for (ty in startTileY..endTileY) {
                val sy = (ty * tileScreenSize - topLeftWY).toFloat()
                drawLine(gridColor, Offset(0f, sy), Offset(size.width, sy), strokeWidth = 1f)
            }

            // 2. Render Basemap Tiles (with parent tile upscaling so zero blank flashes while panning/zooming)
            val basemapSourceId = "bm_${basemap.name}"
            for (tx in startTileX..endTileX) {
                val wrappedX = MercatorProjection.wrapTileX(tx, tilesPerAxis)
                for (ty in startTileY..endTileY) {
                    val dstX = floor(tx * tileScreenSize - topLeftWX).toInt()
                    val dstY = floor(ty * tileScreenSize - topLeftWY).toInt()
                    val dstRight = ceil((tx + 1) * tileScreenSize - topLeftWX).toInt()
                    val dstBottom = ceil((ty + 1) * tileScreenSize - topLeftWY).toInt()
                    val dstSize = IntSize(max(1, dstRight - dstX), max(1, dstBottom - dstY))
                    val dstOffset = IntOffset(dstX, dstY)

                    val key = TileKey(basemapSourceId, baseZoom, wrappedX, ty)
                    val bitmap = tileLoader.getCachedTile(key)
                    if (bitmap != null) {
                        drawImage(
                            image = bitmap,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(bitmap.width, bitmap.height),
                            dstOffset = dstOffset,
                            dstSize = dstSize
                        )
                    } else {
                        val parent = tileLoader.findBestParentTile(basemapSourceId, baseZoom, wrappedX, ty)
                        if (parent != null) {
                            val (parentBmp, dz, parentCoords) = parent
                            val factor = 1 shl dz
                            val subX = (wrappedX - parentCoords.first * factor).coerceIn(0, factor - 1)
                            val subY = (ty - parentCoords.second * factor).coerceIn(0, factor - 1)
                            val chunkW = parentBmp.width / factor
                            val chunkH = parentBmp.height / factor
                            drawImage(
                                image = parentBmp,
                                srcOffset = IntOffset(subX * chunkW, subY * chunkH),
                                srcSize = IntSize(max(1, chunkW), max(1, chunkH)),
                                dstOffset = dstOffset,
                                dstSize = dstSize
                            )
                        }
                        tileLoader.requestTile(
                            key = key,
                            candidateUrls = RadarTileLoader.basemapCandidateUrls(basemap, baseZoom, wrappedX, ty)
                        )
                    }
                }
            }

            // 3. Render RainViewer Live Precipitation or Cloud Satellite Layer (zoom <= 6 for fast reliable coverage + double-buffering)
            val isPrecipOrClouds = selectedLayer == RadarLayer.PRECIPITATION || selectedLayer == RadarLayer.CLOUDS
            val overlayPath = if (selectedLayer == RadarLayer.CLOUDS) {
                radarFrame?.satellitePath.orEmpty()
            } else {
                radarFrame?.path.orEmpty()
            }
            if (isPrecipOrClouds && radarHost.isNotBlank() && overlayPath.isNotBlank()) {
                val radarZoom = min(baseZoom, 6)
                val radarTileScale = 2.0.pow(z - radarZoom)
                val radarTilePx = MercatorProjection.TILE_SIZE * radarTileScale
                val radarTilesPerAxis = 1 shl radarZoom
                val radarSourceId = "rv_${selectedLayer.name}_${overlayPath.hashCode()}"

                val rStartX = floor(topLeftWX / radarTilePx).toInt()
                val rEndX = ceil((topLeftWX + size.width) / radarTilePx).toInt()
                val rStartY = max(0, floor(topLeftWY / radarTilePx).toInt())
                val rEndY = min(radarTilesPerAxis - 1, ceil((topLeftWY + size.height) / radarTilePx).toInt())

                val isClouds = selectedLayer == RadarLayer.CLOUDS
                val overlayAlpha = if (isClouds) 0.58f else 0.74f
                val activeFrameIdx = allRadarFrames.indexOfFirst { it.id == radarFrame?.id }

                for (rx in rStartX..rEndX) {
                    val wrappedRX = MercatorProjection.wrapTileX(rx, radarTilesPerAxis)
                    for (ry in rStartY..rEndY) {
                        val rDstX = floor(rx * radarTilePx - topLeftWX).toInt()
                        val rDstY = floor(ry * radarTilePx - topLeftWY).toInt()
                        val rDstRight = ceil((rx + 1) * radarTilePx - topLeftWX).toInt()
                        val rDstBottom = ceil((ry + 1) * radarTilePx - topLeftWY).toInt()
                        val rDstSize = IntSize(max(1, rDstRight - rDstX), max(1, rDstBottom - rDstY))

                        val rKey = TileKey(radarSourceId, radarZoom, wrappedRX, ry)
                        val rBmp = tileLoader.getCachedTile(rKey)
                        if (rBmp != null) {
                            drawImage(
                                image = rBmp,
                                srcOffset = IntOffset.Zero,
                                srcSize = IntSize(rBmp.width, rBmp.height),
                                dstOffset = IntOffset(rDstX, rDstY),
                                dstSize = rDstSize,
                                alpha = overlayAlpha
                            )
                        } else {
                            // Double-buffer: keep showing nearest already-cached frame tile while target tile loads
                            if (allRadarFrames.isNotEmpty()) {
                                val searchOrder = allRadarFrames.indices.sortedBy { idx ->
                                    if (activeFrameIdx >= 0) kotlin.math.abs(idx - activeFrameIdx) else idx
                                }
                                for (idx in searchOrder) {
                                    val candidate = allRadarFrames[idx]
                                    val cPath = if (isClouds) candidate.satellitePath else candidate.path
                                    if (cPath.isNotBlank() && cPath != overlayPath) {
                                        val fallbackKey = TileKey(
                                            sourceId = "rv_${selectedLayer.name}_${cPath.hashCode()}",
                                            z = radarZoom,
                                            x = wrappedRX,
                                            y = ry
                                        )
                                        val fallbackBmp = tileLoader.getCachedTile(fallbackKey)
                                        if (fallbackBmp != null) {
                                            drawImage(
                                                image = fallbackBmp,
                                                srcOffset = IntOffset.Zero,
                                                srcSize = IntSize(fallbackBmp.width, fallbackBmp.height),
                                                dstOffset = IntOffset(rDstX, rDstY),
                                                dstSize = rDstSize,
                                                alpha = overlayAlpha * 0.85f
                                            )
                                            break
                                        }
                                    }
                                }
                            }
                            tileLoader.requestTile(
                                key = rKey,
                                candidateUrls = listOf(
                                    RadarTileLoader.radarTileUrl(radarHost, overlayPath, isClouds, radarZoom, wrappedRX, ry)
                                )
                            )
                        }
                    }
                }
            }

            // 4. Temperature Thermal Glow Overlay or Wind Vector Arrows on Canvas
            if (selectedLayer == RadarLayer.TEMPERATURE) {
                val mpp = MercatorProjection.metersPerPixel(camLat, z)
                val haloRadiusPx = (42_000.0 / mpp).toFloat().coerceIn(22f, 180f)
                gridPoints.forEach { pt ->
                    val pos = project(pt.lat, pt.lon)
                    val color = when {
                        pt.tempC >= 35.0 -> Color(0xFFEF5350)
                        pt.tempC >= 24.0 -> Color(0xFFFFA726)
                        pt.tempC >= 10.0 -> Color(0xFF66BB6A)
                        else -> Color(0xFF42A5F5)
                    }
                    drawCircle(
                        color = color.copy(alpha = 0.34f),
                        radius = haloRadiusPx,
                        center = pos
                    )
                }
            } else if (selectedLayer == RadarLayer.WIND) {
                gridPoints.forEach { pt ->
                    val pos = project(pt.lat, pt.lon)
                    val arrowColor = when {
                        pt.windKmh > 75.0 -> Color(0xFFE91E63)
                        pt.windKmh >= 50.0 -> Color(0xFF0288D1)
                        pt.windKmh >= 30.0 -> Color(0xFF29B6F6)
                        else -> Color(0xFF4FC3F7)
                    }
                    rotate(degrees = pt.windDirDeg.toFloat(), pivot = pos) {
                        val arrowPath = Path().apply {
                            moveTo(pos.x, pos.y - 16f)
                            lineTo(pos.x + 10f, pos.y + 12f)
                            lineTo(pos.x, pos.y + 6f)
                            lineTo(pos.x - 10f, pos.y + 12f)
                            close()
                        }
                        drawPath(arrowPath, color = arrowColor)
                        drawPath(arrowPath, color = Color.White, style = Stroke(width = 2.2f))
                    }
                }
            }

            // 5. GPS Accuracy Circle & Pulsing Blue Beacon
            myDeviceLocation?.let { gps ->
                val gpsPos = project(gps.latitude, gps.longitude)
                val mpp = MercatorProjection.metersPerPixel(gps.latitude, z)
                val accRadius = (gps.accuracyMeters.coerceIn(30f, 3000f) / mpp.toFloat()).coerceIn(26f, 220f)

                drawCircle(
                    color = Color(0xFF42A5F5).copy(alpha = 0.16f),
                    radius = accRadius,
                    center = gpsPos
                )
                drawCircle(
                    color = Color(0xFF1E88E5).copy(alpha = 0.45f),
                    radius = accRadius,
                    center = gpsPos,
                    style = Stroke(width = 2.5f)
                )

                // Expanding pulse wave
                val pulseRadius = 18f + 42f * gpsPulse
                drawCircle(
                    color = Color(0xFF1E88E5).copy(alpha = (1f - gpsPulse) * 0.55f),
                    radius = pulseRadius,
                    center = gpsPos
                )

                // White halo + Blue core dot
                drawCircle(color = Color.Black.copy(alpha = 0.22f), radius = 19f, center = gpsPos + Offset(0f, 3f))
                drawCircle(color = Color.White, radius = 17f, center = gpsPos)
                drawCircle(color = Color(0xFF1E88E5), radius = 12f, center = gpsPos)
            }
        }

        // Overlay Composable Pills (Grid Labels, Saved City Pins, GPS Badge, Probe Pin, Scale Bar)
        if (selectedLayer == RadarLayer.TEMPERATURE) {
            gridPoints.forEach { pt ->
                val pos = project(pt.lat, pt.lon)
                if (pos.x in -60f..(widthPx + 60f) && pos.y in -40f..(heightPx + 40f)) {
                    val tColor = when {
                        pt.tempC >= 35.0 -> Color(0xFFEF5350)
                        pt.tempC >= 24.0 -> Color(0xFFFFA726)
                        pt.tempC >= 10.0 -> Color(0xFF66BB6A)
                        else -> Color(0xFF42A5F5)
                    }
                    Surface(
                        color = Color(0xFF0F1924).copy(alpha = 0.84f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (pos.x - with(density) { 22.dp.toPx() }).roundToInt(),
                                    (pos.y - with(density) { 12.dp.toPx() }).roundToInt()
                                )
                            }
                            .border(1.5.dp, tColor, RoundedCornerShape(10.dp))
                    ) {
                        Text(
                            text = tempUnit.formatWithUnit(pt.tempC),
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        } else if (selectedLayer == RadarLayer.WIND) {
            gridPoints.forEach { pt ->
                val pos = project(pt.lat, pt.lon)
                if (pos.x in -60f..(widthPx + 60f) && pos.y in -40f..(heightPx + 40f)) {
                    Surface(
                        color = Color(0xFF0F1924).copy(alpha = 0.78f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.offset {
                            IntOffset(
                                (pos.x - with(density) { 24.dp.toPx() }).roundToInt(),
                                (pos.y + with(density) { 14.dp.toPx() }).roundToInt()
                            )
                        }
                    ) {
                        Text(
                            text = speedUnit.format(pt.windKmh),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Saved City Pins
        savedLocations.forEach { loc ->
            if (!loc.isCurrentLocation) {
                val pos = project(loc.latitude, loc.longitude)
                if (pos.x in -80f..(widthPx + 80f) && pos.y in -50f..(heightPx + 50f)) {
                    val isSelected = loc.id == selectedLocationId
                    Surface(
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(14.dp),
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (pos.x - with(density) { 36.dp.toPx() }).roundToInt(),
                                    (pos.y - with(density) { 16.dp.toPx() }).roundToInt()
                                )
                            }
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = 1.5.dp,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { onCityPinTapped(loc) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = if (isSelected) Color.White else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = loc.name,
                                color = if (isSelected) Color.White else Color(0xFF191C20),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // GPS Pill Badge under the pulsing blue beacon
        myDeviceLocation?.let { gps ->
            val gpsPos = project(gps.latitude, gps.longitude)
            if (gpsPos.x in -80f..(widthPx + 80f) && gpsPos.y in -60f..(heightPx + 60f)) {
                Surface(
                    color = Color(0xFF0F1924).copy(alpha = 0.88f),
                    shape = RoundedCornerShape(10.dp),
                    shadowElevation = 4.dp,
                    modifier = Modifier.offset {
                        IntOffset(
                            (gpsPos.x - with(density) { 42.dp.toPx() }).roundToInt(),
                            (gpsPos.y + with(density) { 16.dp.toPx() }).roundToInt()
                        )
                    }
                ) {
                    Text(
                        text = "You • ${gps.label}",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // Tapped Spot Probe Pin
        inspectedPoint?.let { pt ->
            val pos = project(pt.location.latitude, pt.location.longitude)
            if (pos.x in -40f..(widthPx + 40f) && pos.y in -40f..(heightPx + 40f)) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (pos.x - with(density) { 11.dp.toPx() }).roundToInt(),
                                (pos.y - with(density) { 11.dp.toPx() }).roundToInt()
                            )
                        }
                        .size(22.dp)
                        .background(Color.White, CircleShape)
                        .padding(3.dp)
                        .background(Color(0xFFFF6D00), CircleShape)
                )
            }
        }

        // Crisp Scale Indicator at bottom-left above scrubber dock
        val scaleTargetMeters = 80f * with(density) { 1.dp.toPx() } * MercatorProjection.metersPerPixel(camLat, camZoom.toDouble())
        val (niceMeters, scaleLabel) = remember(scaleTargetMeters) {
            val steps = listOf(
                500.0 to "500 m",
                1000.0 to "1 km",
                2000.0 to "2 km",
                5000.0 to "5 km",
                10000.0 to "10 km",
                25000.0 to "25 km",
                50000.0 to "50 km",
                100000.0 to "100 km",
                250000.0 to "250 km",
                500000.0 to "500 km",
                1000000.0 to "1000 km"
            )
            steps.minByOrNull { kotlin.math.abs(it.first - scaleTargetMeters) } ?: (10000.0 to "10 km")
        }
        val mpp = MercatorProjection.metersPerPixel(camLat, camZoom.toDouble())
        val barWidthDp = with(density) { (niceMeters / mpp).toFloat().coerceIn(36f, 140f).toDp() }

        val scaleBottomPad by animateDpAsState(
            targetValue = if (inspectedPoint != null) 222.dp else 134.dp,
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "scale_bottom_pad"
        )

        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 16.dp, bottom = scaleBottomPad)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(barWidthDp)
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f), RoundedCornerShape(2.dp))
                )
                Text(
                    text = scaleLabel,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
