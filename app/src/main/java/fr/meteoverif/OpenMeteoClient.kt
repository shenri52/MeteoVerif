package fr.meteoverif

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

data class HourlyForecast(
    val time: String,
    val temperature: Double,
    val precipitationProbability: Int?,
    val humidityPercent: Int?,
    val windKmh: Double?,
    val precipitationMm: Double?,
    val feelsLike: Double?,
    val weatherCode: Int?,
    val validAt: Instant,
    val gustKmh: Double?
)
data class WeatherSnapshot(val hourly: List<HourlyForecast>)


object OpenMeteoClient {
    private const val CACHE_TTL_MS = 20 * 60 * 1000L

    fun fetchCached(context: Context, latitude: Double, longitude: Double, timezone: String, model: String, forceRefresh: Boolean = false): WeatherSnapshot {
        val prefs = context.getSharedPreferences("open_meteo_cache", Context.MODE_PRIVATE)
        val statusPrefs = context.getSharedPreferences("forecast_cache_status", Context.MODE_PRIVATE)
        val key = cacheKey(latitude, longitude, timezone, model)
        val cached = prefs.getString(key, null)
        val fetchedAt = prefs.getLong(key + "_at", 0L)
        val now = System.currentTimeMillis()
        val windowStart = java.time.ZonedDateTime.now(ZoneId.of(timezone))
            .withMinute(0).withSecond(0).withNano(0).toInstant()
        val windowEnd = windowStart.plusSeconds(48 * 3600L)
        val decoded = cached?.let { runCatching { decode(JSONObject(it), timezone) }.getOrNull() }
            ?.takeIf { it.hourly.isNotEmpty() }
        val cacheHasRelevantHours = decoded != null &&
            ForecastCachePolicy.hasRelevantHours(decoded.hourly.map { it.validAt }, windowStart, windowEnd)

        if (cached != null && decoded == null) {
            // A malformed or unusable cache must not block a fresh provider request.
            prefs.edit().remove(key).remove(key + "_at").apply()
        }
        if (!forceRefresh && cacheHasRelevantHours && fetchedAt in 1L..now &&
            now - fetchedAt < CACHE_TTL_MS
        ) {
            statusPrefs.edit().putBoolean("open_meteo:$key", false).apply()
            WeatherCachePruner.prune(prefs, "forecast_utc_v3_", "_at", CACHE_TTL_MS, maxEntries = 24)
            WeatherCachePruner.pruneOrphanedStatus(statusPrefs, "open_meteo", prefs, "forecast_utc_v3_", "_at")
            return decoded
        }

        return try {
            val fresh = fetch(latitude, longitude, timezone, model)
            val refreshedAt = System.currentTimeMillis()
            prefs.edit().putString(key, encode(fresh).toString())
                .putLong(key + "_at", refreshedAt).apply()
            statusPrefs.edit().putBoolean("open_meteo:$key", false).apply()
            WeatherCachePruner.prune(prefs, "forecast_utc_v3_", "_at", CACHE_TTL_MS, maxEntries = 24)
            WeatherCachePruner.pruneOrphanedStatus(statusPrefs, "open_meteo", prefs, "forecast_utc_v3_", "_at")
            fresh
        } catch (error: Exception) {
            val stillRelevant = cacheHasRelevantHours && fetchedAt in 1L..now
            if (stillRelevant) {
                // Keep the old payload until a successful replacement is available.
                statusPrefs.edit().putBoolean("open_meteo:$key", true).apply()
                decoded!!
            } else {
                WeatherCachePruner.prune(prefs, "forecast_utc_v3_", "_at", CACHE_TTL_MS, maxEntries = 24)
            WeatherCachePruner.pruneOrphanedStatus(statusPrefs, "open_meteo", prefs, "forecast_utc_v3_", "_at")
                throw error
            }
        }
    }


    fun lastFetchedAt(context: Context, latitude: Double, longitude: Double, timezone: String, model: String): Long? {
        val prefs = context.getSharedPreferences("open_meteo_cache", Context.MODE_PRIVATE)
        return prefs.getLong(cacheKey(latitude, longitude, timezone, model) + "_at", 0L).takeIf { it > 0L }
    }

    fun isUsingCacheAfterFailure(context: Context, latitude: Double, longitude: Double, timezone: String, model: String): Boolean {
        val key = cacheKey(latitude, longitude, timezone, model)
        return context.getSharedPreferences("forecast_cache_status", Context.MODE_PRIVATE)
            .getBoolean("open_meteo:$key", false)
    }

    private fun cacheKey(latitude: Double, longitude: Double, timezone: String, model: String): String =
        "forecast_utc_v3_" + model + "_" + String.format(Locale.US, "%.4f_%.4f", latitude, longitude).replace('.', '_') + "_" + timezoneCacheSegment(timezone)

    internal fun timezoneCacheSegment(timezone: String): String =
        java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(timezone.toByteArray(Charsets.UTF_8))

    private fun encode(snapshot: WeatherSnapshot) = JSONObject().put("hourly", JSONArray().apply {
        snapshot.hourly.forEach { h ->
            put(JSONObject().apply {
                put("time", h.time); put("temperature", h.temperature)
                put("probability", h.precipitationProbability ?: JSONObject.NULL)
                put("humidity", h.humidityPercent ?: JSONObject.NULL)
                put("wind", h.windKmh ?: JSONObject.NULL)
                put("rain", h.precipitationMm ?: JSONObject.NULL)
                put("feels", h.feelsLike ?: JSONObject.NULL)
                put("code", h.weatherCode ?: JSONObject.NULL)
                put("validAt", h.validAt.toString())
                put("gust", h.gustKmh ?: JSONObject.NULL)
            })
        }
    })

    private fun decode(json: JSONObject, timezone: String): WeatherSnapshot {
        val array = json.optJSONArray("hourly") ?: JSONArray()
        val hours = buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val instant = try { Instant.parse(item.getString("validAt")) } catch (_: Exception) { continue }
                val temperature = WeatherValueValidation.finite(
                    item.optDouble("temperature").takeIf { !item.isNull("temperature") }
                ) ?: continue
                add(HourlyForecast(
                    item.optString("time"), temperature,
                    WeatherValueValidation.percentageInt(item.optInt("probability", -1).takeIf { !item.isNull("probability") }),
                    WeatherValueValidation.percentageInt(item.optInt("humidity", -1).takeIf { !item.isNull("humidity") }),
                    WeatherValueValidation.nonNegative(item.optDouble("wind").takeIf { !item.isNull("wind") }),
                    item.optDouble("rain").takeIf { !item.isNull("rain") },
                    WeatherValueValidation.finite(item.optDouble("feels").takeIf { !item.isNull("feels") }),
                    item.optInt("code", -1).takeIf { !item.isNull("code") && it >= 0 },
                    instant,
                    WeatherValueValidation.nonNegative(item.optDouble("gust").takeIf { !item.isNull("gust") })
                ))
            }
        }
        return WeatherSnapshot(hours)
    }

    private fun fetch(latitude: Double, longitude: Double, timezone: String, model: String): WeatherSnapshot {
        val address = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$latitude&longitude=$longitude" +
            "&hourly=temperature_2m,relative_humidity_2m,wind_speed_10m,wind_gusts_10m,precipitation,precipitation_probability,apparent_temperature,weather_code" +
            "&models=$model&forecast_days=3&timezone=UTC&timeformat=unixtime" +
            "&temperature_unit=celsius&wind_speed_unit=kmh&precipitation_unit=mm"
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 12000; readTimeout = 12000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MeteoVerif/0.9 (Android)")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = BoundedIo.readText(stream, 4L * 1024L * 1024L)
            if (status !in 200..299) throw IllegalStateException("Open-Meteo a répondu HTTP $status.")
            val root = JSONObject(body)
            val hourlyData = root.optJSONObject("hourly")
            val times = hourlyData?.optJSONArray("time")
            val temperatures = hourlyData?.optJSONArray("temperature_2m")
            val probabilities = hourlyData?.optJSONArray("precipitation_probability")
            val humidities = hourlyData?.optJSONArray("relative_humidity_2m")
            val winds = hourlyData?.optJSONArray("wind_speed_10m")
            val gusts = hourlyData?.optJSONArray("wind_gusts_10m")
            val rains = hourlyData?.optJSONArray("precipitation")
            val feels = hourlyData?.optJSONArray("apparent_temperature")
            val codes = hourlyData?.optJSONArray("weather_code")
            val zone = ZoneId.of(timezone)
            val startInstant = java.time.ZonedDateTime.now(zone).withMinute(0).withSecond(0).withNano(0).toInstant()
            val endInstant = startInstant.plusSeconds(48 * 3600L)
            val selected = if (times == null) emptyList() else (0 until times.length()).filter { index ->
                try {
                    val instant = Instant.ofEpochSecond(times.getLong(index))
                    !instant.isBefore(startInstant) && !instant.isAfter(endInstant)
                } catch (_: Exception) { false }
            }
            val localTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm", Locale.FRANCE)
            val hourly: List<HourlyForecast> = buildList {
                if (times != null && temperatures != null) {
                    for (i in selected) {
                        if (i >= temperatures.length() || temperatures.isNull(i)) continue
                        val instant = Instant.ofEpochSecond(times.getLong(i))
                        val localTime = localTimeFormatter.format(instant.atZone(zone))
                        val temperature = WeatherValueValidation.finite(
                            temperatures.optDouble(i).takeIf { !temperatures.isNull(i) }
                        ) ?: continue
                        add(HourlyForecast(
                            localTime, temperature,
                            probabilities?.let { values -> WeatherValueValidation.percentageInt(values.optInt(i, -1).takeIf { i < values.length() && !values.isNull(i) }) },
                            humidities?.let { values -> WeatherValueValidation.percentageInt(values.optInt(i, -1).takeIf { i < values.length() && !values.isNull(i) }) },
                            winds?.let { values -> WeatherValueValidation.nonNegative(values.optDouble(i).takeIf { i < values.length() && !values.isNull(i) }) },
                            rains?.let { values -> values.optDouble(i).takeIf { i < values.length() && !values.isNull(i) } },
                            feels?.let { values -> WeatherValueValidation.finite(values.optDouble(i).takeIf { i < values.length() && !values.isNull(i) }) },
                            codes?.let { values -> values.optInt(i, -1).takeIf { i < values.length() && !values.isNull(i) && it >= 0 } },
                            instant,
                            gusts?.let { values -> WeatherValueValidation.nonNegative(values.optDouble(i).takeIf { i < values.length() && !values.isNull(i) }) }
                        ))
                    }
                }
            }
            if (hourly.isEmpty()) {
                throw IllegalStateException("Open-Meteo n’a renvoyé aucune échéance horaire exploitable.")
            }
            return WeatherSnapshot(hourly)
        } finally { connection.disconnect() }
    }

    fun description(code: Int): String = when (code) {
        0 -> "Ciel dégagé"
        1 -> "Principalement dégagé"
        2 -> "Partiellement nuageux"
        3 -> "Couvert"
        45, 48 -> "Brouillard"
        51, 53, 55 -> "Bruine"
        56, 57 -> "Bruine verglaçante"
        61, 63, 65 -> "Pluie"
        66, 67 -> "Pluie verglaçante"
        71, 73, 75, 77 -> "Neige"
        80, 81, 82 -> "Averses"
        85, 86 -> "Averses de neige"
        95 -> "Orage"
        96, 99 -> "Orage avec grêle"
        else -> "Conditions variables"
    }
}