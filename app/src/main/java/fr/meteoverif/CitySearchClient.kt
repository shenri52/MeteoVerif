package fr.meteoverif

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL

data class CityLocation(
    val id: Long, val name: String, val admin1: String?, val country: String,
    val latitude: Double, val longitude: Double, val timezone: String
) {
    fun displayName(): String = listOfNotNull(name, admin1, country).distinct().joinToString(", ")
}

object CitySearchClient {
    fun search(query: String): List<CityLocation> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val address = "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=8&language=fr&format=json&countryCode=FR"
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MeteoVerif/0.2 (Android)")
        }
        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = BoundedIo.readText(stream, 2L * 1024L * 1024L)
            if (status !in 200..299) throw IllegalStateException("Le service de recherche a répondu HTTP $status.")
            val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
            return buildList {
                for (index in 0 until results.length()) {
                    val item = results.optJSONObject(index) ?: continue
                    val name = item.optString("name").takeIf { it.isNotBlank() } ?: continue
                    if (!item.has("latitude") || !item.has("longitude")) continue
                    add(CityLocation(
                        id = item.optLong("id"),
                        name = name,
                        admin1 = item.optString("admin1").takeIf { it.isNotBlank() && it != "null" },
                        country = item.optString("country").takeIf { it.isNotBlank() } ?: "Pays inconnu",
                        latitude = item.getDouble("latitude"),
                        longitude = item.getDouble("longitude"),
                        timezone = item.optString("timezone").takeIf { it.isNotBlank() } ?: "Europe/Paris"
                    ))
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}
