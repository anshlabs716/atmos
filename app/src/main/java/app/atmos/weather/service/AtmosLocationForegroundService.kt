package app.atmos.weather.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.atmos.weather.AtmosApplication
import app.atmos.weather.MainActivity
import app.atmos.weather.R
import app.atmos.weather.data.location.LocationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AtmosLocationForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var syncJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        if (!hasLocationPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        ensureChannel()
        val notification = buildNotification()
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } catch (_: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }

        startPeriodicSyncLoop()
        return START_STICKY
    }

    private fun startPeriodicSyncLoop() {
        syncJob?.cancel()
        syncJob = serviceScope.launch {
            while (isActive) {
                if (!hasLocationPermission(this@AtmosLocationForegroundService)) {
                    stopSelfCleanly()
                    break
                }
                syncOnceWithWakeLock()
                delay(SYNC_INTERVAL_MS)
            }
        }
    }

    private suspend fun syncOnceWithWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "Atmos:CarLocationSync"
        )
        try {
            wakeLock?.acquire(15_000L)
            val app = applicationContext as? AtmosApplication ?: return
            val repo = app.weatherRepository
            val fix = LocationHelper.acquireBestDeviceLocation(this)
            if (fix != null) {
                val resolved = LocationHelper.reverseGeocode(
                    context = this,
                    latitude = fix.latitude,
                    longitude = fix.longitude
                )
                repo.addLocation(resolved)
                repo.fetchWeather(resolved, forceRefresh = true)
            } else {
                val selected = repo.getSelectedLocation()
                repo.fetchWeather(selected, forceRefresh = false)
            }
        } catch (_: Exception) {
        } finally {
            if (wakeLock?.isHeld == true) {
                runCatching { wakeLock.release() }
            }
        }
    }

    private fun stopSelfCleanly() {
        syncJob?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.auto_service_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.auto_service_notification_text)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification() = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(R.drawable.atmos_app_icon)
        .setContentTitle(getString(R.string.auto_service_notification_title))
        .setContentText(getString(R.string.auto_service_notification_text))
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        )
        .build()

    override fun onDestroy() {
        syncJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "atmos_auto_location_channel"
        private const val NOTIFICATION_ID = 4401
        private const val SYNC_INTERVAL_MS = 10 * 60 * 1000L
        const val ACTION_START = "app.atmos.weather.ACTION_START_CAR_LOCATION"
        const val ACTION_STOP = "app.atmos.weather.ACTION_STOP_CAR_LOCATION"

        fun hasLocationPermission(context: Context): Boolean {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        }

        fun startIfPermitted(context: Context) {
            if (!hasLocationPermission(context)) return
            val intent = Intent(context, AtmosLocationForegroundService::class.java).apply {
                action = ACTION_START
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // Safe no-op if OS background FGS restrictions prevent launch
            }
        }

        fun stop(context: Context) {
            try {
                val intent = Intent(context, AtmosLocationForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                context.stopService(intent)
            } catch (_: Exception) {
            }
        }
    }
}
