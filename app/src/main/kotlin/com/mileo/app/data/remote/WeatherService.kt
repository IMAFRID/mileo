package com.mileo.app.data.remote

import android.content.Context
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class LiveWeatherInfo(
  val temperatureC: Double,
  val windSpeedKmh: Double,
  val weatherCode: Int,
  val conditionLabel: String,
  val source: String,
)

/**
 * Keyless live weather client using Open-Meteo (`api.open-meteo.com`) with automatic
 * `wttr.in` fallback and 15-minute in-memory caching for instant UI loading.
 */
object WeatherService {

  @Volatile
  private var cachedWeather: LiveWeatherInfo? = null

  @Volatile
  private var cachedCoordsKey: String? = null

  @Volatile
  private var cachedAtMs: Long = 0L

  private const val CACHE_TTL_MS = 15 * 60 * 1000L

  suspend fun fetchCurrentWeather(context: Context): Result<LiveWeatherInfo> =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      val resolved = OverpassNearbyService.resolveDeviceCoordinatesDetailed(context)
      val lat = resolved.latitude
      val lon = resolved.longitude
      val coordsKey = "${Math.round(lat * 100)}_${Math.round(lon * 100)}_${resolved.isDefaultFallback}"
      val existing = cachedWeather
      if (existing != null && cachedCoordsKey == coordsKey && now - cachedAtMs < CACHE_TTL_MS) {
        return@withContext Result.success(existing)
      }

      val openMeteo = runCatching { fetchFromOpenMeteo(lat, lon) }
      if (openMeteo.isSuccess) {
        val info = openMeteo.getOrThrow()
        cachedWeather = info
        cachedCoordsKey = coordsKey
        cachedAtMs = now
        return@withContext Result.success(info)
      }

      val wttr = runCatching { fetchFromWttr(lat, lon) }
      if (wttr.isSuccess) {
        val info = wttr.getOrThrow()
        cachedWeather = info
        cachedCoordsKey = coordsKey
        cachedAtMs = now
        return@withContext Result.success(info)
      }

      Result.failure(
        openMeteo.exceptionOrNull()
          ?: wttr.exceptionOrNull()
          ?: IllegalStateException("Weather unavailable"),
      )
    }

  private fun fetchFromOpenMeteo(lat: Double, lon: Double): LiveWeatherInfo {
    val endpoint =
      "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code,wind_speed_10m"
    val body = httpGet(endpoint)
    val current = JSONObject(body).getJSONObject("current")
    val temp = current.getDouble("temperature_2m")
    val wind = current.optDouble("wind_speed_10m", 0.0)
    val code = current.optInt("weather_code", 1)
    return LiveWeatherInfo(
      temperatureC = temp,
      windSpeedKmh = wind,
      weatherCode = code,
      conditionLabel = decodeWmoCode(code),
      source = "Open-Meteo",
    )
  }

  private fun fetchFromWttr(lat: Double, lon: Double): LiveWeatherInfo {
    val body = httpGet("https://wttr.in/$lat,$lon?format=j1")
    val current = JSONObject(body).getJSONArray("current_condition").getJSONObject(0)
    val temp = current.getString("temp_C").toDouble()
    val wind = current.optString("windspeedKmph", "0").toDoubleOrNull() ?: 0.0
    val desc = current.optJSONArray("weatherDesc")
      ?.optJSONObject(0)
      ?.optString("value")
      ?.ifBlank { "Clear" } ?: "Clear"
    val code = when {
      desc.contains("thunder", true) -> 95
      desc.contains("rain", true) || desc.contains("drizzle", true) -> 61
      desc.contains("cloud", true) || desc.contains("overcast", true) -> 3
      else -> 0
    }
    return LiveWeatherInfo(
      temperatureC = temp,
      windSpeedKmh = wind,
      weatherCode = code,
      conditionLabel = desc,
      source = "wttr.in",
    )
  }

  private fun httpGet(url: String): String {
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
      requestMethod = "GET"
      connectTimeout = 6000
      readTimeout = 8000
      setRequestProperty("User-Agent", "MileoAndroidApp/1.0")
    }
    try {
      val code = conn.responseCode
      if (code !in 200..299) {
        throw IllegalStateException("HTTP $code from $url")
      }
      return conn.inputStream.bufferedReader().use { it.readText() }
    } finally {
      conn.disconnect()
    }
  }

  private fun decodeWmoCode(code: Int): String = when {
    code >= 95 -> "Thunderstorm"
    code >= 61 -> "Rainy"
    code >= 51 -> "Drizzle"
    code >= 45 -> "Foggy"
    code >= 2 -> "Partly Cloudy"
    else -> "Clear Sky"
  }
}
