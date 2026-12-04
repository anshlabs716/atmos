package app.atmos.weather.workers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.atmos.weather.AtmosApplication
import app.atmos.weather.widgets.AtmosWidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AtmosBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = appContext as? AtmosApplication
                if (app != null) {
                    val prefs = app.weatherRepository.userPreferencesFlow.first()
                    WeatherSyncWorker.schedule(appContext, prefs.refreshInterval)
                }
                AtmosWidgetUpdater.refreshAndPushAsync(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
