package app.atmos.weather.ui.radar

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.atmos.weather.data.model.TemperatureUnit
import app.atmos.weather.data.model.WindSpeedUnit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject

@Composable
fun RadarScreen(
    viewModel: RadarViewModel,
    modifier: Modifier = Modifier
) {
    val selectedLocation by viewModel.selectedLocation.collectAsStateWithLifecycle()
    val userPreferences by viewModel.userPreferences.collectAsStateWithLifecycle()
    val selectedBasemap by viewModel.selectedBasemap.collectAsStateWithLifecycle()
    val selectedLayer by viewModel.selectedLayer.collectAsStateWithLifecycle()
    val radarHost by viewModel.radarHost.collectAsStateWithLifecycle()
    val frames by viewModel.frames.collectAsStateWithLifecycle()
    val currentFrameIndex by viewModel.currentFrameIndex.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isLoadingRadar by viewModel.isLoadingRadar.collectAsStateWithLifecycle()
    val radarError by viewModel.radarError.collectAsStateWithLifecycle()
    val gridPoints by viewModel.gridPoints.collectAsStateWithLifecycle()

    val haptic = LocalHapticFeedback.current
    fun triggerHaptic() {
        if (userPreferences.hapticFeedbackEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    var showBasemapMenu by remember { mutableStateOf(false) }
    var showLayerMenu by remember { mutableStateOf(false) }

    val mapBgColor = when (selectedBasemap) {
        BasemapType.OPEN_STREET_MAP -> Color(0xFFE8ECEF)
        BasemapType.ESRI_TOPO -> Color(0xFF141F28)
        BasemapType.ESRI_IMAGERY -> Color(0xFF0F1A24)
    }

    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var isWebViewReady by remember { mutableStateOf(false) }
    val lat = selectedLocation?.latitude ?: 51.5074
    val lon = selectedLocation?.longitude ?: -0.1278

    val timelineListState = rememberLazyListState()
    LaunchedEffect(currentFrameIndex, frames.size) {
        if (currentFrameIndex in frames.indices) {
            timelineListState.animateScrollToItem(currentFrameIndex)
        }
    }

    // Update basemap dynamically without reloading Leaflet DOM
    LaunchedEffect(isWebViewReady, selectedBasemap) {
        val wv = webViewInstance ?: return@LaunchedEffect
        if (!isWebViewReady) return@LaunchedEffect
        val (tileUrl, tileAttr) = basemapTileConfig(selectedBasemap)
        val js = "if (window.setBasemap) window.setBasemap(${JSONObject.quote(tileUrl)}, ${JSONObject.quote(tileAttr)});"
        wv.evaluateJavascript(js, null)
    }

    // Recenter map dynamically when active city changes
    LaunchedEffect(isWebViewReady, lat, lon) {
        val wv = webViewInstance ?: return@LaunchedEffect
        if (!isWebViewReady) return@LaunchedEffect
        val js = "if (window.recenterMap) window.recenterMap($lat, $lon);"
        wv.evaluateJavascript(js, null)
    }

    // Push live Radar/Satellite tile frame + Regional Wind/Temp telemetry grid whenever state updates
    val currentFrame = frames.getOrNull(currentFrameIndex)
    LaunchedEffect(
        isWebViewReady,
        selectedLayer,
        radarHost,
        currentFrameIndex,
        currentFrame?.path,
        currentFrame?.satellitePath,
        gridPoints,
        userPreferences.tempUnit,
        userPreferences.speedUnit
    ) {
        val wv = webViewInstance ?: return@LaunchedEffect
        if (!isWebViewReady) return@LaunchedEffect

        when (selectedLayer) {
            RadarLayer.PRECIPITATION -> {
                val path = currentFrame?.path.orEmpty()
                wv.evaluateJavascript(
                    "if (window.setRadarFrame) window.setRadarFrame(${JSONObject.quote(radarHost)}, ${JSONObject.quote(path)}, false);",
                    null
                )
                wv.evaluateJavascript(
                    "if (window.setGridOverlay) window.setGridOverlay('NONE', [], '');",
                    null
                )
            }
            RadarLayer.CLOUDS -> {
                val satPath = currentFrame?.satellitePath.orEmpty()
                wv.evaluateJavascript(
                    "if (window.setRadarFrame) window.setRadarFrame(${JSONObject.quote(radarHost)}, ${JSONObject.quote(satPath)}, true);",
                    null
                )
                wv.evaluateJavascript(
                    "if (window.setGridOverlay) window.setGridOverlay('NONE', [], '');",
                    null
                )
            }
            RadarLayer.WIND -> {
                wv.evaluateJavascript(
                    "if (window.setRadarFrame) window.setRadarFrame('', '', false);",
                    null
                )
                val gridJson = Json.encodeToString(gridPoints)
                wv.evaluateJavascript(
                    "if (window.setGridOverlay) window.setGridOverlay('WIND', $gridJson, ${JSONObject.quote(userPreferences.speedUnit.name)});",
                    null
                )
            }
            RadarLayer.TEMPERATURE -> {
                wv.evaluateJavascript(
                    "if (window.setRadarFrame) window.setRadarFrame('', '', false);",
                    null
                )
                val gridJson = Json.encodeToString(gridPoints)
                wv.evaluateJavascript(
                    "if (window.setGridOverlay) window.setGridOverlay('TEMPERATURE', $gridJson, ${JSONObject.quote(userPreferences.tempUnit.name)});",
                    null
                )
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(mapBgColor)
            .testTag("radar_screen")
    ) {
        // Real Interactive Weather Radar Map (Leaflet.js + Basemaps + RainViewer Tiles + Open-Meteo Telemetry Grid)
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    @SuppressLint("SetJavaScriptEnabled")
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            super.onPageFinished(view, url)
                            isWebViewReady = true
                        }
                    }
                    loadDataWithBaseURL(
                        "https://atmos.weather",
                        buildRadarHtml(lat, lon, selectedBasemap),
                        "text/html",
                        "UTF-8",
                        null
                    )
                    webViewInstance = this
                }
            },
            update = { webView ->
                webViewInstance = webView
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top Header: Active Location, Layer Pill & Basemap Selector
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = MaterialTheme.shapes.large,
                tonalElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedLocation?.displayName ?: "Radar View",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "${selectedLayer.label} • ${selectedBasemap.displayName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 11.sp
                            )
                            if (isLoadingRadar) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Basemap and Layer Choosers (48dp touch targets)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        // Refresh Radar Button
                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    triggerHaptic()
                                    viewModel.refreshRadar()
                                }
                                .testTag("radar_refresh_btn"),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = CircleShape
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Refresh Radar",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Basemap Selector Button
                        Box {
                            Surface(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        triggerHaptic()
                                        showBasemapMenu = true
                                    }
                                    .testTag("radar_basemap_btn"),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Map,
                                        contentDescription = "Change Basemap",
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showBasemapMenu,
                                onDismissRequest = { showBasemapMenu = false }
                            ) {
                                BasemapType.entries.forEach { basemap ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(basemap.displayName)
                                                if (basemap == selectedBasemap) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            triggerHaptic()
                                            viewModel.selectBasemap(basemap)
                                            showBasemapMenu = false
                                        }
                                    )
                                }
                            }
                        }

                        // Layer Selector Button
                        Box {
                            Surface(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        triggerHaptic()
                                        showLayerMenu = true
                                    }
                                    .testTag("radar_layer_btn"),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = CircleShape
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Layers,
                                        contentDescription = "Select Layer",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = showLayerMenu,
                                onDismissRequest = { showLayerMenu = false }
                            ) {
                                RadarLayer.entries.forEach { layer ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(layer.label)
                                                if (layer == selectedLayer) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = "Selected",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            triggerHaptic()
                                            viewModel.selectLayer(layer)
                                            showLayerMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Real Attribution Pill
            Surface(
                color = Color.Black.copy(alpha = 0.58f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "${selectedBasemap.attribution} • Live feed by RainViewer / Open-Meteo",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 10.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }

            // Retry Banner if RainViewer feed failed
            AnimatedVisibility(visible = radarError != null) {
                radarError?.let { errorMsg ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                triggerHaptic()
                                viewModel.refreshRadar()
                            }
                            .testTag("radar_retry_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WarningAmber,
                                contentDescription = "Radar error",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        // Floating Map Controls (Zoom In, Zoom Out, Recenter — 48dp touch targets)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        triggerHaptic()
                        viewModel.zoomIn()
                        webViewInstance?.evaluateJavascript("if (typeof map !== 'undefined') map.zoomIn();", null)
                    }
                    .testTag("radar_zoom_in"),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = CircleShape,
                tonalElevation = 4.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Zoom In",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        triggerHaptic()
                        viewModel.zoomOut()
                        webViewInstance?.evaluateJavascript("if (typeof map !== 'undefined') map.zoomOut();", null)
                    }
                    .testTag("radar_zoom_out"),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = CircleShape,
                tonalElevation = 4.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Remove,
                        contentDescription = "Zoom Out",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        triggerHaptic()
                        viewModel.resetView()
                        webViewInstance?.evaluateJavascript("if (window.recenterMap) window.recenterMap($lat, $lon);", null)
                    }
                    .testTag("radar_recenter"),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = CircleShape,
                tonalElevation = 4.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.MyLocation,
                        contentDescription = "Recenter",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Bottom Controls Container (Legend + Scrollable Timeline Bar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Dynamic Layer Intensity Legend (reflecting selected units)
            Surface(
                color = Color.Black.copy(alpha = 0.72f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${selectedLayer.label}:",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 10.sp
                    )
                    when (selectedLayer) {
                        RadarLayer.PRECIPITATION -> {
                            LegendColorItem(color = Color(0xFF64DD17), label = "Light")
                            LegendColorItem(color = Color(0xFFFFD600), label = "Mod")
                            LegendColorItem(color = Color(0xFFFF6D00), label = "Heavy")
                            LegendColorItem(color = Color(0xFFD50000), label = "Severe")
                        }
                        RadarLayer.WIND -> {
                            val speedLabels = when (userPreferences.speedUnit) {
                                WindSpeedUnit.MPH -> listOf("<10 mph", "20 mph", "30 mph", ">45 mph")
                                WindSpeedUnit.MS -> listOf("<4 m/s", "8 m/s", "14 m/s", ">20 m/s")
                                WindSpeedUnit.KNOTS -> listOf("<8 kn", "16 kn", "27 kn", ">40 kn")
                                WindSpeedUnit.KMH -> listOf("<15 km/h", "30 km/h", "50 km/h", ">75 km/h")
                            }
                            LegendColorItem(color = Color(0xFF4FC3F7), label = speedLabels[0])
                            LegendColorItem(color = Color(0xFF29B6F6), label = speedLabels[1])
                            LegendColorItem(color = Color(0xFF0288D1), label = speedLabels[2])
                            LegendColorItem(color = Color(0xFFE91E63), label = speedLabels[3])
                        }
                        RadarLayer.CLOUDS -> {
                            LegendColorItem(color = Color(0xFFECEFF1).copy(alpha = 0.45f), label = "Thin")
                            LegendColorItem(color = Color(0xFFCFD8DC), label = "Scattered")
                            LegendColorItem(color = Color(0xFF90A4AE), label = "Dense")
                            LegendColorItem(color = Color(0xFF455A64), label = "Storm Top")
                        }
                        RadarLayer.TEMPERATURE -> {
                            val tempLabels = if (userPreferences.tempUnit == TemperatureUnit.FAHRENHEIT) {
                                listOf("<32°F", "59°F", "82°F", ">100°F")
                            } else {
                                listOf("<0°C", "15°C", "28°C", ">38°C")
                            }
                            LegendColorItem(color = Color(0xFF42A5F5), label = tempLabels[0])
                            LegendColorItem(color = Color(0xFF66BB6A), label = tempLabels[1])
                            LegendColorItem(color = Color(0xFFFFA726), label = tempLabels[2])
                            LegendColorItem(color = Color(0xFFEF5350), label = tempLabels[3])
                        }
                    }
                }
            }

            // Radar Player & Scrollable Timeline Scrubber Bar
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shape = MaterialTheme.shapes.large,
                tonalElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Step Backward
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                triggerHaptic()
                                viewModel.stepBackward()
                            }
                            .testTag("radar_step_back"),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.SkipPrevious,
                                contentDescription = "Step Backward",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Play/Pause Button
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                triggerHaptic()
                                viewModel.togglePlayPause()
                            }
                            .testTag("radar_play_button"),
                        color = MaterialTheme.colorScheme.primary,
                        shape = CircleShape
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    // Step Forward
                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                triggerHaptic()
                                viewModel.stepForward()
                            }
                            .testTag("radar_step_next"),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Step Forward",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Scrollable Timeline Frame Pills (never crushed on narrow screens)
                    LazyRow(
                        state = timelineListState,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("radar_timeline_row"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        itemsIndexed(frames) { index, frame ->
                            val isSelected = index == currentFrameIndex
                            val pillColor = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            }
                            val textColor = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            val displayLabel = userPreferences.timeFormat.formatTimeString(frame.timeLabel)

                            Box(
                                modifier = Modifier
                                    .widthIn(min = 56.dp)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(pillColor)
                                    .clickable {
                                        triggerHaptic()
                                        viewModel.selectFrame(index)
                                    }
                                    .padding(horizontal = 10.dp)
                                    .testTag("radar_frame_pill_$index"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = displayLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textColor,
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendColorItem(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.9f),
            fontSize = 10.sp
        )
    }
}

private fun basemapTileConfig(basemap: BasemapType): Pair<String, String> = when (basemap) {
    BasemapType.OPEN_STREET_MAP ->
        "https://tile.openstreetmap.org/{z}/{x}/{y}.png" to "&copy; OpenStreetMap contributors"
    BasemapType.ESRI_TOPO ->
        "https://basemaps.cartocdn.com/dark_all/{z}/{x}/{y}.png" to "&copy; CartoDB &copy; OpenStreetMap"
    BasemapType.ESRI_IMAGERY ->
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}" to "&copy; Esri &copy; OpenStreetMap"
}

private fun buildRadarHtml(
    lat: Double,
    lon: Double,
    basemap: BasemapType
): String {
    val (tileUrl, tileAttr) = basemapTileConfig(basemap)

    return """
    <!DOCTYPE html>
    <html>
    <head>
      <meta charset="utf-8" />
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
      <link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css" />
      <script src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js"></script>
      <style>
        html, body, #map { margin: 0; padding: 0; width: 100%; height: 100%; background: #121c24; }
        .leaflet-control-attribution { font-size: 8px !important; background: rgba(0,0,0,0.6) !important; color: #ccc !important; }
        .leaflet-control-attribution a { color: #80cbc4 !important; }
        .wind-badge {
          display: flex; flex-direction: column; align-items: center; justify-content: center;
          pointer-events: none;
        }
        .wind-text {
          background: rgba(15, 25, 36, 0.78); color: #fff; font-family: sans-serif;
          font-size: 10px; font-weight: 600; padding: 1px 5px; border-radius: 6px;
          margin-top: 2px; white-space: nowrap;
        }
        .temp-pill {
          background: rgba(15, 25, 36, 0.85); color: #fff; font-family: sans-serif;
          font-size: 11px; font-weight: 700; padding: 3px 7px; border-radius: 10px;
          border: 1.5px solid rgba(255,255,255,0.6); text-align: center; white-space: nowrap;
        }
      </style>
    </head>
    <body>
      <div id="map"></div>
      <script>
        var map = L.map('map', { zoomControl: false, attributionControl: true }).setView([$lat, $lon], 8);
        var baseLayer = L.tileLayer('$tileUrl', {
          maxZoom: 19,
          attribution: '$tileAttr'
        }).addTo(map);

        var locationMarker = L.circleMarker([$lat, $lon], {
          radius: 9,
          fillColor: '#1E88E5',
          color: '#ffffff',
          weight: 3,
          opacity: 1,
          fillOpacity: 0.95
        }).addTo(map);

        var radarLayer = null;
        var gridLayerGroup = L.layerGroup().addTo(map);

        window.setBasemap = function(url, attr) {
          if (baseLayer) { map.removeLayer(baseLayer); }
          baseLayer = L.tileLayer(url, { maxZoom: 19, attribution: attr }).addTo(map);
          baseLayer.bringToBack();
        };

        window.recenterMap = function(newLat, newLon) {
          map.setView([newLat, newLon], 8, { animate: true });
          if (locationMarker) {
            locationMarker.setLatLng([newLat, newLon]);
          }
        };

        window.setRadarFrame = function(host, path, isClouds) {
          if (radarLayer) {
            map.removeLayer(radarLayer);
            radarLayer = null;
          }
          if (!host || !path) return;
          var suffix = isClouds ? '/256/{z}/{x}/{y}/0/0_0.png' : '/256/{z}/{x}/{y}/2/1_1.png';
          radarLayer = L.tileLayer(host + path + suffix, {
            opacity: isClouds ? 0.65 : 0.74,
            zIndex: 10,
            maxNativeZoom: 7,
            maxZoom: 19
          }).addTo(map);
        };

        function formatWind(kmh, unit) {
          if (unit === 'MPH') return Math.round(kmh * 0.621371) + ' mph';
          if (unit === 'MS') return (kmh / 3.6).toFixed(1) + ' m/s';
          if (unit === 'KNOTS') return Math.round(kmh * 0.539957) + ' kn';
          return Math.round(kmh) + ' km/h';
        }

        function windColor(kmh) {
          if (kmh > 75) return '#E91E63';
          if (kmh >= 50) return '#0288D1';
          if (kmh >= 30) return '#29B6F6';
          return '#4FC3F7';
        }

        function formatTemp(c, unit) {
          if (unit === 'FAHRENHEIT') return Math.round((c * 9 / 5) + 32) + '°F';
          return Math.round(c) + '°C';
        }

        function tempColor(c) {
          if (c >= 35) return '#EF5350';
          if (c >= 24) return '#FFA726';
          if (c >= 10) return '#66BB6A';
          return '#42A5F5';
        }

        window.setGridOverlay = function(layerType, points, unitMode) {
          gridLayerGroup.clearLayers();
          if (!points || !Array.isArray(points) || layerType === 'NONE') return;

          points.forEach(function(p) {
            if (layerType === 'WIND') {
              var color = windColor(p.windKmh);
              var label = formatWind(p.windKmh, unitMode);
              var deg = Math.round(p.windDirDeg);
              var html = '<div class="wind-badge">' +
                '<svg width="26" height="26" viewBox="0 0 24 24" style="transform: rotate(' + deg + 'deg);">' +
                '<path d="M12 2L19 21L12 17L5 21L12 2Z" fill="' + color + '" stroke="#ffffff" stroke-width="1.4"/>' +
                '</svg>' +
                '<div class="wind-text">' + label + '</div></div>';
              var icon = L.divIcon({
                className: '',
                html: html,
                iconSize: [54, 42],
                iconAnchor: [27, 21]
              });
              L.marker([p.lat, p.lon], { icon: icon, interactive: false }).addTo(gridLayerGroup);
            } else if (layerType === 'TEMPERATURE') {
              var tColor = tempColor(p.tempC);
              L.circle([p.lat, p.lon], {
                radius: 42000,
                stroke: false,
                fillColor: tColor,
                fillOpacity: 0.34,
                interactive: false
              }).addTo(gridLayerGroup);
              var tIcon = L.divIcon({
                className: '',
                html: '<div class="temp-pill" style="border-color:' + tColor + ';">' + formatTemp(p.tempC, unitMode) + '</div>',
                iconSize: [44, 24],
                iconAnchor: [22, 12]
              });
              L.marker([p.lat, p.lon], { icon: tIcon, interactive: false }).addTo(gridLayerGroup);
            }
          });
        };
      </script>
    </body>
    </html>
    """.trimIndent()
}
