package fr.meteoverif

import android.content.SharedPreferences

/**
 * Keeps provider response caches bounded across all locations previously consulted.
 *
 * Cache values and their timestamp are stored as a pair:
 *   <data-key> + <timestamp-suffix>
 */
object WeatherCachePruner {
    /**
     * Removes per-location fallback flags when their corresponding cached forecast
     * has been evicted or expired. This prevents status preferences growing with
     * every city ever consulted.
     */
    fun pruneOrphanedStatus(
        statusPreferences: SharedPreferences,
        statusKeyPrefix: String,
        cachePreferences: SharedPreferences,
        dataKeyPrefix: String,
        timestampSuffix: String,
        expirySuffix: String? = null
    ) {
        val cacheKeys = cachePreferences.all.keys.filter { key ->
            key.startsWith(dataKeyPrefix) &&
                !key.endsWith(timestampSuffix) &&
                (expirySuffix == null || !key.endsWith(expirySuffix))
        }.toSet()
        val editor = statusPreferences.edit()
        statusPreferences.all.keys
            .filter { it.startsWith("$statusKeyPrefix:") }
            .forEach { statusKey ->
                val cacheKey = statusKey.removePrefix("$statusKeyPrefix:")
                if (cacheKey !in cacheKeys) editor.remove(statusKey)
            }
        editor.apply()
    }

    fun prune(
        preferences: SharedPreferences,
        dataKeyPrefix: String,
        timestampSuffix: String,
        ttlMillis: Long,
        maxEntries: Int,
        nowMillis: Long = System.currentTimeMillis(),
        expirySuffix: String? = null
    ) {
        val all = preferences.all
        val editor = preferences.edit()
        val validEntries = mutableListOf<Pair<String, Long>>()

        all.keys
            .filter {
                it.startsWith(dataKeyPrefix) &&
                    !it.endsWith(timestampSuffix) &&
                    (expirySuffix == null || !it.endsWith(expirySuffix))
            }
            .forEach { dataKey ->
                val timestampKey = dataKey + timestampSuffix
                val fetchedAt = all[timestampKey] as? Long
                val expiryAt = expirySuffix?.let { all[dataKey + it] as? Long }
                    ?: fetchedAt?.plus(ttlMillis)
                if (fetchedAt == null || fetchedAt > nowMillis || expiryAt == null || nowMillis >= expiryAt) {
                    editor.remove(dataKey)
                    editor.remove(timestampKey)
                    expirySuffix?.let { editor.remove(dataKey + it) }
                } else {
                    validEntries += dataKey to fetchedAt
                }
            }

        // Remove timestamp records whose cache payload has already disappeared.
        all.keys
            .filter { it.startsWith(dataKeyPrefix) && it.endsWith(timestampSuffix) }
            .forEach { timestampKey ->
                val dataKey = timestampKey.removeSuffix(timestampSuffix)
                if (!all.containsKey(dataKey)) editor.remove(timestampKey)
            }

        // Remove expiry records whose cache payload has already disappeared.
        if (expirySuffix != null) {
            all.keys
                .filter { it.startsWith(dataKeyPrefix) && it.endsWith(expirySuffix) }
                .forEach { expiryKey ->
                    val dataKey = expiryKey.removeSuffix(expirySuffix)
                    if (!all.containsKey(dataKey)) editor.remove(expiryKey)
                }
        }

        // Bound storage even if the user has consulted many different cities.
        validEntries
            .sortedByDescending { it.second }
            .drop(maxEntries.coerceAtLeast(1))
            .forEach { (dataKey, _) ->
                editor.remove(dataKey)
                editor.remove(dataKey + timestampSuffix)
                expirySuffix?.let { editor.remove(dataKey + it) }
            }

        editor.apply()
    }
}
