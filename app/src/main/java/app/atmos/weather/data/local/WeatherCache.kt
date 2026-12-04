package app.atmos.weather.data.local

import android.content.Context
import app.atmos.weather.data.model.WeatherOverview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class WeatherCache(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val cacheDir: File
        get() = File(context.filesDir, "weather_cache").apply { if (!exists()) mkdirs() }

    suspend fun saveWeather(overview: WeatherOverview, cacheKeyOverride: String? = null) = withContext(Dispatchers.IO) {
        try {
            val key = cacheKeyOverride ?: overview.location.id
            val file = File(cacheDir, "$key.json")
            val data = json.encodeToString(overview.copy(isCached = true))
            file.writeText(data)
        } catch (_: Exception) {}
    }

    suspend fun getWeather(locationId: String): WeatherOverview? = withContext(Dispatchers.IO) {
        try {
            val file = File(cacheDir, "$locationId.json")
            if (file.exists()) {
                val content = file.readText()
                json.decodeFromString<WeatherOverview>(content)
            } else null
        } catch (_: Exception) {
            null
        }
    }

    suspend fun getMostRecentWeather(): WeatherOverview? = withContext(Dispatchers.IO) {
        try {
            val newest = cacheDir.listFiles { f -> f.extension == "json" }
                ?.maxByOrNull { it.lastModified() }
                ?: return@withContext null
            json.decodeFromString<WeatherOverview>(newest.readText())
        } catch (_: Exception) {
            null
        }
    }

    suspend fun clearAllCache(): Int = withContext(Dispatchers.IO) {
        val files = cacheDir.listFiles() ?: return@withContext 0
        var deleted = 0
        files.forEach { file ->
            if (file.delete()) deleted++
        }
        deleted
    }

    suspend fun getCacheStats(): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val files = cacheDir.listFiles { f -> f.extension == "json" } ?: return@withContext 0 to 0L
        files.size to files.sumOf { it.length() }
    }
}
