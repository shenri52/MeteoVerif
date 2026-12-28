package fr.meteoverif

import android.text.Html
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

internal enum class DepartmentVigilance(val label: String) {
    GREEN("Vert"),
    YELLOW("Jaune"),
    ORANGE("Orange"),
    RED("Rouge")
}

internal fun meteoFranceWidgetPath(departmentCode: String): String? {
    if (!departmentCode.matches(Regex("(?:[0-9]{2,3}|2A|2B)"))) return null
    return when (departmentCode) {
        "974" -> "vigilance/reunion"
        "976" -> "vigilance/mayotte"
        else -> "vigilance-departement/$departmentCode"
    }
}

internal fun isAllowedVigilanceWidgetUrl(url: String): Boolean {
    val parsed = runCatching { java.net.URI(url) }.getOrNull() ?: return false
    return parsed.scheme.equals("https", ignoreCase = true) &&
        parsed.host.equals("vigilance.meteofrance.fr", ignoreCase = true) &&
        (parsed.port == -1 || parsed.port == 443)
}

internal fun isVigilanceReadingUsable(readAtMillis: Long, nowMillis: Long): Boolean =
    nowMillis - readAtMillis in 0..6L * 60L * 60L * 1000L

/**
 * Reads the current-day department level from Météo-France's official accessible
 * vigilance page. If the page structure cannot be recognized, returns null rather
 * than assuming green.
 */
internal data class DepartmentVigilanceDays(
    val today: DepartmentVigilance?,
    val tomorrow: DepartmentVigilance?
)

internal object MeteoFranceVigilanceClient {
    fun fetchCurrentDayLevel(departmentCode: String): DepartmentVigilance? =
        fetchCurrentAndNextDayLevels(departmentCode)?.today

    /**
     * Reads both official daily bulletins in one request. A missing or unreadable
     * tomorrow section remains null; it must never be copied from today's level.
     */
    fun fetchCurrentAndNextDayLevels(
        departmentCode: String,
        expectedToday: LocalDate = LocalDate.now(ZoneId.of("Europe/Paris"))
    ): DepartmentVigilanceDays? {
        if (!departmentCode.matches(Regex("(?:[0-9]{2,3}|2A|2B)"))) return null

        val connection = (URL("https://vigilance.meteofrance.fr/fr/vigilance-accessible")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("Accept", "text/html")
            setRequestProperty("Accept-Language", "fr-FR,fr;q=0.9")
            setRequestProperty("User-Agent", "MeteoVerif-Android")
        }

        try {
            val status = connection.responseCode
            if (status !in 200..299) return null
            val html = BoundedIo.readText(connection.inputStream, 2L * 1024L * 1024L)
            val plainText = Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY).toString()
            return parseCurrentAndNextDayLevels(plainText, departmentCode, expectedToday)
        } finally {
            connection.disconnect()
        }
    }

    internal fun parseCurrentDayLevel(
        pageText: String,
        departmentCode: String,
        expectedToday: LocalDate = LocalDate.now(ZoneId.of("Europe/Paris"))
    ): DepartmentVigilance? = parseCurrentAndNextDayLevels(pageText, departmentCode, expectedToday)?.today

    internal fun parseCurrentAndNextDayLevels(
        pageText: String,
        departmentCode: String,
        expectedToday: LocalDate = LocalDate.now(ZoneId.of("Europe/Paris"))
    ): DepartmentVigilanceDays? {
        if (!departmentCode.matches(Regex("(?:[0-9]{2,3}|2A|2B)"))) return null

        val text = pageText.replace('\u00A0', ' ')
        val headings = Regex("Vigilance météo et crues pour", RegexOption.IGNORE_CASE)
            .findAll(text).toList()
        if (headings.isEmpty()) return null

        val expectedTomorrow = expectedToday.plusDays(1)
        var today: DepartmentVigilance? = null
        var tomorrow: DepartmentVigilance? = null

        // Do not assume that the first two blocks are today's and tomorrow's:
        // identify each bulletin by its own heading date before reading its lists.
        headings.forEachIndexed { index, heading ->
            val blockEnd = headings.getOrNull(index + 1)?.range?.first ?: text.length
            val block = text.substring(heading.range.first, blockEnd)
            val headingText = headingLine(text, heading.range.first)
            when {
                parseHeadingDate(headingText, expectedToday) == expectedToday ->
                    today = parseDayLevel(block, departmentCode)
                parseHeadingDate(headingText, expectedTomorrow) == expectedTomorrow ->
                    tomorrow = parseDayLevel(block, departmentCode)
            }
        }

        return DepartmentVigilanceDays(today, tomorrow)
    }

    private fun headingLine(text: String, start: Int): String {
        val end = text.indexOf('\n', start).takeIf { it >= 0 } ?: text.length
        return text.substring(start, end)
    }

    private fun parseHeadingDate(heading: String, expectedDate: LocalDate): LocalDate? {
        val match = Regex(
            "\\b([0-9]{1,2})\\s+([A-Za-zÀ-ÿ]+)(?:\\s+([0-9]{4}))?\\b",
            RegexOption.IGNORE_CASE
        ).find(heading) ?: return null
        val day = match.groupValues[1].toIntOrNull() ?: return null
        val monthName = match.groupValues[2].lowercase(Locale.FRENCH)
        val month = when (monthName) {
            "janvier" -> 1
            "février", "fevrier" -> 2
            "mars" -> 3
            "avril" -> 4
            "mai" -> 5
            "juin" -> 6
            "juillet" -> 7
            "août", "aout" -> 8
            "septembre" -> 9
            "octobre" -> 10
            "novembre" -> 11
            "décembre", "decembre" -> 12
            else -> return null
        }
        val year = match.groupValues[3].toIntOrNull() ?: expectedDate.year
        if (year != expectedDate.year) return null
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    private fun parseDayLevel(dayText: String, departmentCode: String): DepartmentVigilance? {
        val codePattern = Regex("\\(\\s*" + Regex.escape(departmentCode) + "\\s*\\)", RegexOption.IGNORE_CASE)

        fun section(startMarker: String, endMarker: String): String? {
            val start = dayText.indexOf(startMarker, ignoreCase = true)
            if (start < 0) return null
            val end = dayText.indexOf(endMarker, start + startMarker.length, ignoreCase = true)
            if (end < 0) return null
            return dayText.substring(start, end)
        }

        val red = section(
            "Nom des départements en vigilance rouge",
            "Définition de la vigilance orange"
        ) ?: return null
        val orange = section(
            "Nom des départements en vigilance orange",
            "Définition de la vigilance jaune"
        ) ?: return null

        val yellowListStart = dayText.indexOf(
            "nom des départements en vigilance jaune",
            ignoreCase = true
        ).takeIf { it >= 0 }
        val countSection = if (yellowListStart == null) dayText else dayText.substring(0, yellowListStart)
        val yellowCount = Regex(
            "\\b([0-9]+)\\s+départements?\\s+en\\s+jaune\\b",
            RegexOption.IGNORE_CASE
        ).find(countSection)?.groupValues?.getOrNull(1)?.toIntOrNull()

        // Only inspect the actual yellow-department list. Never search unrelated
        // text later in the bulletin for a department code. A missing list is acceptable
        // only when the official count explicitly says that no department is yellow.
        if (yellowListStart == null && yellowCount != 0) return null
        val yellow = yellowListStart?.let { listStart ->
            val yellowEnd = listOf(
                dayText.indexOf("Définition de la vigilance verte", listStart, ignoreCase = true),
                dayText.indexOf("Nom des départements en vigilance verte", listStart, ignoreCase = true),
                dayText.indexOf("Votre vigilance en outre-mer", listStart, ignoreCase = true)
            ).filter { it >= 0 }.minOrNull() ?: dayText.length
            dayText.substring(listStart, yellowEnd)
        }.orEmpty()
        // A confirmed red or orange department alert takes precedence even if
        // the separate yellow list is malformed or incomplete.
        if (codePattern.containsMatchIn(red)) return DepartmentVigilance.RED
        if (codePattern.containsMatchIn(orange)) return DepartmentVigilance.ORANGE

        if (yellowListStart != null) {
            val listedYellowCount = Regex("\\(([0-9]{2,3}|2A|2B)\\)", RegexOption.IGNORE_CASE)
                .findAll(yellow).map { it.groupValues[1].uppercase(Locale.ROOT) }.distinct().count()
            if (yellowCount != null && listedYellowCount != yellowCount) return null
        }

        return when {
            codePattern.containsMatchIn(yellow) -> DepartmentVigilance.YELLOW
            // The accessible page has a separate overseas section; do not infer green
            // for an overseas department that is absent from the mainland lists.
            departmentCode.toIntOrNull()?.let { it >= 971 } == true -> null
            else -> DepartmentVigilance.GREEN
        }
    }
}
