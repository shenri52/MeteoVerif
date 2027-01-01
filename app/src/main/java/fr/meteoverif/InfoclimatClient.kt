package fr.meteoverif

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class InfoclimatHour(
    val validAt: Instant,
    val temperatureC: Double?,
    val humidityPercent: Int?,
    val windKmh: Double?,
    val precipitationMm: Double?
)

object InfoclimatClient {
    private const val CACHE_TTL_MS = 60 * 60 * 1000L
    private var lastRequestAt = 0L

    @Synchronized
    private fun respectRateLimit() {
        val wait = 1100L - (System.currentTimeMillis() - lastRequestAt)
        if (wait > 0) Thread.sleep(wait)
        lastRequestAt = System.currentTimeMillis()
    }

    fun fetchCached(context: Context, latitude: Double, longitude: Double, forceRefresh: Boolean = false): List<InfoclimatHour> {
        val prefs = context.getSharedPreferences("infoclimat_cache", Context.MODE_PRIVATE)
        val statusPrefs = context.getSharedPreferences("forecast_cache_status", Context.MODE_PRIVATE)
        removeLegacyCacheEntries(prefs)
        val key = "gfs_utc_" + String.format(Locale.US, "%.3f_%.3f", latitude, longitude).replace('.', '_')
        val cached = prefs.getString(key, null)
        val fetchedAt = prefs.getLong(key + "_at", 0L)
        val now = System.currentTimeMillis()
        val windowStart = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.HOURS)
        val windowEnd = windowStart.plusSeconds(51 * 3600L)
        val decoded = cached?.let { runCatching { decodeCached(JSONObject(it)) }.getOrNull() }
            ?.takeIf { it.isNotEmpty() }
        val cacheHasRelevantHours = decoded != null &&
            ForecastCachePolicy.hasRelevantHours(decoded.map { it.validAt }, windowStart, windowEnd)

        if (cached != null && decoded == null) {
            // A malformed or incomplete cache must not prevent a fresh provider request.
            prefs.edit().remove(key).remove(key + "_at").apply()
        }
        if (!forceRefresh && cacheHasRelevantHours && fetchedAt in 1L..now &&
            now - fetchedAt < CACHE_TTL_MS
        ) {
            statusPrefs.edit().putBoolean("infoclimat:$key", false).apply()
            WeatherCachePruner.prune(prefs, "gfs_utc_", "_at", CACHE_TTL_MS, maxEntries = 12)
            WeatherCachePruner.pruneOrphanedStatus(statusPrefs, "infoclimat", prefs, "gfs_utc_", "_at")
            return decoded
        }

        return try {
            val fresh = fetch(latitude, longitude)
            val refreshedAt = System.currentTimeMillis()
            prefs.edit().putString(key, encode(fresh).toString())
                .putLong(key + "_at", refreshedAt).apply()
            statusPrefs.edit().putBoolean("infoclimat:$key", false).apply()
            WeatherCachePruner.prune(prefs, "gfs_utc_", "_at", CACHE_TTL_MS, maxEntries = 12)
            WeatherCachePruner.pruneOrphanedStatus(statusPrefs, "infoclimat", prefs, "gfs_utc_", "_at")
            fresh
        } catch (error: Exception) {
            val stillRelevant = cacheHasRelevantHours && fetchedAt in 1L..now
            if (stillRelevant) {
                // Preserve the cached three-hour products only while their forecast instants remain visible.
                statusPrefs.edit().putBoolean("infoclimat:$key", true).apply()
                decoded!!
            } else {
                WeatherCachePruner.prune(prefs, "gfs_utc_", "_at", CACHE_TTL_MS, maxEntries = 12)
            WeatherCachePruner.pruneOrphanedStatus(statusPrefs, "infoclimat", prefs, "gfs_utc_", "_at")
                throw error
            }
        }
    }

    fun lastFetchedAt(context: Context, latitude: Double, longitude: Double): Long? {
        val prefs = context.getSharedPreferences("infoclimat_cache", Context.MODE_PRIVATE)
        val key = "gfs_utc_" + String.format(Locale.US, "%.3f_%.3f", latitude, longitude).replace('.', '_')
        return prefs.getLong(key + "_at", 0L).takeIf { it > 0L }
    }

    fun isUsingCacheAfterFailure(context: Context, latitude: Double, longitude: Double): Boolean {
        val key = "gfs_utc_" + String.format(Locale.US, "%.3f_%.3f", latitude, longitude).replace('.', '_')
        return context.getSharedPreferences("forecast_cache_status", Context.MODE_PRIVATE)
            .getBoolean("infoclimat:$key", false)
    }

    private fun fetch(latitude: Double, longitude: Double): List<InfoclimatHour> {
        respectRateLimit()
        val ll = String.format(Locale.US, "%.5f,%.5f", latitude, longitude)
        // _auth et _c sont des paramètres publics fournis avec le lien API GFS d’Infoclimat.
        // Ils ne sont pas des secrets d’accès au téléphone ; leur usage partage le quota du service.
        val address = "https://www.infoclimat.fr/public-api/gfs/json?_ll=" +
            java.net.URLEncoder.encode(ll, "UTF-8") +
            "&_auth=BB4AFwF%2FAyEALQcwB3EAKQBoAzZcKgYhB3tRMgtuAn8GbQdmBGRcOlQ6USwPIAE3U35UNwswCDgAawF5XC5TMgRuAGwBagNkAG8HYgcoACsALgNiXHwGIQdsUTQLeAJnBmEHfQRkXDhUJVExDz0BNVN%2FVCsLNQg3AGoBYVw5UzUEYwBgAWsDZABwB3oHMQBmADEDalxiBjsHZVFgCzcCZwY2B2sEY1w8VCVRNg8%2BATZTZVQ8Cz0IMABkAXlcLlNJBBQAeQEiAyMAOgcjByoAYQBtAzc%3D" +
            "&_c=9eed61a023d891dd0d81a5fdc92cf880"
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"; connectTimeout = 15000; readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MeteoVerif/0.8 (https://github.com/shenri52/MeteoVerif)")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.let { BoundedIo.readText(it, 4L * 1024L * 1024L) }.orEmpty()
            if (status !in 200..299) throw IllegalStateException("Infoclimat : réponse HTTP $status.")
            val json = JSONObject(body)
            val state = json.optInt("request_state", 200)
            if (state != 200) throw IllegalStateException("Infoclimat : état de requête $state.")
            val hours = decodeForecast(json)
            if (hours.isEmpty()) throw IllegalStateException("Infoclimat n’a renvoyé aucune échéance exploitable.")
            return hours
        } finally { connection.disconnect() }
    }

    private fun decodeForecast(json: JSONObject): List<InfoclimatHour> {
        val output = mutableListOf<InfoclimatHour>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val instant = InfoclimatTimestamp.parse(key) ?: continue
            val row = json.optJSONObject(key) ?: continue
            val temperatureK = nestedNumber(row, "temperature", "2m")
            val temperatureC = InfoclimatValueValidation.finite(temperatureK?.minus(273.15))
            val humidity = InfoclimatValueValidation.percentage(nestedNumber(row, "humidite", "2m"))?.toInt()
            val wind = InfoclimatValueValidation.nonNegative(nestedNumber(row, "vent_moyen", "10m"))
            val rain = InfoclimatValueValidation.nonNegative(numberValue(row.opt("pluie")))
            output.add(InfoclimatHour(instant, temperatureC, humidity, wind, rain))
        }
        return output.sortedBy { it.validAt }
    }

    private fun nestedNumber(row: JSONObject, key: String, level: String): Double? {
        val value = row.optJSONObject(key)?.opt(level)
        return numberValue(value)
    }

    private fun numberValue(value: Any?): Double? = when (value) {
        is Number -> value.toDouble()
        is String -> value.replace(',', '.').toDoubleOrNull()
        else -> null
    }

    private fun encode(hours: List<InfoclimatHour>) = JSONObject().put("hours", org.json.JSONArray().apply {
        hours.forEach { hour ->
            put(JSONObject().apply {
                put("time", hour.validAt.toString())
                put("temperature", hour.temperatureC ?: JSONObject.NULL)
                put("humidity", hour.humidityPercent ?: JSONObject.NULL)
                put("wind", hour.windKmh ?: JSONObject.NULL)
                put("rain", hour.precipitationMm ?: JSONObject.NULL)
            })
        }
    })

    private fun decodeCached(json: JSONObject): List<InfoclimatHour> {
        val array = json.optJSONArray("hours") ?: org.json.JSONArray()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val time = try { Instant.parse(item.getString("time")) } catch (_: Exception) { continue }
                val temperature = item.optDouble("temperature", Double.NaN)
                    .takeIf { !item.isNull("temperature") && it.isFinite() }
                val humidity = item.optInt("humidity", -1)
                    .takeIf { !item.isNull("humidity") && it in 0..100 }
                val wind = item.optDouble("wind", Double.NaN)
                    .takeIf { !item.isNull("wind") && it.isFinite() && it >= 0.0 }
                val rain = InfoclimatValueValidation.nonNegative(
                    item.optDouble("rain", Double.NaN).takeIf { !item.isNull("rain") }
                )
                add(InfoclimatHour(time, temperature, humidity, wind, rain))
            }
        }
    }

    private fun removeLegacyCacheEntries(preferences: android.content.SharedPreferences) {
        val legacyKeys = preferences.all.keys.filter(::isLegacyCacheKey)
        if (legacyKeys.isEmpty()) return
        preferences.edit().also { editor -> legacyKeys.forEach { editor.remove(it) } }.apply()
    }

    internal fun isLegacyCacheKey(key: String): Boolean =
        key.startsWith("gfs_") && !key.startsWith("gfs_utc_")
}

/** Infoclimat GFS date keys without an offset are UTC, not the selected city's timezone. */
internal object InfoclimatTimestamp {
    private val patterns = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm:ss")

    fun parse(value: String): Instant? {
        try { return Instant.parse(value) } catch (_: Exception) { }
        for (pattern in patterns) {
            try {
                return LocalDateTime.parse(value, DateTimeFormatter.ofPattern(pattern, Locale.ROOT))
                    .toInstant(ZoneOffset.UTC)
            } catch (_: Exception) { }
        }
        return null
    }
}
