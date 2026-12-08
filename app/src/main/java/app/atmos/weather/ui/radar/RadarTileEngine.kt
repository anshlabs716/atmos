package app.atmos.weather.ui.radar

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh
import kotlin.math.tan

object MercatorProjection {
    const val TILE_SIZE = 256.0
    const val MAX_LAT = 85.05112878

    fun clampLat(lat: Double): Double = lat.coerceIn(-MAX_LAT, MAX_LAT)

    fun wrapLon(lon: Double): Double {
        var wrapped = (lon + 180.0) % 360.0
        if (wrapped < 0.0) wrapped += 360.0
        return wrapped - 180.0
    }

    fun worldSize(zoom: Double): Double = TILE_SIZE * 2.0.pow(zoom)

    fun lonToWorldX(lon: Double, zoom: Double): Double {
        return (wrapLon(lon) + 180.0) / 360.0 * worldSize(zoom)
    }

    fun latToWorldY(lat: Double, zoom: Double): Double {
        val clamped = clampLat(lat)
        val latRad = Math.toRadians(clamped)
        val mercN = ln(tan(latRad) + 1.0 / cos(latRad))
        return (1.0 - mercN / PI) / 2.0 * worldSize(zoom)
    }

    fun worldXToLon(worldX: Double, zoom: Double): Double {
        return wrapLon((worldX / worldSize(zoom)) * 360.0 - 180.0)
    }

    fun worldYToLat(worldY: Double, zoom: Double): Double {
        val size = worldSize(zoom)
        val n = PI - 2.0 * PI * (worldY.coerceIn(0.0, size) / size)
        return clampLat(Math.toDegrees(atan(sinh(n))))
    }

    fun wrapTileX(tileX: Int, tileCount: Int): Int {
        val mod = tileX % tileCount
        return if (mod < 0) mod + tileCount else mod
    }

    fun metersPerPixel(lat: Double, zoom: Double): Double {
        val earthCircumference = 40075016.686
        return (earthCircumference * cos(Math.toRadians(clampLat(lat)))) / worldSize(zoom)
    }

    @Suppress("unused")
    fun latRadFromMercatorY(yNorm: Double): Double {
        return atan(sinh(PI * (1.0 - 2.0 * yNorm)))
    }

    @Suppress("unused")
    fun mercatorYFromLat(latRad: Double): Double {
        return (1.0 - asinh(tan(latRad)) / PI) / 2.0
    }
}

data class TileKey(
    val sourceId: String,
    val z: Int,
    val x: Int,
    val y: Int
) {
    fun asCacheKey(): String = "$sourceId/$z/$x/$y"
}

class RadarTileLoader(
    private val httpClient: HttpClient,
    private val scope: CoroutineScope
) {
    // Cache ~360 decoded 256x256 tiles across basemap & multi-frame radar playback for flicker-free looping
    private val memoryCache = LruCache<String, ImageBitmap>(360)
    private val inFlight = ConcurrentHashMap.newKeySet<String>()
    private val failedUntilEpoch = ConcurrentHashMap<String, Long>()
    private val downloadSemaphore = Semaphore(8)
    private val revisionCounter = AtomicLong(0L)

    private val _tileRevision = MutableStateFlow(0L)
    val tileRevision: StateFlow<Long> = _tileRevision.asStateFlow()

    fun getCachedTile(key: TileKey): ImageBitmap? = memoryCache.get(key.asCacheKey())

    fun clearFailureBackoffs() {
        failedUntilEpoch.clear()
    }

    fun findBestParentTile(
        sourceId: String,
        z: Int,
        x: Int,
        y: Int
    ): Triple<ImageBitmap, Int, Pair<Int, Int>>? {
        var dz = 1
        var px = x
        var py = y
        var pz = z
        while (dz <= 4 && pz > 0) {
            px = floor(px / 2.0).toInt()
            py = floor(py / 2.0).toInt()
            pz -= 1
            val parent = memoryCache.get(TileKey(sourceId, pz, px, py).asCacheKey())
            if (parent != null) {
                return Triple(parent, dz, px to py)
            }
            dz++
        }
        return null
    }

    fun requestTile(key: TileKey, candidateUrls: List<String>) {
        if (candidateUrls.isEmpty()) return
        val cacheKey = key.asCacheKey()
        if (memoryCache.get(cacheKey) != null) return

        val now = System.currentTimeMillis()
        val retryAfter = failedUntilEpoch[cacheKey]
        if (retryAfter != null && now < retryAfter) return

        if (!inFlight.add(cacheKey)) return

        scope.launch(Dispatchers.IO) {
            try {
                downloadSemaphore.withPermit {
                    var decoded: ImageBitmap? = null
                    for (url in candidateUrls) {
                        try {
                            val response = httpClient.get(url) {
                                header("User-Agent", "AtmosWeatherAndroid/1.0 (https://atmos.weather)")
                                header("Accept", "image/png,image/jpeg,image/webp,image/*,*/*")
                            }
                            if (response.status.isSuccess()) {
                                val bytes = response.bodyAsBytes()
                                if (bytes.isNotEmpty()) {
                                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                    if (bmp != null) {
                                        decoded = bmp.asImageBitmap()
                                        break
                                    }
                                }
                            }
                        } catch (_: Exception) {
                            // Try next fallback URL
                        }
                    }

                    if (decoded != null) {
                        memoryCache.put(cacheKey, decoded)
                        failedUntilEpoch.remove(cacheKey)
                        _tileRevision.value = revisionCounter.incrementAndGet()
                    } else {
                        // Back off failed tile briefly before retrying
                        failedUntilEpoch[cacheKey] = System.currentTimeMillis() + 5_000L
                    }
                }
            } finally {
                inFlight.remove(cacheKey)
            }
        }
    }

    companion object {
        fun basemapCandidateUrls(basemap: BasemapType, z: Int, x: Int, y: Int): List<String> = when (basemap) {
            BasemapType.OPEN_STREET_MAP -> listOf(
                "https://basemaps.cartocdn.com/rastertiles/voyager/$z/$x/$y.png",
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x",
                "https://tile.openstreetmap.org/$z/$x/$y.png"
            )
            BasemapType.ESRI_TOPO -> listOf(
                "https://basemaps.cartocdn.com/dark_all/$z/$x/$y.png",
                "https://server.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/$z/$y/$x"
            )
            BasemapType.ESRI_IMAGERY -> listOf(
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x",
                "https://basemaps.cartocdn.com/rastertiles/voyager/$z/$x/$y.png"
            )
        }

        fun radarTileUrl(host: String, path: String, isClouds: Boolean, z: Int, x: Int, y: Int): String {
            val cleanHost = host.trimEnd('/')
            val suffix = if (isClouds) "/256/$z/$x/$y/0/0_0.png" else "/256/$z/$x/$y/2/1_1.png"
            return "$cleanHost$path$suffix"
        }
    }
}
