package app.atmos.weather.workers

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.atmos.weather.AtmosApplication
import app.atmos.weather.MainActivity
import app.atmos.weather.R
import app.atmos.weather.data.model.BackgroundRefreshInterval
import app.atmos.weather.widgets.AtmosWidgetUpdater
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class WeatherSyncWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val WORK_NAME = "atmos_periodic_weather_sync"
        const val CHANNEL_ALERTS = "atmos_weather_alerts"
        const val CHANNEL_SUMMARY = "atmos_daily_summary"

        fun schedule(context: Context, interval: BackgroundRefreshInterval) {
            val workManager = WorkManager.getInstance(context)
            if (interval == BackgroundRefreshInterval.OFF) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            // WorkManager minimum periodic interval is 15 minutes
            val minutes = interval.intervalMinutes.coerceAtLeast(15)

            val request = PeriodicWorkRequestBuilder<WeatherSyncWorker>(
                minutes, TimeUnit.MINUTES
            )
                .setConstraints(constraints)
                .build()

            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return

                val alertChannel = NotificationChannel(
                    CHANNEL_ALERTS,
                    "Severe Weather & Rain Alerts",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Critical alerts for severe storms, incoming rain, extreme heat, and high winds"
                    enableVibration(true)
                }

                val summaryChannel = NotificationChannel(
                    CHANNEL_SUMMARY,
                    "Daily Weather Summary",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Daily forecast condition updates"
                }

                manager.createNotificationChannel(alertChannel)
                manager.createNotificationChannel(summaryChannel)
            }
        }

        fun hasNotificationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else true
        }

        fun postNotification(
            context: Context,
            channelId: String,
            title: String,
            message: String,
            notificationId: Int,
            priority: Int = NotificationCompat.PRIORITY_HIGH
        ): Boolean {
            if (!hasNotificationPermission(context)) return false
            ensureChannels(context)

            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.atmos_app_icon)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(priority)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            return try {
                NotificationManagerCompat.from(context).notify(notificationId, notification)
                true
            } catch (_: SecurityException) {
                false
            }
        }

        fun sendTestNotification(context: Context): Boolean {
            return postNotification(
                context = context,
                channelId = CHANNEL_ALERTS,
                title = "Atmos Weather Alerts Active",
                message = "Background sync, rain warnings, and severe weather notifications are working properly.",
                notificationId = 9001,
                priority = NotificationCompat.PRIORITY_HIGH
            )
        }
    }

    override suspend fun doWork(): Result {
        val app = context.applicationContext as? AtmosApplication ?: return Result.failure()
        val repo = app.weatherRepository
        val prefs = repo.userPreferencesFlow.first()

        try {
            val location = repo.getSelectedLocation()
            val weatherResult = repo.fetchWeather(location, forceRefresh = true)

            if (weatherResult.isSuccess) {
                val overview = weatherResult.getOrThrow()
                AtmosWidgetUpdater.updateAllWidgets(context, overview, prefs)
                ensureChannels(context)

                if (hasNotificationPermission(context)) {
                    // 1. Severe Weather Alerts
                    if (prefs.weatherAlertNotifications && overview.alerts.isNotEmpty()) {
                        overview.alerts.forEach { alert ->
                            postNotification(
                                context = context,
                                channelId = CHANNEL_ALERTS,
                                title = alert.title,
                                message = alert.description,
                                notificationId = alert.id.hashCode(),
                                priority = NotificationCompat.PRIORITY_HIGH
                            )
                        }
                    }

                    // 2. Upcoming Rain Probability Notification (configurable threshold in next 3 hours)
                    if (prefs.rainNotifications) {
                        val upcomingRain = overview.hourly.take(3).maxByOrNull { it.precipitationProbability }
                        if (upcomingRain != null && upcomingRain.precipitationProbability >= prefs.rainAlertThresholdPercent) {
                            val timeLabel = prefs.timeFormat.formatTimeString(upcomingRain.hourText)
                            postNotification(
                                context = context,
                                channelId = CHANNEL_ALERTS,
                                title = "Rain Likely in ${location.name}",
                                message = "${upcomingRain.precipitationProbability}% chance of rain around $timeLabel (${upcomingRain.condition.title}).",
                                notificationId = 2001,
                                priority = NotificationCompat.PRIORITY_DEFAULT
                            )
                        }
                    }

                    // 3. Daily Forecast Summary Notification
                    if (prefs.dailySummaryNotification) {
                        val today = overview.daily.firstOrNull()
                        val tempNow = prefs.tempUnit.formatWithUnit(overview.current.temperature)
                        val hiLo = if (today != null) {
                            " • High ${prefs.tempUnit.format(today.tempMax)} / Low ${prefs.tempUnit.format(today.tempMin)}"
                        } else ""
                        postNotification(
                            context = context,
                            channelId = CHANNEL_SUMMARY,
                            title = "${location.name}: $tempNow • ${overview.current.condition.title}",
                            message = "${overview.daySummary}$hiLo",
                            notificationId = 3001,
                            priority = NotificationCompat.PRIORITY_LOW
                        )
                    }
                }
                return Result.success()
            }
            return Result.retry()
        } catch (_: Exception) {
            return Result.retry()
        }
    }
}
