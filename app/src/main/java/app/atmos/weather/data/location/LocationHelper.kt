package app.atmos.weather.data.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import app.atmos.weather.data.model.LocationItem
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import io.ktor.serialization.kotlinx.json.json
import java.util.Locale

@Serializable
private data class BigDataCloudReverseResponse(
    val locality: String? = null,
    val city: String? = null,
    val principalSubdivision: String? = null,
    val countryName: String? = null,
    val countryCode: String? = null
)

object LocationHelper {

    suspend fun reverseGeocode(
        context: Context,
        latitude: Double,
        longitude: Double,
        httpClient: HttpClient? = null
    ): LocationItem = withContext(Dispatchers.IO) {
        // 1. Try Android's built-in Geocoder
        var resolvedName: String? = null
        var resolvedAdmin1: String? = null
        var resolvedCountry: String? = null

        if (Geocoder.isPresent()) {
            try {
                val geocoder = Geocoder(context, Locale.getDefault())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val latch = java.util.concurrent.CountDownLatch(1)
                    var addressList: List<Address>? = null
                    geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                        addressList = addresses
                        latch.countDown()
                    }
                    latch.await(2, java.util.concurrent.TimeUnit.SECONDS)
                    val addr = addressList?.firstOrNull()
                    if (addr != null) {
                        resolvedName = addr.locality ?: addr.subLocality ?: addr.subAdminArea ?: addr.adminArea
                        resolvedAdmin1 = addr.adminArea ?: addr.subAdminArea
                        resolvedCountry = addr.countryName
                    }
                }

                if (resolvedName == null) {
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocation(latitude, longitude, 1)
                    val addr = addresses?.firstOrNull()
                    if (addr != null) {
                        resolvedName = addr.locality ?: addr.subLocality ?: addr.subAdminArea ?: addr.adminArea
                        resolvedAdmin1 = addr.adminArea ?: addr.subAdminArea
                        resolvedCountry = addr.countryName
                    }
                }
            } catch (_: Exception) {
                // Geocoder service might fail on emulators without network location provider
            }
        }

        // 2. If Android Geocoder didn't return a name, use BigDataCloud free client-side reverse geocode
        if (resolvedName.isNullOrBlank()) {
            val ownsClient = httpClient == null
            val client = httpClient ?: io.ktor.client.HttpClient {
                install(io.ktor.client.plugins.contentnegotiation.ContentNegotiation) {
                    json(kotlinx.serialization.json.Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                    })
                }
                install(io.ktor.client.plugins.HttpTimeout) {
                    requestTimeoutMillis = 6000
                    connectTimeoutMillis = 4000
                }
            }
            try {
                val bdc: BigDataCloudReverseResponse = client.get("https://api.bigdatacloud.net/data/reverse-geocode-client") {
                    parameter("latitude", latitude)
                    parameter("longitude", longitude)
                    parameter("localityLanguage", "en")
                }.body()

                resolvedName = bdc.locality?.takeIf { it.isNotBlank() }
                    ?: bdc.city?.takeIf { it.isNotBlank() }
                    ?: bdc.principalSubdivision
                resolvedAdmin1 = bdc.principalSubdivision
                resolvedCountry = bdc.countryName ?: bdc.countryCode
            } catch (_: Exception) {
            } finally {
                if (ownsClient) {
                    client.close()
                }
            }
        }

        val finalName = resolvedName?.trim()?.takeIf { it.isNotBlank() } ?: "Local Area"
        val finalCountry = resolvedCountry?.trim().orEmpty()
        val finalAdmin = resolvedAdmin1?.trim()

        LocationItem(
            id = "loc_current_${(latitude * 100).toInt()}_${(longitude * 100).toInt()}",
            name = finalName,
            country = finalCountry,
            admin1 = finalAdmin,
            latitude = latitude,
            longitude = longitude,
            timezone = "auto",
            isCurrentLocation = true
        )
    }

    @android.annotation.SuppressLint("MissingPermission")
    suspend fun acquireBestDeviceLocation(context: Context): android.location.Location? = withContext(Dispatchers.IO) {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager
            ?: return@withContext null

        val lastKnown = listOf(
            android.location.LocationManager.GPS_PROVIDER,
            android.location.LocationManager.NETWORK_PROVIDER,
            android.location.LocationManager.PASSIVE_PROVIDER
        ).mapNotNull { provider ->
            runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }

        val isFresh = lastKnown != null && (System.currentTimeMillis() - lastKnown.time) < 2 * 60 * 1000L
        if (isFresh) {
            return@withContext lastKnown
        }

        requestActiveFix(locationManager, context) ?: lastKnown
    }

    @android.annotation.SuppressLint("MissingPermission")
    private suspend fun requestActiveFix(
        locationManager: android.location.LocationManager,
        context: Context
    ): android.location.Location? {
        val candidateProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                locationManager.allProviders.contains(android.location.LocationManager.FUSED_PROVIDER)
            ) {
                add(android.location.LocationManager.FUSED_PROVIDER)
            }
            if (locationManager.isProviderEnabled(android.location.LocationManager.GPS_PROVIDER)) {
                add(android.location.LocationManager.GPS_PROVIDER)
            }
            if (locationManager.isProviderEnabled(android.location.LocationManager.NETWORK_PROVIDER)) {
                add(android.location.LocationManager.NETWORK_PROVIDER)
            }
        }

        for (provider in candidateProviders) {
            val result = kotlinx.coroutines.withTimeoutOrNull(4500L) {
                kotlinx.coroutines.suspendCancellableCoroutine<android.location.Location?> { cont ->
                    val cancelSignal = androidx.core.os.CancellationSignal()
                    cont.invokeOnCancellation { cancelSignal.cancel() }
                    try {
                        androidx.core.location.LocationManagerCompat.getCurrentLocation(
                            locationManager,
                            provider,
                            cancelSignal,
                            androidx.core.content.ContextCompat.getMainExecutor(context)
                        ) { loc ->
                            if (cont.isActive) {
                                cont.resumeWith(Result.success(loc))
                            }
                        }
                    } catch (_: Exception) {
                        if (cont.isActive) cont.resumeWith(Result.success(null))
                    }
                }
            }
            if (result != null) return result
        }
        return null
    }
}
