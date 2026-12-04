package app.atmos.weather.auto

import android.content.Intent
import android.content.pm.ApplicationInfo
import androidx.car.app.CarAppService
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import app.atmos.weather.service.AtmosLocationForegroundService

class AtmosCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        return if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
        } else {
            HostValidator.Builder(applicationContext)
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                .build()
        }
    }

    override fun onCreateSession(): Session {
        return AtmosCarSession()
    }
}

class AtmosCarSession : Session() {

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                AtmosLocationForegroundService.startIfPermitted(carContext)
            }

            override fun onDestroy(owner: LifecycleOwner) {
                AtmosLocationForegroundService.stop(carContext)
            }
        })
    }

    override fun onCreateScreen(intent: Intent): Screen {
        return CarWeatherHomeScreen(carContext)
    }
}
