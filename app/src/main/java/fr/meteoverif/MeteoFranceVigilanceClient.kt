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

internal fun isVigilanceReadingUsable(readAtMillis: Long, nowMillis: Long): Boolean =
    nowMillis - readAtMillis in 0..6L * 60L * 60L * 1000L

/**
 * Reads the current-day department level from Météo-France's official accessible
 * vigilance page. If the page structure cannot be recognized, returns null rather
 * than assuming green.
 */
internal enum class VigilancePhenomenon(val label: String) {
    WIND("Vent"),
    RAIN_FLOOD("Pluie-inondation"),
    THUNDERSTORMS("Orages"),
    FLOODS("Crues"),
    SNOW_ICE("Neige-verglas"),
    HEATWAVE("Canicule"),
    EXTREME_COLD("Grand froid"),
    AVALANCHES("Avalanches"),
    COASTAL_FLOOD("Vagues-submersion")
}

internal data class DepartmentVigilanceDays(
    val today: DepartmentVigilance?,
    val tomorrow: DepartmentVigilance?,
    val todayPhenomena: Map<VigilancePhenomenon, DepartmentVigilance>? = null,
    val tomorrowPhenomena: Map<VigilancePhenomenon, DepartmentVigilance>? = null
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
        var todayPhenomena: Map<VigilancePhenomenon, DepartmentVigilance>? = null
        var tomorrowPhenomena: Map<VigilancePhenomenon, DepartmentVigilance>? = null

        // Do not assume that the first two blocks are today's and tomorrow's:
        // identify each bulletin by its own heading date before reading its lists.
        headings.forEachIndexed { index, heading ->
            val blockEnd = headings.getOrNull(index + 1)?.range?.first ?: text.length
            val block = text.substring(heading.range.first, blockEnd)
            val headingText = headingLine(text, heading.range.first)
            when {
                parseHeadingDate(headingText, expectedToday) == expectedToday -> {
                    today = parseDayLevel(block, departmentCode)
                    todayPhenomena = today?.let { parseDayPhenomena(block, departmentCode, it) }
                }
                parseHeadingDate(headingText, expectedTomorrow) == expectedTomorrow -> {
                    tomorrow = parseDayLevel(block, departmentCode)
                    tomorrowPhenomena = tomorrow?.let { parseDayPhenomena(block, departmentCode, it) }
                }
            }
        }

        return DepartmentVigilanceDays(today, tomorrow, todayPhenomena, tomorrowPhenomena)
    }

    private fun headingLine(text: String, start: Int): String {
        // HTML-to-text conversion may place the date on the line after the heading.
        // Read a short bounded window and normalize line breaks before parsing it.
        val end = minOf(text.length, start + 180)
        return text.substring(start, end).replace('\n', ' ')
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

    
    /**
     * The accessible bulletin lists departments inside each colour section and
     * appends the affected phenomena to each department name. A department may
     * therefore occur in several colour sections for different phenomena.
     */
    private fun parseDayPhenomena(
        dayText: String,
        departmentCode: String,
        expectedDepartmentLevel: DepartmentVigilance
    ): Map<VigilancePhenomenon, DepartmentVigilance>? {
        fun section(startMarker: String, endMarker: String): String? {
            val start = dayText.indexOf(startMarker, ignoreCase = true)
            if (start < 0) return null
            val end = dayText.indexOf(endMarker, start + startMarker.length, ignoreCase = true)
            if (end < 0) return null
            return dayText.substring(start, end)
        }

        val sections = listOf(
            section("Nom des départements en vigilance rouge", "Définition de la vigilance orange")
                ?.let { it to DepartmentVigilance.RED } ?: return null,
            section("Nom des départements en vigilance orange", "Définition de la vigilance jaune")
                ?.let { it to DepartmentVigilance.ORANGE } ?: return null,
            run {
                val start = dayText.indexOf("Nom des départements en vigilance jaune", ignoreCase = true)
                if (start < 0) return null
                val end = listOf(
                    dayText.indexOf("Définition de la vigilance verte", start, ignoreCase = true),
                    dayText.indexOf("Nom des départements en vigilance verte", start, ignoreCase = true),
                    dayText.indexOf("Votre vigilance en outre-mer", start, ignoreCase = true)
                ).filter { it >= 0 }.minOrNull() ?: dayText.length
                dayText.substring(start, end) to DepartmentVigilance.YELLOW
            }
        )
        val codePattern = Regex("\\(\\s*" + Regex.escape(departmentCode) + "\\s*\\)", RegexOption.IGNORE_CASE)
        val result = linkedMapOf<VigilancePhenomenon, DepartmentVigilance>()

        sections.forEach { (content, level) ->
            // Html.fromHtml can place the linked department name and phenomenon on separate lines.
            val lines = content.lines()
            val departmentLineIndex = lines.indexOfFirst { codePattern.containsMatchIn(it) }
            if (departmentLineIndex < 0) return@forEach
            val departmentLine = lines[departmentLineIndex]
            val codeMatch = codePattern.find(departmentLine) ?: return@forEach
            val sameLineNames = departmentLine.substring(codeMatch.range.last + 1).trim()
            val names = if (sameLineNames.isNotEmpty()) {
                sameLineNames
            } else {
                val nextLine = lines.drop(departmentLineIndex + 1)
                    .firstOrNull { it.trim().removePrefix("•").trim().isNotEmpty() }
                    ?.trim().orEmpty()
                if (nextLine.isEmpty() ||
                    Regex("\\([0-9]{2,3}|2A|2B\\)", RegexOption.IGNORE_CASE).containsMatchIn(nextLine)
                ) return null
                nextLine.removePrefix("•").trim()
            }.trimEnd('.', ';')
            if (names.isEmpty()) return null
            names.split(',').forEach { rawName ->
                val normalized = rawName.trim().lowercase(Locale.FRENCH)
                    .replace('é', 'e')
                    .replace('è', 'e')
                    .replace('ê', 'e')
                    .replace('à', 'a')
                    .replace('û', 'u')
                    .replace('î', 'i')
                val phenomenon = when (normalized) {
                    "vent", "vent violent" -> VigilancePhenomenon.WIND
                    "pluie-inondation" -> VigilancePhenomenon.RAIN_FLOOD
                    "orages" -> VigilancePhenomenon.THUNDERSTORMS
                    "crues", "inondation", "inondations" -> VigilancePhenomenon.FLOODS
                    "neige-verglas" -> VigilancePhenomenon.SNOW_ICE
                    "canicule" -> VigilancePhenomenon.HEATWAVE
                    "grand froid" -> VigilancePhenomenon.EXTREME_COLD
                    "avalanches" -> VigilancePhenomenon.AVALANCHES
                    "vagues-submersion" -> VigilancePhenomenon.COASTAL_FLOOD
                    else -> return null
                }
                val previous = result[phenomenon]
                if (previous == null || level.ordinal > previous.ordinal) {
                    result[phenomenon] = level
                }
            }
        }
        // The extracted phenomena must reproduce the official department maximum.
        // Otherwise the detail is incomplete and must not be presented as complete.
        if (result.isEmpty()) {
            return if (expectedDepartmentLevel == DepartmentVigilance.GREEN) emptyMap() else null
        }
        val extractedMaximum = result.values.maxByOrNull { it.ordinal }
        if (extractedMaximum != expectedDepartmentLevel) return null
        return result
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
            val departmentCodePattern = Regex("\\(([0-9]{2,3}|2A|2B)\\)", RegexOption.IGNORE_CASE)
            val redOrOrangeCodes = (red + "\\n" + orange)
                .let { source ->
                    departmentCodePattern.findAll(source)
                        .map { it.groupValues[1].uppercase(Locale.ROOT) }
                        .toSet()
                }
            // The official yellow total counts departments whose MAXIMUM daily
            // level is yellow. The phenomenon lists can also mention departments
            // already orange/red for another phenomenon, so exclude those overlaps.
            val listedYellowCount = departmentCodePattern.findAll(yellow)
                .map { it.groupValues[1].uppercase(Locale.ROOT) }
                .distinct()
                .count { it !in redOrOrangeCodes }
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
