package fr.meteocomparateur

import java.time.ZoneId

/** Safely resolves persisted timezone preferences, falling back to the app's French default. */
internal object SafeTimeZone {
    private val fallback: ZoneId = ZoneId.of("Europe/Paris")

    fun from(value: String?): ZoneId =
        runCatching { ZoneId.of(value?.takeIf { it.isNotBlank() } ?: "Europe/Paris") }
            .getOrDefault(fallback)
}
