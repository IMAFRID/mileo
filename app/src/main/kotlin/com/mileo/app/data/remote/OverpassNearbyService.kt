package com.mileo.app.data.remote

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.mileo.app.data.model.FuelType
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Nearby fuel pump or EV charging station discovered via OpenStreetMap Overpass API. */
data class NearbyOsmStation(
  val id: Long,
  val name: String,
  val brand: String,
  val areaLabel: String,
  val isEvCharger: Boolean,
  val connectorSummary: String,
  val latitude: Double,
  val longitude: Double,
  val distanceMeters: Int,
)

data class ResolvedCoordinates(
  val latitude: Double,
  val longitude: Double,
  val isDefaultFallback: Boolean,
  val sourceLabel: String,
)

/**
 * Keyless, free OpenStreetMap Overpass + Nominatim client for discovering nearby petrol/diesel/CNG pumps
 * (`amenity=fuel`) and EV chargers (`amenity=charging_station`) with connector/network metadata.
 */
object OverpassNearbyService {

  private val OVERPASS_ENDPOINTS = listOf(
    "https://overpass-api.de/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
  )

  private const val FALLBACK_LAT = 12.9716
  private const val FALLBACK_LON = 77.5946
  private const val MAX_CACHE_AGE_MS = 15 * 60 * 1000L

  fun hasLocationPermission(context: Context): Boolean {
    val fine = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED
    return fine || coarse
  }

  @SuppressLint("MissingPermission")
  fun resolveDeviceCoordinates(context: Context): Pair<Double, Double> {
    val cached = pickBestLastKnownLocation(context)
    return if (cached != null) cached.latitude to cached.longitude else FALLBACK_LAT to FALLBACK_LON
  }

  @SuppressLint("MissingPermission")
  suspend fun resolveDeviceCoordinatesDetailed(context: Context): ResolvedCoordinates {
    if (!hasLocationPermission(context)) {
      return ResolvedCoordinates(
        latitude = FALLBACK_LAT,
        longitude = FALLBACK_LON,
        isDefaultFallback = true,
        sourceLabel = "Location permission needed (showing Bengaluru sample)",
      )
    }
    val now = System.currentTimeMillis()
    val cached = pickBestLastKnownLocation(context)
    if (cached != null && (now - cached.time) <= MAX_CACHE_AGE_MS) {
      return ResolvedCoordinates(
        latitude = cached.latitude,
        longitude = cached.longitude,
        isDefaultFallback = false,
        sourceLabel = "Device GPS / Network",
      )
    }

    val fresh = requestFreshLocation(context) ?: cached
    return if (fresh != null) {
      ResolvedCoordinates(
        latitude = fresh.latitude,
        longitude = fresh.longitude,
        isDefaultFallback = false,
        sourceLabel = "Live Device Location",
      )
    } else {
      ResolvedCoordinates(
        latitude = FALLBACK_LAT,
        longitude = FALLBACK_LON,
        isDefaultFallback = true,
        sourceLabel = "GPS signal unavailable (showing Bengaluru sample)",
      )
    }
  }

  @SuppressLint("MissingPermission")
  private fun pickBestLastKnownLocation(context: Context): Location? {
    if (!hasLocationPermission(context)) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val providers = listOf(
      LocationManager.GPS_PROVIDER,
      LocationManager.NETWORK_PROVIDER,
      LocationManager.PASSIVE_PROVIDER,
    )
    return providers
      .mapNotNull { provider -> runCatching { lm.getLastKnownLocation(provider) }.getOrNull() }
      .maxByOrNull { it.time }
  }

  @SuppressLint("MissingPermission")
  private suspend fun requestFreshLocation(context: Context): Location? =
    withContext(Dispatchers.Main) {
      val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return@withContext null
      val enabledProviders = listOf(
        LocationManager.NETWORK_PROVIDER,
        LocationManager.GPS_PROVIDER,
      ).filter { provider -> runCatching { lm.isProviderEnabled(provider) }.getOrDefault(false) }

      for (provider in enabledProviders) {
        val loc = withTimeoutOrNull(3500L) {
          suspendCancellableCoroutine<Location?> { cont ->
            val signal = CancellationSignal()
            cont.invokeOnCancellation { signal.cancel() }
            runCatching {
              LocationManagerCompat.getCurrentLocation(
                lm,
                provider,
                signal,
                ContextCompat.getMainExecutor(context),
              ) { result ->
                if (cont.isActive) cont.resume(result)
              }
            }.onFailure {
              if (cont.isActive) cont.resume(null)
            }
          }
        }
        if (loc != null) return@withContext loc
      }
      null
    }

  suspend fun geocodePlace(query: String): Result<ResolvedCoordinates> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = query.trim()
        require(trimmed.isNotBlank()) { "Enter a city, area, or PIN code" }
        val url =
          "https://nominatim.openstreetmap.org/search?format=jsonv2&q=${URLEncoder.encode(trimmed, "UTF-8")}&limit=1"
        var conn: HttpURLConnection? = null
        try {
          conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 8000
            setRequestProperty("User-Agent", "MileoAndroidApp/1.0")
          }
          val code = conn.responseCode
          require(code in 200..299) { "Location lookup failed (HTTP $code)" }
          val text = conn.inputStream.bufferedReader().use { it.readText() }.trimStart()
          require(text.startsWith("[")) { "Invalid geocoder response" }
          val arr = org.json.JSONArray(text)
          require(arr.length() > 0) { "No matching location found for \"$trimmed\"" }
          val obj = arr.getJSONObject(0)
          val lat = obj.getString("lat").toDouble()
          val lon = obj.getString("lon").toDouble()
          val label = obj.optString("display_name")
            .split(",")
            .take(2)
            .joinToString(",") { it.trim() }
            .ifBlank { trimmed }
          ResolvedCoordinates(
            latitude = lat,
            longitude = lon,
            isDefaultFallback = false,
            sourceLabel = label,
          )
        } finally {
          conn?.disconnect()
        }
      }
    }

  suspend fun fetchNearbyStations(
    latitude: Double = FALLBACK_LAT,
    longitude: Double = FALLBACK_LON,
    radiusMeters: Int = 4000,
    fuelType: FuelType = FuelType.PETROL,
  ): Result<List<NearbyOsmStation>> = withContext(Dispatchers.IO) {
    runCatching {
      val query = when (fuelType) {
        FuelType.EV ->
          "[out:json][timeout:10];(nwr[\"amenity\"=\"charging_station\"](around:$radiusMeters,$latitude,$longitude););out center 25;"
        FuelType.CNG ->
          "[out:json][timeout:10];(nwr[\"amenity\"=\"fuel\"][\"fuel:cng\"=\"yes\"](around:$radiusMeters,$latitude,$longitude);nwr[\"amenity\"=\"fuel\"](around:2500,$latitude,$longitude););out center 25;"
        else ->
          "[out:json][timeout:10];(nwr[\"amenity\"=\"fuel\"](around:$radiusMeters,$latitude,$longitude););out center 25;"
      }
      val body = "data=${URLEncoder.encode(query, "UTF-8")}"
      var lastError: Throwable? = null
      for (endpoint in OVERPASS_ENDPOINTS) {
        var conn: HttpURLConnection? = null
        try {
          conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 6000
            readTimeout = 8000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MileoAndroidApp/1.0")
          }
          conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
          val code = conn.responseCode
          if (code in 200..299) {
            val text = conn.inputStream.bufferedReader().use { it.readText() }.trimStart()
            if (text.startsWith("{")) {
              val json = JSONObject(text)
              val elements = json.optJSONArray("elements")
              if (elements != null) {
                val parsed = parseOverpassElements(elements, latitude, longitude)
                if (parsed.isNotEmpty()) {
                  return@runCatching parsed
                }
              }
            } else {
              lastError = IllegalStateException("Non-JSON Overpass response from $endpoint")
            }
          } else {
            lastError = IllegalStateException("Overpass HTTP $code from $endpoint")
          }
        } catch (t: Throwable) {
          lastError = t
        } finally {
          conn?.disconnect()
        }
      }

      // Keyless OpenStreetMap Nominatim fallback when Overpass public mirrors return 502/429/XML/empty
      val nominatimResults = fetchViaNominatim(latitude, longitude, fuelType)
      if (nominatimResults.isNotEmpty()) {
        return@runCatching nominatimResults
      }
      if (lastError != null) {
        throw lastError!!
      }
      emptyList()
    }
  }

  private fun parseOverpassElements(
    elements: org.json.JSONArray,
    latitude: Double,
    longitude: Double,
  ): List<NearbyOsmStation> =
    buildList {
      for (i in 0 until elements.length()) {
        val el = elements.optJSONObject(i) ?: continue
        val tags = el.optJSONObject("tags") ?: continue
        val center = el.optJSONObject("center")
        val lat = el.optDouble("lat", center?.optDouble("lat", Double.NaN) ?: Double.NaN)
        val lon = el.optDouble("lon", center?.optDouble("lon", Double.NaN) ?: Double.NaN)
        if (lat.isNaN() || lon.isNaN()) continue
        val amenity = tags.optString("amenity")
        val isEv = amenity == "charging_station"
        val brand = tags.optString("brand").ifBlank {
          tags.optString("network").ifBlank {
            tags.optString("operator").ifBlank { if (isEv) "EV Charger" else "Fuel Pump" }
          }
        }
        val name = tags.optString("name").ifBlank { "$brand (${if (isEv) "EV" else "Fuel"})" }
        val connectors = buildList {
          if (isEv) {
            if (tags.has("socket:type2")) add("Type 2")
            if (tags.has("socket:chademo")) add("CHAdeMO")
            if (tags.has("socket:ccs") || tags.has("socket:type2_combo")) add("CCS2")
          } else {
            if (tags.optString("fuel:cng") == "yes") add("CNG")
            if (tags.optString("fuel:diesel") == "yes") add("Diesel")
            if (
              tags.optString("fuel:octane_95") == "yes" ||
              tags.optString("fuel:octane_91") == "yes" ||
              tags.optString("fuel:octane_98") == "yes" ||
              tags.optString("fuel:petrol") == "yes" ||
              tags.optString("fuel:e20") == "yes"
            ) {
              add("Petrol")
            }
          }
        }.joinToString(" • ").ifBlank { if (isEv) "Public EV Charger" else "Retail Fuel Station" }
        val areaParts = listOfNotNull(
          tags.optString("addr:street").takeIf { it.isNotBlank() },
          tags.optString("addr:suburb").takeIf { it.isNotBlank() },
          tags.optString("addr:city").takeIf { it.isNotBlank() },
        )
        val areaLabel = areaParts.take(2).joinToString(", ")
        val dist = haversineMeters(latitude, longitude, lat, lon)
        add(
          NearbyOsmStation(
            id = el.optLong("id"),
            name = name,
            brand = brand,
            areaLabel = areaLabel,
            isEvCharger = isEv,
            connectorSummary = connectors,
            latitude = lat,
            longitude = lon,
            distanceMeters = dist,
          ),
        )
      }
    }.distinctBy { "${it.name.lowercase()}_${it.distanceMeters / 50}" }.sortedBy { it.distanceMeters }

  private fun fetchViaNominatim(
    latitude: Double,
    longitude: Double,
    fuelType: FuelType,
  ): List<NearbyOsmStation> {
    val delta = 0.055
    val viewbox = "${longitude - delta},${latitude + delta},${longitude + delta},${latitude - delta}"
    val queries = when (fuelType) {
      FuelType.EV -> listOf("charging station" to true)
      FuelType.CNG -> listOf("cng station" to false, "fuel" to false)
      else -> listOf("petrol pump" to false, "fuel" to false)
    }
    val results = mutableListOf<NearbyOsmStation>()
    queries.forEach { (queryWord, isEv) ->
      runCatching {
        val url =
          "https://nominatim.openstreetmap.org/search?format=jsonv2&q=${URLEncoder.encode(queryWord, "UTF-8")}&bounded=1&viewbox=$viewbox&limit=10"
        var conn: HttpURLConnection? = null
        try {
          conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 8000
            setRequestProperty("User-Agent", "MileoAndroidApp/1.0")
          }
          if (conn.responseCode in 200..299) {
            val text = conn.inputStream.bufferedReader().use { it.readText() }.trimStart()
            if (text.startsWith("[")) {
              val arr = org.json.JSONArray(text)
              for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                val rawName = obj.optString("name").ifBlank {
                  obj.optString("display_name").substringBefore(",").trim()
                }
                if (rawName.isBlank()) continue
                val displayParts = obj.optString("display_name")
                  .split(",")
                  .drop(1)
                  .take(2)
                  .map { it.trim() }
                  .filter { it.isNotBlank() }
                val areaLabel = displayParts.joinToString(", ")
                results.add(
                  NearbyOsmStation(
                    id = obj.optLong("place_id", (lat * 10000).toLong()),
                    name = rawName,
                    brand = if (isEv) "EV Charger" else rawName.substringBefore(" "),
                    areaLabel = areaLabel,
                    isEvCharger = isEv,
                    connectorSummary = if (isEv) "OpenStreetMap EV" else "OpenStreetMap Fuel",
                    latitude = lat,
                    longitude = lon,
                    distanceMeters = haversineMeters(latitude, longitude, lat, lon),
                  ),
                )
              }
            }
          }
        } finally {
          conn?.disconnect()
        }
      }
    }
    return results.distinctBy { it.name.lowercase() }.sortedBy { it.distanceMeters }
  }

  private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
      cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    return (2 * r * atan2(sqrt(a), sqrt(1 - a))).toInt()
  }
}
