package fr.meteoverif

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import java.util.Locale

data class ProviderHourly(
    val validAt: Instant,
    val temperatureC: Double?,
    val humidityPercent: Double?,
    val windKmh: Double?,
    val precipitationMm: Double?,
    val gustKmh: Double? = null,
    val symbolCode: String? = null
)
data class ProviderCurrent(
    val provider: String,
    val temperatureC: Double?,
    val humidityPercent: Double?,
    val windKmh: Double?,
    val precipitationMm: Double?,
    val validAt: Instant?,
    val hourly: List<ProviderHourly>
)

object MetNorwayClient {
    private const val CACHE_TTL_MS = 3 * 60 * 60 * 1000L

    fun fetchCached(context: Context, latitude: Double, longitude: Double, forceRefresh: Boolean = false): ProviderCurrent {
        val prefs = context.getSharedPreferences("met_norway_cache", Context.MODE_PRIVATE)
        val statusPrefs = context.getSharedPreferences("forecast_cache_status", Context.MODE_PRIVATE)
        val locationKey = "forecast_" + String.format(Locale.US, "%.4f_%.4f", latitude, longitude).replace('.', '_')
        val fetchedAt = prefs.getLong("${locationKey}_fetched_at", 0L)
        val cachedJson = prefs.getString(locationKey, null)
        val cachedUntil = prefs.getLong("${locationKey}_cache_until", fetchedAt + CACHE_TTL_MS)
        val now = System.currentTimeMillis()
        val windowStart = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.HOURS)
        val windowEnd = windowStart.plusSeconds(51 * 3600L)
        val decoded = cachedJson?.let { runCatching { fromJson(JSONObject(it)) }.getOrNull() }
            ?.takeIf { it.hourly.isNotEmpty() }
        val cacheHasRelevantHours = decoded != null &&
            ForecastCachePolicy.hasRelevantHours(decoded.hourly.map { it.validAt }, windowStart, windowEnd)

        if (cachedJson != null && decoded == null) {
            // A malformed or unusable cache must not block a fresh provider request.
            prefs.edit().remove(locationKey).remove("${locationKey}_fetched_at")
                .remove("${locationKey}_cache_until").apply()
        }
        if (!forceRefresh && cacheHasRelevantHours && fetchedAt in 1L..now && now < cachedUntil) {
            statusPrefs.edit().putBoolean("met_norway:$locationKey", false).apply()
            WeatherCachePruner.prune(prefs, "forecast_", "_fetched_at", CACHE_TTL_MS, maxEntries = 12, expirySuffix = "_cache_until")
            WeatherCachePruner.pruneOrphanedStatus(statusPrefs, "met_norway", prefs, "forecast_", "_fetched_at", "_cache_until")
            return decoded
        }

        return try {
            val (fresh, cacheUntil) = fetch(latitude, longitude, appVersion(context))
            val refreshedAt = System.currentTimeMillis()
            prefs.edit()
                .putString(locationKey, toJson(fresh).toString())
                .putLong("${locationKey}_fetched_at", refreshedAt)
                .putLong("${locationKey}_cache_until", cacheUntil ?: refreshedAt + CACHE_TTL_MS)
                .apply()
            statusPrefs.edit().putBoolean("met_norway:$locationKey", false).apply()
            WeatherCachePruner.prune(prefs, "forecast_", "_fetched_at", CACHE_TTL_MS, maxEntries = 12, expirySuffix = "_cache_until")
            WeatherCachePruner.pruneOrphanedStatus(statusPrefs, "met_norway", prefs, "forecast_", "_fetched_at", "_cache_until")
            fresh
        } catch (error: Exception) {
            val stillAllowedAndRelevant = cacheHasRelevantHours && fetchedAt in 1L..now &&
                now < cachedUntil
            if (stillAllowedAndRelevant) {
                // Respect the provider's Cache-Control/Expires lifetime even during a forced refresh.
                statusPrefs.edit().putBoolean("met_norway:$locationKey", true).apply()
                decoded!!
            } else {
                WeatherCachePruner.prune(prefs, "forecast_", "_fetched_at", CACHE_TTL_MS, maxEntries = 12, expirySuffix = "_cache_until")
            WeatherCachePruner.pruneOrphanedStatus(statusPrefs, "met_norway", prefs, "forecast_", "_fetched_at", "_cache_until")
                throw error
            }
        }
    }

    fun lastFetchedAt(context: Context, latitude: Double, longitude: Double): Long? {
        val prefs = context.getSharedPreferences("met_norway_cache", Context.MODE_PRIVATE)
        val locationKey = "forecast_" + String.format(Locale.US, "%.4f_%.4f", latitude, longitude).replace('.', '_')
        return prefs.getLong("${locationKey}_fetched_at", 0L).takeIf { it > 0L }
    }

    fun isUsingCacheAfterFailure(context: Context, latitude: Double, longitude: Double): Boolean {
        val locationKey = "forecast_" + String.format(Locale.US, "%.4f_%.4f", latitude, longitude).replace('.', '_')
        return context.getSharedPreferences("forecast_cache_status", Context.MODE_PRIVATE)
            .getBoolean("met_norway:$locationKey", false)
    }

    private fun toJson(value: ProviderCurrent) = JSONObject().apply {
        put("provider", value.provider)
        put("temperatureC", value.temperatureC ?: JSONObject.NULL)
        put("humidityPercent", value.humidityPercent ?: JSONObject.NULL)
        put("windKmh", value.windKmh ?: JSONObject.NULL)
        put("precipitationMm", value.precipitationMm ?: JSONObject.NULL)
        put("validAt", value.validAt?.toString() ?: JSONObject.NULL)
        put("hourly", JSONArray().apply {
            value.hourly.forEach { hour ->
                put(JSONObject().apply {
                    put("validAt", hour.validAt.toString())
                    put("temperatureC", hour.temperatureC ?: JSONObject.NULL)
                    put("humidityPercent", hour.humidityPercent ?: JSONObject.NULL)
                    put("windKmh", hour.windKmh ?: JSONObject.NULL)
                    put("precipitationMm", hour.precipitationMm ?: JSONObject.NULL)
                    put("gustKmh", hour.gustKmh ?: JSONObject.NULL)
                    put("symbolCode", hour.symbolCode ?: JSONObject.NULL)
                })
            }
        })
    }

    private fun fromJson(json: JSONObject): ProviderCurrent {
        val hours = buildList {
            val array = json.optJSONArray("hourly") ?: JSONArray()
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val instant = try { Instant.parse(item.getString("validAt")) } catch (_: Exception) { null } ?: continue
                add(ProviderHourly(
                    instant,
                    WeatherValueValidation.finite(item.optDouble("temperatureC").takeIf { !item.isNull("temperatureC") }),
                    WeatherValueValidation.percentage(item.optDouble("humidityPercent").takeIf { !item.isNull("humidityPercent") }),
                    WeatherValueValidation.nonNegative(item.optDouble("windKmh").takeIf { !item.isNull("windKmh") }),
                    item.optDouble("precipitationMm").takeIf { !item.isNull("precipitationMm") },
                    WeatherValueValidation.nonNegative(item.optDouble("gustKmh").takeIf { !item.isNull("gustKmh") }),
                    item.optString("symbolCode").takeIf { !item.isNull("symbolCode") && it.isNotBlank() }
                ))
            }
        }
        return ProviderCurrent(
            provider = json.optString("provider", "MET Norway"),
            temperatureC = WeatherValueValidation.finite(json.optDouble("temperatureC").takeIf { !json.isNull("temperatureC") }),
            humidityPercent = WeatherValueValidation.percentage(json.optDouble("humidityPercent").takeIf { !json.isNull("humidityPercent") }),
            windKmh = WeatherValueValidation.nonNegative(json.optDouble("windKmh").takeIf { !json.isNull("windKmh") }),
            precipitationMm = json.optDouble("precipitationMm").takeIf { !json.isNull("precipitationMm") },
            validAt = json.optString("validAt").takeIf { it.isNotBlank() && it != "null" }?.let {
                try { Instant.parse(it) } catch (_: Exception) { null }
            },
            hourly = hours
        )
    }

    @Suppress("DEPRECATION")
    private fun appVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "unknown"

    private fun fetch(latitude: Double, longitude: Double, appVersion: String): Pair<ProviderCurrent, Long?> {
        val address = "https://api.met.no/weatherapi/locationforecast/2.0/compact" +
            "?lat=${String.format(Locale.US, "%.4f", latitude)}" +
            "&lon=${String.format(Locale.US, "%.4f", longitude)}"
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 15000; readTimeout = 15000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MeteoVerif/$appVersion (https://github.com/shenri52/MeteoVerif)")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = BoundedIo.readText(stream, 4L * 1024L * 1024L)
            if (status !in 200..299) {
                val reason = when (status) {
                    403 -> "accès refusé (identification de l’application)"
                    429 -> "limite de requêtes atteinte"
                    else -> "réponse HTTP $status"
                }
                throw IllegalStateException("MET Norway : $reason.")
            }
            val fetchedAt = System.currentTimeMillis()
            val cacheControl = connection.getHeaderField("Cache-Control").orEmpty()
            val maxAgeSeconds = Regex("""max-age\s*=\s*(\d+)""", RegexOption.IGNORE_CASE)
                .find(cacheControl)?.groupValues?.get(1)?.toLongOrNull()
            val expiresHeader = connection.getHeaderFieldDate("Expires", -1L)
            // Cache-Control takes precedence over Expires. Explicit no-cache/no-store
            // and max-age=0 must not be replaced by the local fallback TTL.
            val headerExpiry = when {
                Regex("""\b(no-cache|no-store)\b""", RegexOption.IGNORE_CASE).containsMatchIn(cacheControl) -> fetchedAt
                maxAgeSeconds != null -> fetchedAt + maxAgeSeconds * 1000L
                expiresHeader >= 0L -> expiresHeader
                else -> null
            }
            val root = JSONObject(body)
            val series = root.getJSONObject("properties").getJSONArray("timeseries")
            if (series.length() == 0) throw IllegalStateException("MET Norway n’a renvoyé aucune échéance.")
            val hourly = buildList {
                for (i in 0 until series.length()) {
                    val point = series.getJSONObject(i)
                    val validAt = try { OffsetDateTime.parse(point.getString("time")).toInstant() } catch (_: DateTimeParseException) { null } ?: continue
                    val data = point.getJSONObject("data")
                    val details = data.getJSONObject("instant").getJSONObject("details")
                    val nextOneHour = data.optJSONObject("next_1_hours")
                    val nextSixHours = data.optJSONObject("next_6_hours")
                    val nextDetails = nextOneHour?.optJSONObject("details")
                    val nextSummary = (nextOneHour ?: nextSixHours)?.optJSONObject("summary")
                    val symbolCode = nextSummary?.optString("symbol_code")?.takeIf { !it.isNullOrBlank() }
                    val windMs = details.optDouble("wind_speed").takeIf { details.has("wind_speed") }
                    val gustMs = details.optDouble("wind_speed_of_gust").takeIf { details.has("wind_speed_of_gust") }
                    add(ProviderHourly(
                        validAt,
                        WeatherValueValidation.finite(details.optDouble("air_temperature").takeIf { details.has("air_temperature") }),
                        WeatherValueValidation.percentage(details.optDouble("relative_humidity").takeIf { details.has("relative_humidity") }),
                        WeatherValueValidation.nonNegative(windMs?.times(3.6)),
                        nextDetails?.let { values -> values.optDouble("precipitation_amount").takeIf { values.has("precipitation_amount") } },
                        WeatherValueValidation.nonNegative(gustMs?.times(3.6)), symbolCode
                    ))
                }
            }
            val current = hourly.firstOrNull()
            val result = ProviderCurrent("MET Norway", current?.temperatureC, current?.humidityPercent, current?.windKmh,
                current?.precipitationMm, current?.validAt, hourly)
            return result to headerExpiry
        } finally { connection.disconnect() }
    }
}
