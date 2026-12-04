package app.atmos.weather.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.atmos.weather.AtmosApplication
import app.atmos.weather.MainActivity
import app.atmos.weather.R
import app.atmos.weather.data.model.UserPreferences
import app.atmos.weather.data.model.WeatherConditionGroup
import app.atmos.weather.data.model.WeatherOverview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

const val ACTION_WIDGET_REFRESH = "app.atmos.weather.ACTION_WIDGET_REFRESH"

class AtmosCompactWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        AtmosWidgetUpdater.refreshAndPushAsync(context) {
            pending.finish()
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_REFRESH) {
            val pending = goAsync()
            AtmosWidgetUpdater.forceSyncAndPushAsync(context) {
                pending.finish()
            }
        }
    }
}

class AtmosForecastWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        AtmosWidgetUpdater.refreshAndPushAsync(context) {
            pending.finish()
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_REFRESH) {
            val pending = goAsync()
            AtmosWidgetUpdater.forceSyncAndPushAsync(context) {
                pending.finish()
            }
        }
    }
}

object AtmosWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshAndPushAsync(context: Context, onComplete: (() -> Unit)? = null) {
        scope.launch {
            try {
                val app = context.applicationContext as? AtmosApplication
                if (app != null) {
                    val repo = app.weatherRepository
                    val prefs = repo.userPreferencesFlow.first()
                    val selectedLoc = repo.getSelectedLocation()
                    val overview = repo.getCachedWeatherOrNull(selectedLoc)
                        ?: repo.fetchWeather(selectedLoc, forceRefresh = false).getOrNull()
                        ?: repo.getMostRecentCachedWeather()
                    pushWidgets(context, overview, prefs)
                }
            } finally {
                onComplete?.invoke()
            }
        }
    }

    fun forceSyncAndPushAsync(context: Context, onComplete: (() -> Unit)? = null) {
        scope.launch {
            try {
                val app = context.applicationContext as? AtmosApplication
                if (app != null) {
                    val repo = app.weatherRepository
                    val prefs = repo.userPreferencesFlow.first()
                    val selectedLoc = repo.getSelectedLocation()
                    val overview = repo.fetchWeather(selectedLoc, forceRefresh = true).getOrNull()
                        ?: repo.getCachedWeatherOrNull(selectedLoc)
                        ?: repo.getMostRecentCachedWeather()
                    pushWidgets(context, overview, prefs)
                }
            } finally {
                onComplete?.invoke()
            }
        }
    }

    fun updateAllWidgets(context: Context, overview: WeatherOverview, prefs: UserPreferences) {
        pushWidgets(context, overview, prefs)
    }

    private fun pushWidgets(
        context: Context,
        overview: WeatherOverview?,
        prefs: UserPreferences
    ) {
        val manager = AppWidgetManager.getInstance(context)

        val compactComponent = ComponentName(context, AtmosCompactWidgetProvider::class.java)
        val compactIds = manager.getAppWidgetIds(compactComponent)
        if (compactIds.isNotEmpty()) {
            val views = buildCompactRemoteViews(context, overview, prefs)
            compactIds.forEach { manager.updateAppWidget(it, views) }
        }

        val forecastComponent = ComponentName(context, AtmosForecastWidgetProvider::class.java)
        val forecastIds = manager.getAppWidgetIds(forecastComponent)
        if (forecastIds.isNotEmpty()) {
            val views = buildForecastRemoteViews(context, overview, prefs)
            forecastIds.forEach { manager.updateAppWidget(it, views) }
        }
    }

    private fun openAppPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun refreshPendingIntent(context: Context, targetClass: Class<*>, requestCode: Int): PendingIntent {
        val intent = Intent(context, targetClass).apply {
            action = ACTION_WIDGET_REFRESH
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun buildCompactRemoteViews(
        context: Context,
        overview: WeatherOverview?,
        prefs: UserPreferences
    ): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_compact)
        rv.setOnClickPendingIntent(R.id.widget_compact_root, openAppPendingIntent(context, 101))
        rv.setOnClickPendingIntent(
            R.id.widget_refresh_btn,
            refreshPendingIntent(context, AtmosCompactWidgetProvider::class.java, 201)
        )

        if (overview == null) {
            rv.setInt(R.id.widget_compact_root, "setBackgroundResource", R.drawable.widget_bg_day)
            rv.setTextViewText(R.id.widget_city, "Atmos")
            rv.setTextViewText(R.id.widget_temp, "--°")
            rv.setTextViewText(R.id.widget_condition, "Tap to sync weather")
            rv.setTextViewText(R.id.widget_hilo, "Open app to load")
            rv.setTextViewText(R.id.widget_updated, "")
            rv.setImageViewResource(R.id.widget_icon, R.drawable.ic_widget_sun)
            return rv
        }

        val bgRes = if (overview.current.isDay) R.drawable.widget_bg_day else R.drawable.widget_bg_night
        rv.setInt(R.id.widget_compact_root, "setBackgroundResource", bgRes)

        val cityTitle = if (overview.location.isCurrentLocation) "📍 ${overview.location.name}" else overview.location.name
        rv.setTextViewText(R.id.widget_city, cityTitle)
        rv.setTextViewText(R.id.widget_temp, prefs.tempUnit.format(overview.current.temperature))
        rv.setTextViewText(R.id.widget_condition, overview.current.condition.title)
        rv.setImageViewResource(
            R.id.widget_icon,
            widgetIconFor(overview.current.condition.group, overview.current.isDay)
        )

        val today = overview.daily.firstOrNull()
        val hiLo = if (today != null) {
            "H ${prefs.tempUnit.format(today.tempMax)}  L ${prefs.tempUnit.format(today.tempMin)}"
        } else {
            "Feels ${prefs.tempUnit.format(overview.current.apparentTemperature)}"
        }
        rv.setTextViewText(R.id.widget_hilo, hiLo)
        rv.setTextViewText(R.id.widget_updated, prefs.timeFormat.formatEpochMillis(overview.fetchedAtEpochMillis))
        return rv
    }

    private fun buildForecastRemoteViews(
        context: Context,
        overview: WeatherOverview?,
        prefs: UserPreferences
    ): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_forecast)
        rv.setOnClickPendingIntent(R.id.widget_forecast_root, openAppPendingIntent(context, 102))
        rv.setOnClickPendingIntent(
            R.id.wf_refresh_btn,
            refreshPendingIntent(context, AtmosForecastWidgetProvider::class.java, 202)
        )

        if (overview == null) {
            rv.setInt(R.id.widget_forecast_root, "setBackgroundResource", R.drawable.widget_bg_day)
            rv.setTextViewText(R.id.wf_city, "Atmos")
            rv.setTextViewText(R.id.wf_summary, "Tap to load live forecast")
            rv.setTextViewText(R.id.wf_temp, "--°")
            rv.setTextViewText(R.id.wf_meta, "Weather forecast ready")
            return rv
        }

        val bgRes = if (overview.current.isDay) R.drawable.widget_bg_day else R.drawable.widget_bg_night
        rv.setInt(R.id.widget_forecast_root, "setBackgroundResource", bgRes)

        val cityTitle = if (overview.location.isCurrentLocation) "📍 ${overview.location.name}" else overview.location.name
        rv.setTextViewText(R.id.wf_city, cityTitle)
        rv.setTextViewText(R.id.wf_summary, overview.current.condition.title)
        rv.setTextViewText(R.id.wf_temp, prefs.tempUnit.format(overview.current.temperature))
        rv.setImageViewResource(
            R.id.wf_icon,
            widgetIconFor(overview.current.condition.group, overview.current.isDay)
        )

        val today = overview.daily.firstOrNull()
        val hiLo = if (today != null) {
            "H ${prefs.tempUnit.format(today.tempMax)}  L ${prefs.tempUnit.format(today.tempMin)}"
        } else ""
        val feels = "Feels ${prefs.tempUnit.format(overview.current.apparentTemperature)}"
        val wind = "Wind ${prefs.speedUnit.format(overview.current.windSpeed)}"
        val updated = prefs.timeFormat.formatEpochMillis(overview.fetchedAtEpochMillis)
        rv.setTextViewText(R.id.wf_meta, listOf(hiLo, feels, wind, updated).filter { it.isNotBlank() }.joinToString("  •  "))

        val slots = listOf(
            Triple(R.id.wf_h1_time, R.id.wf_h1_icon, R.id.wf_h1_temp),
            Triple(R.id.wf_h2_time, R.id.wf_h2_icon, R.id.wf_h2_temp),
            Triple(R.id.wf_h3_time, R.id.wf_h3_icon, R.id.wf_h3_temp),
            Triple(R.id.wf_h4_time, R.id.wf_h4_icon, R.id.wf_h4_temp)
        )
        val hours = overview.hourly.take(4)
        slots.forEachIndexed { idx, (timeId, iconId, tempId) ->
            val hour = hours.getOrNull(idx)
            if (hour != null) {
                val timeLabel = prefs.timeFormat.formatTimeString(hour.hourText)
                val rainSuffix = if (hour.precipitationProbability >= 20) " ${hour.precipitationProbability}%" else ""
                rv.setTextViewText(timeId, "$timeLabel$rainSuffix")
                rv.setImageViewResource(iconId, widgetIconFor(hour.condition.group, hour.isDay))
                rv.setTextViewText(tempId, prefs.tempUnit.format(hour.temperature))
            } else {
                rv.setTextViewText(timeId, "--")
                rv.setTextViewText(tempId, "--°")
            }
        }
        return rv
    }

    private fun widgetIconFor(group: WeatherConditionGroup, isDay: Boolean): Int = when (group) {
        WeatherConditionGroup.CLEAR -> if (isDay) R.drawable.ic_widget_sun else R.drawable.ic_widget_moon
        WeatherConditionGroup.PARTLY_CLOUDY -> if (isDay) R.drawable.ic_widget_partly_cloudy else R.drawable.ic_widget_cloud
        WeatherConditionGroup.CLOUDY, WeatherConditionGroup.FOG -> R.drawable.ic_widget_cloud
        WeatherConditionGroup.DRIZZLE, WeatherConditionGroup.RAIN -> R.drawable.ic_widget_rain
        WeatherConditionGroup.SNOW -> R.drawable.ic_widget_snow
        WeatherConditionGroup.THUNDERSTORM -> R.drawable.ic_widget_storm
    }
}
