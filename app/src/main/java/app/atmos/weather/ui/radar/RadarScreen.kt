package app.atmos.weather.ui.radar

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.atmos.weather.data.model.TemperatureUnit
import app.atmos.weather.data.model.WeatherCondition
import app.atmos.weather.data.model.WindSpeedUnit
import app.atmos.weather.ui.components.getWeatherIcon

@Composable
fun RadarScreen(
    viewModel: RadarViewModel,
    onNavigateToWeather: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val selectedLocation by viewModel.selectedLocation.collectAsStateWithLifecycle()
    val savedLocations by viewModel.savedLocations.collectAsStateWithLifecycle()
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
    val myDeviceLocation by viewModel.myDeviceLocation.collectAsStateWithLifecycle()
    val isLocatingGps by viewModel.isLocatingGps.collectAsStateWithLifecycle()
    val inspectedPoint by viewModel.inspectedMapPoint.collectAsStateWithLifecycle()
    val cameraTarget by viewModel.cameraTarget.collectAsStateWithLifecycle()
    val radarSearchQuery by viewModel.radarSearchQuery.collectAsStateWithLifecycle()
    val radarSearchResults by viewModel.radarSearchResults.collectAsStateWithLifecycle()
    val isSearchingMap by viewModel.isSearchingMap.collectAsStateWithLifecycle()

    val haptic = LocalHapticFeedback.current
    fun triggerHaptic() {
        if (userPreferences.hapticFeedbackEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    var showBasemapMenu by remember { mutableStateOf(false) }
    var showLocationMenu by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var zoomStepCommand by remember { mutableStateOf<Pair<Int, Long>?>(null) }
    var zoomToken by remember { mutableLongStateOf(0L) }

    val hasLocationPermission: () -> Boolean = {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.locateMyDevice(
                context = context,
                saveAndSelectGpsCity = true,
                recenterMap = true,
                onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
            )
        } else {
            Toast.makeText(context, "Location permission needed to show your live GPS pin", Toast.LENGTH_SHORT).show()
        }
    }

    // Automatically acquire live GPS beacon on Radar entry when permission is granted
    LaunchedEffect(Unit) {
        if (hasLocationPermission()) {
            viewModel.locateMyDevice(
                context = context,
                saveAndSelectGpsCity = selectedLocation?.isCurrentLocation != true && myDeviceLocation == null,
                recenterMap = !viewModel.hasCameraMovedByUser
            )
        }
    }

    val timelineListState = rememberLazyListState()
    LaunchedEffect(currentFrameIndex, frames.size) {
        if (currentFrameIndex in frames.indices) {
            timelineListState.animateScrollToItem(currentFrameIndex)
        }
    }

    val refreshTransition = rememberInfiniteTransition(label = "radar_sync_spin")
    val refreshRotation by refreshTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "refresh_rotation"
    )

    val currentFrame = frames.getOrNull(currentFrameIndex)

    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("radar_screen")
    ) {
        // 1. Native 60fps Jetpack Compose Slippy Map + RainViewer Radar + Live GPS Beacon
        InteractiveRadarMap(
            tileLoader = viewModel.tileLoader,
            basemap = selectedBasemap,
            selectedLayer = selectedLayer,
            radarHost = radarHost,
            radarFrame = currentFrame,
            allRadarFrames = frames,
            gridPoints = gridPoints,
            tempUnit = userPreferences.tempUnit,
            speedUnit = userPreferences.speedUnit,
            myDeviceLocation = myDeviceLocation,
            savedLocations = savedLocations,
            selectedLocationId = selectedLocation?.id,
            inspectedPoint = inspectedPoint,
            initialLat = viewModel.lastCameraLat,
            initialLon = viewModel.lastCameraLon,
            initialZoom = viewModel.lastCameraZoom,
            cameraTarget = cameraTarget,
            zoomStepCommand = zoomStepCommand,
            onCameraChanged = { lat, lon, zoom ->
                viewModel.updateCameraPosition(lat, lon, zoom, byUser = true)
            },
            onMapTapped = { lat, lon ->
                triggerHaptic()
                showSearchBar = false
                viewModel.inspectMapCoordinate(context, lat, lon)
            },
            onCityPinTapped = { loc ->
                triggerHaptic()
                showSearchBar = false
                viewModel.selectSavedLocationById(loc.id)
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Top Translucent HUD: Location Dropdown + Inline Map Search + Basemap + Layer Chips
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(24.dp)
                    ),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Location / GPS Switcher
                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { showLocationMenu = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("radar_location_selector"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .background(
                                        if (myDeviceLocation != null) Color(0xFF1E88E5).copy(alpha = 0.14f)
                                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (myDeviceLocation != null) Icons.Default.MyLocation else Icons.Default.LocationOn,
                                    contentDescription = "Map location",
                                    tint = if (myDeviceLocation != null) Color(0xFF1E88E5) else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                val titleText = when {
                                    myDeviceLocation != null && selectedLocation?.isCurrentLocation == true ->
                                        "You • ${myDeviceLocation!!.label}"
                                    else ->
                                        selectedLocation?.name ?: myDeviceLocation?.label ?: "Weather Map"
                                }
                                Text(
                                    text = titleText,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${selectedBasemap.displayName} • Tap map to inspect",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Switch map city",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showLocationMenu,
                            onDismissRequest = { showLocationMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.MyLocation,
                                            contentDescription = null,
                                            tint = Color(0xFF1E88E5),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = myDeviceLocation?.let { "My GPS (${it.label})" } ?: "Find My GPS Location",
                                            color = Color(0xFF1E88E5),
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                },
                                onClick = {
                                    showLocationMenu = false
                                    triggerHaptic()
                                    if (hasLocationPermission()) {
                                        viewModel.locateMyDevice(
                                            context = context,
                                            saveAndSelectGpsCity = true,
                                            recenterMap = true,
                                            onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                                        )
                                    } else {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    }
                                }
                            )

                            savedLocations.forEach { loc ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(loc.displayName)
                                            if (loc.id == selectedLocation?.id) {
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
                                        showLocationMenu = false
                                        triggerHaptic()
                                        viewModel.selectSavedLocationById(loc.id)
                                    }
                                )
                            }
                        }
                    }

                    // Action Pills: Map Search, Basemap Style, Live Refresh
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                triggerHaptic()
                                showSearchBar = !showSearchBar
                                if (!showSearchBar) viewModel.clearRadarSearch()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("radar_search_btn")
                        ) {
                            Icon(
                                imageVector = if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = "Search place on map",
                                tint = if (showSearchBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Box {
                            IconButton(
                                onClick = {
                                    triggerHaptic()
                                    showBasemapMenu = true
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("radar_basemap_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Map,
                                    contentDescription = "Map style",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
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

                        IconButton(
                            onClick = {
                                triggerHaptic()
                                viewModel.refreshRadar()
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("radar_refresh_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh radar",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(20.dp)
                                    .rotate(if (isLoadingRadar) refreshRotation else 0f)
                            )
                        }
                    }
                }
            }

            // Expandable Inline Map Place Search
            AnimatedVisibility(
                visible = showSearchBar,
                enter = expandVertically(spring()) + fadeIn(),
                exit = shrinkVertically(spring()) + fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(20.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        OutlinedTextField(
                            value = radarSearchQuery,
                            onValueChange = { viewModel.onRadarSearchQueryChange(it) },
                            placeholder = { Text("Jump map to any city or town…", fontSize = 13.sp) },
                            singleLine = true,
                            leadingIcon = {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            trailingIcon = {
                                if (isSearchingMap) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else if (radarSearchQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.clearRadarSearch() }) {
                                        Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                    }
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("radar_search_input")
                        )

                        if (radarSearchResults.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            radarSearchResults.take(5).forEach { result ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            triggerHaptic()
                                            showSearchBar = false
                                            viewModel.selectSearchResult(context, result)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp)
                                        .testTag("radar_search_result_${result.name}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LocationOn,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = result.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // One-Tap Quick Weather Layer Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("radar_layer_btn"),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RadarLayer.entries.forEach { layer ->
                    val isSelected = layer == selectedLayer
                    val chipBg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        animationSpec = tween(200),
                        label = "layer_chip_bg_${layer.name}"
                    )
                    val chipFg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurface,
                        animationSpec = tween(200),
                        label = "layer_chip_fg_${layer.name}"
                    )

                    Surface(
                        color = chipBg,
                        shape = RoundedCornerShape(18.dp),
                        shadowElevation = if (isSelected) 4.dp else 2.dp,
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .border(
                                width = 1.dp,
                                color = if (isSelected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .clickable {
                                triggerHaptic()
                                viewModel.selectLayer(layer)
                            }
                            .testTag("radar_layer_chip_${layer.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = layerIcon(layer),
                                contentDescription = null,
                                tint = chipFg,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = layerShortName(layer),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = chipFg
                            )
                        }
                    }
                }
            }

            // Retry Banner if RainViewer feed is offline
            AnimatedVisibility(visible = radarError != null) {
                radarError?.let { errorMsg ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.95f),
                        shape = RoundedCornerShape(14.dp),
                        shadowElevation = 4.dp,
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

        // 3. Right Floating Glassmorphic Controls: Grouped Zoom Capsule + My GPS Beacon
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp,
                modifier = Modifier.border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    RoundedCornerShape(24.dp)
                )
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                            .clickable {
                                triggerHaptic()
                                viewModel.zoomIn()
                                zoomToken++
                                zoomStepCommand = 1 to zoomToken
                            }
                            .testTag("radar_zoom_in"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Zoom In",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.width(28.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    )

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                            .clickable {
                                triggerHaptic()
                                viewModel.zoomOut()
                                zoomToken++
                                zoomStepCommand = -1 to zoomToken
                            }
                            .testTag("radar_zoom_out"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Remove,
                            contentDescription = "Zoom Out",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            val gpsBtnColor by animateColorAsState(
                targetValue = if (myDeviceLocation != null) Color(0xFF1E88E5)
                else MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                animationSpec = tween(250),
                label = "gps_fab_color"
            )
            Surface(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        triggerHaptic()
                        viewModel.resetView()
                        if (hasLocationPermission()) {
                            myDeviceLocation?.let { gps ->
                                viewModel.flyToCoordinate(gps.latitude, gps.longitude, 11.0f)
                            }
                            viewModel.locateMyDevice(
                                context = context,
                                saveAndSelectGpsCity = true,
                                recenterMap = true,
                                onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                            )
                        } else {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    }
                    .testTag("radar_recenter"),
                color = gpsBtnColor,
                shape = CircleShape,
                shadowElevation = 6.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isLocatingGps) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = if (myDeviceLocation != null) Color.White else MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = "My GPS Location",
                            tint = if (myDeviceLocation != null) Color.White else MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 4. Bottom Translucent Deck: Spot Weather Inspector + Legend Gradient + Timeline Scrubber
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(
                visible = inspectedPoint != null,
                enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
            ) {
                inspectedPoint?.let { point ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        shape = RoundedCornerShape(22.dp),
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                RoundedCornerShape(22.dp)
                            )
                            .testTag("radar_inspected_point_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val cond = WeatherCondition.fromWmoCode(point.weatherCode)
                                Icon(
                                    imageVector = getWeatherIcon(
                                        group = cond.group,
                                        isDay = true,
                                        iconStyle = userPreferences.iconStyle
                                    ),
                                    contentDescription = cond.title,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = point.location.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (point.isLoading) {
                                        Text(
                                            text = "Checking live weather at %.3f, %.3f…".format(
                                                point.location.latitude,
                                                point.location.longitude
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        val tempText = point.tempCelsius?.let {
                                            userPreferences.tempUnit.formatWithUnit(it)
                                        } ?: "--"
                                        val windText = point.windKmh?.let {
                                            userPreferences.speedUnit.format(it)
                                        } ?: "--"
                                        Text(
                                            text = "$tempText • ${cond.title} • Wind $windText",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Button(
                                    onClick = {
                                        triggerHaptic()
                                        viewModel.saveAndSelectLocation(point.location)
                                        viewModel.clearInspectedPoint()
                                        onNavigateToWeather()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("radar_inspect_open_forecast")
                                ) {
                                    Text("Forecast", fontSize = 12.sp)
                                }

                                IconButton(
                                    onClick = {
                                        triggerHaptic()
                                        viewModel.clearInspectedPoint()
                                    },
                                    modifier = Modifier.testTag("radar_inspect_close")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss pinned point",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Unified Translucent Bottom Dock (Legend Ramp + Timeline Player)
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                        RoundedCornerShape(24.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Animated Layer Scale Legend
                    AnimatedContent(
                        targetState = selectedLayer,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(180)) },
                        label = "legend_scale"
                    ) { layer ->
                        val (colors, minLabel, maxLabel) = legendConfig(
                            layer = layer,
                            tempUnit = userPreferences.tempUnit,
                            speedUnit = userPreferences.speedUnit
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = layer.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                            Text(
                                text = minLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Brush.horizontalGradient(colors))
                            )
                            Text(
                                text = maxLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }
                    }

                    // Player Controls + Smooth Timeline Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(42.dp)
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
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .size(46.dp)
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

                        Surface(
                            modifier = Modifier
                                .size(42.dp)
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
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        LazyRow(
                            state = timelineListState,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("radar_timeline_row"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            itemsIndexed(frames) { index, frame ->
                                val isSelected = index == currentFrameIndex
                                val pillColor by animateColorAsState(
                                    targetValue = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    animationSpec = tween(180),
                                    label = "pill_bg_$index"
                                )
                                val textColor by animateColorAsState(
                                    targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    animationSpec = tween(180),
                                    label = "pill_fg_$index"
                                )
                                val displayLabel = userPreferences.timeFormat.formatTimeString(frame.timeLabel)

                                Row(
                                    modifier = Modifier
                                        .widthIn(min = 52.dp)
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(pillColor)
                                        .clickable {
                                            triggerHaptic()
                                            viewModel.selectFrame(index)
                                        }
                                        .padding(horizontal = 10.dp)
                                        .testTag("radar_frame_pill_$index"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (frame.timeLabel == "Now") {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(
                                                    if (isSelected) Color(0xFFA5D6A7) else Color(0xFF4CAF50),
                                                    CircleShape
                                                )
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    Text(
                                        text = displayLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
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
}

private fun layerIcon(layer: RadarLayer): ImageVector = when (layer) {
    RadarLayer.PRECIPITATION -> Icons.Rounded.WaterDrop
    RadarLayer.WIND -> Icons.Rounded.Air
    RadarLayer.CLOUDS -> Icons.Rounded.Cloud
    RadarLayer.TEMPERATURE -> Icons.Rounded.Thermostat
}

private fun layerShortName(layer: RadarLayer): String = when (layer) {
    RadarLayer.PRECIPITATION -> "Radar"
    RadarLayer.WIND -> "Wind"
    RadarLayer.CLOUDS -> "Clouds"
    RadarLayer.TEMPERATURE -> "Temp"
}

private fun legendConfig(
    layer: RadarLayer,
    tempUnit: TemperatureUnit,
    speedUnit: WindSpeedUnit
): Triple<List<Color>, String, String> = when (layer) {
    RadarLayer.PRECIPITATION -> Triple(
        listOf(Color(0xFF64DD17), Color(0xFFFFD600), Color(0xFFFF6D00), Color(0xFFD50000)),
        "Light",
        "Severe"
    )
    RadarLayer.WIND -> {
        val (minW, maxW) = when (speedUnit) {
            WindSpeedUnit.MPH -> "<10" to ">45 mph"
            WindSpeedUnit.MS -> "<4" to ">20 m/s"
            WindSpeedUnit.KNOTS -> "<8" to ">40 kn"
            WindSpeedUnit.KMH -> "<15" to ">75 km/h"
        }
        Triple(
            listOf(Color(0xFF4FC3F7), Color(0xFF29B6F6), Color(0xFF0288D1), Color(0xFFE91E63)),
            minW,
            maxW
        )
    }
    RadarLayer.CLOUDS -> Triple(
        listOf(Color(0xFFECEFF1).copy(alpha = 0.55f), Color(0xFFCFD8DC), Color(0xFF90A4AE), Color(0xFF455A64)),
        "Thin",
        "Dense"
    )
    RadarLayer.TEMPERATURE -> {
        val (minT, maxT) = if (tempUnit == TemperatureUnit.FAHRENHEIT) {
            "<32°F" to ">100°F"
        } else {
            "<0°C" to ">38°C"
        }
        Triple(
            listOf(Color(0xFF42A5F5), Color(0xFF66BB6A), Color(0xFFFFA726), Color(0xFFEF5350)),
            minT,
            maxT
        )
    }
}
