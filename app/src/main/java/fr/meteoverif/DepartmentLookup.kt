package fr.meteoverif

import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.text.Normalizer

/**
 * Resolves the French administrative department containing the selected coordinates.
 * The Open-Meteo geocoder's admin1 field is a region, not a department, so it must
 * not be used to construct the Météo-France vigilance URL.
 */
object DepartmentLookup {
    fun findDepartmentCode(latitude: Double, longitude: Double): String? {
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null

        val coordinates = String.format(Locale.US, "lat=%.6f&lon=%.6f", latitude, longitude)
        val address = "https://geo.api.gouv.fr/communes?$coordinates&fields=code,codeDepartement&format=json"
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MeteoVerif-Android")
        }

        try {
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = BoundedIo.readText(stream, 512L * 1024L)
            if (status !in 200..299) {
                throw IllegalStateException("Le service géographique a répondu HTTP $status.")
            }

            return parseDepartmentCode(body)
        } finally {
            connection.disconnect()
        }
    }

    fun findDepartmentName(departmentCode: String): String? =
        findDepartmentDetails(departmentCode)?.first

    fun findDepartmentDetails(departmentCode: String): Pair<String, String?>? {
        if (!departmentCode.matches(Regex("(?:[0-9]{2,3}|2A|2B)"))) return null
        val address = "https://geo.api.gouv.fr/departements/$departmentCode?fields=nom&format=json"
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MeteoVerif-Android")
        }

        try {
            val status = connection.responseCode
            if (status !in 200..299) return null
            val body = BoundedIo.readText(connection.inputStream, 64L * 1024L)
            val name = parseDepartmentName(body) ?: return null
            return name to departmentPageSlugFromName(name)
        } finally {
            connection.disconnect()
        }
    }

    internal fun departmentPageUrl(departmentCode: String, departmentSlug: String?, forTomorrow: Boolean): String {
        val validCode = departmentCode.takeIf { it.matches(Regex("(?:[0-9]{2,3}|2A|2B)")) }
            ?: return "https://vigilance.meteofrance.fr/"
        val validSlug = departmentSlug?.takeIf { it.matches(Regex("[a-z0-9-]+")) }
        if (validSlug != null) {
            val dayPath = if (forTomorrow) "/demain" else ""
            return "https://vigilance.meteofrance.fr/fr/$validSlug$dayPath"
        }
        // Keep the department-specific destination for legacy installations
        // where the department code is known but the display slug is unavailable.
        return "https://vigilance.meteofrance.fr/fr/widget-vigilance/vigilance-departement/$validCode"
    }

    internal fun departmentPageSlugFromName(name: String): String? {
        val normalized = Normalizer.normalize(name, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT)
            .replace("’", "'")
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
        return normalized.takeIf { it.isNotEmpty() }
    }

    internal fun parseDepartmentName(response: String): String? =
        Regex(""""nom"\s*:\s*"([^"]+)"""")
            .find(response)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }

    fun findDepartmentPageSlug(departmentCode: String): String? {
        if (!departmentCode.matches(Regex("(?:[0-9]{2,3}|2A|2B)"))) return null
        val address = "https://geo.api.gouv.fr/departements/$departmentCode?fields=nom&format=json"
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MeteoVerif-Android")
        }

        try {
            val status = connection.responseCode
            if (status !in 200..299) return null
            val body = BoundedIo.readText(connection.inputStream, 64L * 1024L)
            return parseDepartmentPageSlug(body)
        } finally {
            connection.disconnect()
        }
    }

    internal fun parseDepartmentPageSlug(response: String): String? =
        parseDepartmentName(response)?.let(::departmentPageSlugFromName)

    internal fun parseDepartmentCode(response: String): String? {
        // Keep this parser independent of Android's org.json implementation so
        // it can be exercised by ordinary local JVM unit tests.
        val firstObject = Regex("""^\s*\[\s*\{([^}]*)\}""")
            .find(response)?.groupValues?.getOrNull(1) ?: return null
        val code = Regex(""""codeDepartement"\s*:\s*"([^"]+)"""")
            .find(firstObject)?.groupValues?.getOrNull(1)?.trim() ?: return null
        return code.takeIf { it.matches(Regex("(?:[0-9]{2,3}|2A|2B)")) }
    }
}
