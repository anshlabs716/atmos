package app.atmos.weather.ui.onboarding

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.atmos.weather.data.model.TemperatureUnit
import app.atmos.weather.data.model.UserPreferences
import app.atmos.weather.data.model.WindSpeedUnit

private enum class PermissionFlowStep {
    NONE,
    FOREGROUND_LOCATION,
    BACKGROUND_LOCATION,
    NOTIFICATIONS,
    BATTERY
}

@Composable
fun FirstBootPermissionsScreen(
    preferences: UserPreferences,
    onSetTempUnit: (TemperatureUnit) -> Unit,
    @Suppress("UNUSED_PARAMETER") onSetSpeedUnit: (WindSpeedUnit) -> Unit,
    onLocationGranted: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var permTick by remember { mutableIntStateOf(0) }
    var activeFlowStep by remember { mutableStateOf(PermissionFlowStep.NONE) }
    var pendingSettingsReturnStep by remember { mutableStateOf(PermissionFlowStep.NONE) }
    var chainBgAfterForeground by remember { mutableStateOf(false) }
    var fgLaunchTimestampMs by remember { mutableLongStateOf(0L) }
    var bgLaunchTimestampMs by remember { mutableLongStateOf(0L) }
    var notifLaunchTimestampMs by remember { mutableLongStateOf(0L) }

    val hasLocation = remember(permTick) { checkLocationGranted(context) }
    val hasBackgroundLocation = remember(permTick) { checkBackgroundLocationGranted(context) }
    val hasNotifications = remember(permTick) { checkNotificationsGranted(context) }
    val isBatteryExempt = remember(permTick) { checkBatteryExempt(context) }

    // Late-bound callbacks so launchers can cleanly advance the multi-permission sequence
    val proceedFromBackground = remember { mutableStateOf<() -> Unit>({}) }
    val proceedFromNotifications = remember { mutableStateOf<() -> Unit>({}) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permTick++
        val elapsedMs = System.currentTimeMillis() - notifLaunchTimestampMs
        if (!granted && elapsedMs < 350L) {
            pendingSettingsReturnStep = activeFlowStep
            openAppNotificationSettings(context)
            return@rememberLauncherForActivityResult
        }
        if (activeFlowStep == PermissionFlowStep.NOTIFICATIONS) {
            proceedFromNotifications.value()
        }
    }

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permTick++
        val elapsedMs = System.currentTimeMillis() - bgLaunchTimestampMs
        if (!granted && elapsedMs < 400L) {
            // System dialog suppressed or Android requires App Info -> Location -> Allow all the time
            pendingSettingsReturnStep = if (activeFlowStep == PermissionFlowStep.NONE) {
                PermissionFlowStep.BACKGROUND_LOCATION
            } else {
                activeFlowStep
            }
            openAppPermissionSettings(context, "Tap Permissions → Location → Allow all the time")
            return@rememberLauncherForActivityResult
        }
        if (activeFlowStep == PermissionFlowStep.BACKGROUND_LOCATION) {
            proceedFromBackground.value()
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        permTick++
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val elapsedMs = System.currentTimeMillis() - fgLaunchTimestampMs
        if (granted) {
            onLocationGranted()
        } else if (elapsedMs < 350L) {
            pendingSettingsReturnStep = activeFlowStep
            openAppPermissionSettings(context, "Allow Location access in App Settings")
            return@rememberLauncherForActivityResult
        }

        if (activeFlowStep == PermissionFlowStep.FOREGROUND_LOCATION) {
            if (granted && !checkBackgroundLocationGranted(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                activeFlowStep = PermissionFlowStep.BACKGROUND_LOCATION
                bgLaunchTimestampMs = System.currentTimeMillis()
                backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            } else {
                proceedFromBackground.value()
            }
        } else if (chainBgAfterForeground) {
            chainBgAfterForeground = false
            if (granted && !checkBackgroundLocationGranted(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                bgLaunchTimestampMs = System.currentTimeMillis()
                backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
        }
    }

    proceedFromBackground.value = {
        if (!checkNotificationsGranted(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activeFlowStep = PermissionFlowStep.NOTIFICATIONS
            notifLaunchTimestampMs = System.currentTimeMillis()
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (!checkBatteryExempt(context)) {
            activeFlowStep = PermissionFlowStep.BATTERY
            if (!openBatteryExemption(context)) {
                activeFlowStep = PermissionFlowStep.NONE
            }
        } else {
            activeFlowStep = PermissionFlowStep.NONE
            if (checkAllRequiredGranted(context)) {
                onComplete()
            }
        }
    }

    proceedFromNotifications.value = {
        if (!checkBatteryExempt(context)) {
            activeFlowStep = PermissionFlowStep.BATTERY
            if (!openBatteryExemption(context)) {
                activeFlowStep = PermissionFlowStep.NONE
            }
        } else {
            activeFlowStep = PermissionFlowStep.NONE
            if (checkAllRequiredGranted(context)) {
                onComplete()
            }
        }
    }

    // Refresh permission and battery status immediately when returning from system settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permTick++
                if (checkLocationGranted(context)) {
                    onLocationGranted()
                }
                val returnedFrom = pendingSettingsReturnStep
                if (returnedFrom != PermissionFlowStep.NONE) {
                    pendingSettingsReturnStep = PermissionFlowStep.NONE
                    when (activeFlowStep) {
                        PermissionFlowStep.FOREGROUND_LOCATION -> {
                            if (checkLocationGranted(context) &&
                                !checkBackgroundLocationGranted(context) &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                            ) {
                                activeFlowStep = PermissionFlowStep.BACKGROUND_LOCATION
                                bgLaunchTimestampMs = System.currentTimeMillis()
                                backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                            } else {
                                proceedFromBackground.value()
                            }
                        }
                        PermissionFlowStep.BACKGROUND_LOCATION -> proceedFromBackground.value()
                        PermissionFlowStep.NOTIFICATIONS -> proceedFromNotifications.value()
                        else -> Unit
                    }
                } else if (activeFlowStep == PermissionFlowStep.BATTERY) {
                    activeFlowStep = PermissionFlowStep.NONE
                    if (checkAllRequiredGranted(context)) {
                        onComplete()
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun startFullPermissionFlow() {
        when {
            !checkLocationGranted(context) -> {
                activeFlowStep = PermissionFlowStep.FOREGROUND_LOCATION
                fgLaunchTimestampMs = System.currentTimeMillis()
                locationLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
            !checkBackgroundLocationGranted(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                activeFlowStep = PermissionFlowStep.BACKGROUND_LOCATION
                bgLaunchTimestampMs = System.currentTimeMillis()
                backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
            !checkNotificationsGranted(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                activeFlowStep = PermissionFlowStep.NOTIFICATIONS
                notifLaunchTimestampMs = System.currentTimeMillis()
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            !checkBatteryExempt(context) -> {
                activeFlowStep = PermissionFlowStep.BATTERY
                if (!openBatteryExemption(context)) {
                    activeFlowStep = PermissionFlowStep.NONE
                }
            }
            else -> {
                onLocationGranted()
                onComplete()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .testTag("first_boot_permissions_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Before we start",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Review permissions for local weather, alerts, widgets, and Android Auto.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SimplePermissionRow(
                        title = "Location",
                        subtitle = "Precise local forecast, radar & Android Auto",
                        icon = Icons.Outlined.LocationOn,
                        isGranted = hasLocation,
                        testTag = "onboarding_allow_location_btn",
                        onClick = {
                            activeFlowStep = PermissionFlowStep.NONE
                            chainBgAfterForeground = false
                            fgLaunchTimestampMs = System.currentTimeMillis()
                            locationLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    )

                    SimplePermissionRow(
                        title = "Background Location",
                        subtitle = "Updates while traveling, driving & widgets",
                        icon = Icons.Outlined.MyLocation,
                        isGranted = hasBackgroundLocation,
                        testTag = "onboarding_allow_bg_location_btn",
                        onClick = {
                            activeFlowStep = PermissionFlowStep.NONE
                            if (!checkLocationGranted(context)) {
                                chainBgAfterForeground = true
                                fgLaunchTimestampMs = System.currentTimeMillis()
                                locationLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                bgLaunchTimestampMs = System.currentTimeMillis()
                                backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                            }
                        }
                    )

                    SimplePermissionRow(
                        title = "Notifications",
                        subtitle = "Rain warnings, severe alerts & car sync",
                        icon = Icons.Outlined.Notifications,
                        isGranted = hasNotifications,
                        testTag = "onboarding_allow_notifications_btn",
                        onClick = {
                            activeFlowStep = PermissionFlowStep.NONE
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLaunchTimestampMs = System.currentTimeMillis()
                                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    )

                    SimplePermissionRow(
                        title = "Unrestricted Battery",
                        subtitle = "Reliable boot sync & live widget updates",
                        icon = Icons.Outlined.BatteryChargingFull,
                        isGranted = isBatteryExempt,
                        testTag = "onboarding_allow_battery_btn",
                        onClick = {
                            activeFlowStep = PermissionFlowStep.NONE
                            openBatteryExemption(context)
                        }
                    )
                }

                Text(
                    text = "Network weather, boot sync, and Android Auto projection are enabled automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = preferences.tempUnit == TemperatureUnit.CELSIUS,
                        onClick = { onSetTempUnit(TemperatureUnit.CELSIUS) },
                        label = { Text("Celsius (°C)") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("onboarding_unit_c")
                    )
                    FilterChip(
                        selected = preferences.tempUnit == TemperatureUnit.FAHRENHEIT,
                        onClick = { onSetTempUnit(TemperatureUnit.FAHRENHEIT) },
                        label = { Text("Fahrenheit (°F)") },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("onboarding_unit_f")
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val allGranted = hasLocation && hasBackgroundLocation && hasNotifications && isBatteryExempt
                Button(
                    onClick = { startFullPermissionFlow() },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("onboarding_get_started_btn")
                ) {
                    Text(
                        text = if (allGranted) "Continue" else "Allow & Continue",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(
                    onClick = {
                        activeFlowStep = PermissionFlowStep.NONE
                        pendingSettingsReturnStep = PermissionFlowStep.NONE
                        onComplete()
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("onboarding_skip_btn")
                ) {
                    Text(
                        text = if (allGranted) "Done" else "Skip for now",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun checkLocationGranted(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
}

private fun checkBackgroundLocationGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    } else checkLocationGranted(context)
}

private fun checkNotificationsGranted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true
}

private fun checkBatteryExempt(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    return pm?.isIgnoringBatteryOptimizations(context.packageName) == true
}

private fun checkAllRequiredGranted(context: Context): Boolean {
    return checkLocationGranted(context) &&
        checkBackgroundLocationGranted(context) &&
        checkNotificationsGranted(context) &&
        checkBatteryExempt(context)
}

private fun openAppPermissionSettings(context: Context, toastHint: String? = null) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
        context.startActivity(intent)
        if (!toastHint.isNullOrBlank()) {
            Toast.makeText(context, toastHint, Toast.LENGTH_LONG).show()
        }
    } catch (_: Exception) {
        Toast.makeText(context, "Unable to open App Settings", Toast.LENGTH_SHORT).show()
    }
}

private fun openAppNotificationSettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        context.startActivity(intent)
        Toast.makeText(context, "Enable Notifications for Atmos", Toast.LENGTH_LONG).show()
    } catch (_: Exception) {
        openAppPermissionSettings(context, "Enable Notifications for Atmos")
    }
}

@SuppressLint("BatteryLife")
private fun openBatteryExemption(context: Context): Boolean {
    return try {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        try {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            true
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open battery settings", Toast.LENGTH_SHORT).show()
            false
        }
    }
}

@Composable
private fun SimplePermissionRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isGranted: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = !isGranted, onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        if (isGranted) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        else MaterialTheme.colorScheme.surface,
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isGranted) Icons.Outlined.CheckCircle else icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                color = if (isGranted) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = if (isGranted) "Allowed" else "Allow",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    color = if (isGranted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
