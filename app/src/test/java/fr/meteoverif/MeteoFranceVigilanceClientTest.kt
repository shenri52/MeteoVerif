package fr.meteoverif

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MeteoFranceVigilanceClientTest {
    private fun page(
        redToday: String = "",
        orangeToday: String = "",
        yellowToday: String = "",
        redTomorrow: String = "",
        yellowTomorrow: String = ""
    ): String {
        val todayYellowCount = yellowToday.lineSequence().count { it.contains("(") }
        val tomorrowYellowCount = yellowTomorrow.lineSequence().count { it.contains("(") }
        fun countLabel(count: Int) = "$count ${if (count == 1) "département" else "départements"} en Jaune"
        return """
            Vigilance météo et crues pour Samedi 26 décembre
            Définition de la vigilance rouge
            Nom des départements en vigilance rouge:
            $redToday
            Définition de la vigilance orange
            Nom des départements en vigilance orange:
            $orangeToday
            ${countLabel(todayYellowCount)}
            Définition de la vigilance jaune
            Nom des départements en vigilance jaune:
            $yellowToday
            Vigilance météo et crues pour Dimanche 27 décembre
            Définition de la vigilance rouge
            Nom des départements en vigilance rouge:
            $redTomorrow
            Définition de la vigilance orange
            Nom des départements en vigilance orange:
            ${countLabel(tomorrowYellowCount)}
            Définition de la vigilance jaune
            Nom des départements en vigilance jaune:
            $yellowTomorrow
        """.trimIndent()
    }

    @Test
    fun returnsRedWhenDepartmentIsInCurrentRedList() {
        assertEquals(
            DepartmentVigilance.RED,
            MeteoFranceVigilanceClient.parseCurrentDayLevel(page(redToday = "Haute-Marne (52)"), "52", LocalDate.of(2026, 12, 26))
        )
    }

    @Test
    fun returnsOrangeWhenDepartmentIsInCurrentOrangeList() {
        assertEquals(
            DepartmentVigilance.ORANGE,
            MeteoFranceVigilanceClient.parseCurrentDayLevel(page(orangeToday = "Haute-Marne (52)"), "52", LocalDate.of(2026, 12, 26))
        )
    }

    @Test
    fun incompleteRedSectionCannotTurnAYellowDepartmentIntoRed() {
        val malformed = page(yellowToday = "Haute-Marne (52)")
            .replace("Définition de la vigilance orange", "Section orange manquante")
        assertNull(
            MeteoFranceVigilanceClient.parseCurrentDayLevel(
                malformed, "52", LocalDate.of(2026, 12, 26)
            )
        )
    }

    @Test
    fun incompleteOrangeSectionCannotCreateAnOrangeAlert() {
        val malformed = page(orangeToday = "Haute-Marne (52)")
            .replace("Définition de la vigilance jaune", "Section jaune manquante")
        assertNull(
            MeteoFranceVigilanceClient.parseCurrentDayLevel(
                malformed, "52", LocalDate.of(2026, 12, 26)
            )
        )
    }

    @Test
    fun returnsYellowWhenDepartmentIsInCurrentYellowList() {
        assertEquals(
            DepartmentVigilance.YELLOW,
            MeteoFranceVigilanceClient.parseCurrentDayLevel(page(yellowToday = "Haute-Marne (52)"), "52", LocalDate.of(2026, 12, 26))
        )
    }

    @Test
    fun ignoresTomorrowAndReturnsGreenWhenCurrentDayHasNoAlert() {
        assertEquals(
            DepartmentVigilance.GREEN,
            MeteoFranceVigilanceClient.parseCurrentDayLevel(
                page(redTomorrow = "Ariège (09)", yellowTomorrow = "Haute-Marne (52)"),
                "52",
                LocalDate.of(2026, 12, 26)
            )
        )
    }

    @Test
    fun doesNotInferGreenForOverseasDepartmentsOutsideTheMainlandLists() {
        assertNull(MeteoFranceVigilanceClient.parseCurrentDayLevel(page(), "974", LocalDate.of(2026, 12, 26)))
    }

    @Test
    fun selectsTodayAndTomorrowBulletinsByDateEvenWhenPageOrderIsReversed() {
        val source = page(yellowTomorrow = "Haute-Marne (52)")
        val marker = "Vigilance météo et crues pour "
        val blocks = source.split(marker).drop(1)
        val reversed = marker + blocks[1] + "\n" + marker + blocks[0]
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            reversed, "52", LocalDate.of(2026, 12, 26)
        )
        assertEquals(DepartmentVigilance.GREEN, levels?.today)
        assertEquals(DepartmentVigilance.YELLOW, levels?.tomorrow)
    }

    @Test
    fun lastValidVigilanceReadingRemainsUsableForSixHoursOnly() {
        val now = 1_800_000_000_000L
        assertEquals(true, isVigilanceReadingUsable(now - 6L * 60L * 60L * 1000L, now))
        assertEquals(true, isVigilanceReadingUsable(now - 15L * 60L * 1000L, now))
        assertEquals(false, isVigilanceReadingUsable(now - 6L * 60L * 60L * 1000L - 1L, now))
        assertEquals(false, isVigilanceReadingUsable(now + 1L, now))
    }

    @Test
    fun returnsNullWhenPageCannotBeReliablyParsed() {
        assertNull(MeteoFranceVigilanceClient.parseCurrentDayLevel("Page indisponible", "52", LocalDate.of(2026, 12, 26)))
        assertNull(MeteoFranceVigilanceClient.parseCurrentDayLevel(page(), "XX", LocalDate.of(2026, 12, 26)))
    }
    @Test
    fun missingEmptyYellowListDoesNotHideAnOfficialRedAlert() {
        val noYellowList = page(redToday = "Haute-Marne (52)")
            .replace("Nom des départements en vigilance jaune:", "Liste jaune indisponible")
        assertEquals(
            DepartmentVigilance.RED,
            MeteoFranceVigilanceClient.parseCurrentDayLevel(
                noYellowList, "52", LocalDate.of(2026, 12, 26)
            )
        )
    }

    @Test
    fun missingEmptyYellowListDoesNotHideAnOfficialOrangeAlert() {
        val noYellowList = page(orangeToday = "Haute-Marne (52)")
            .replace("Nom des départements en vigilance jaune:", "Liste jaune indisponible")
        assertEquals(
            DepartmentVigilance.ORANGE,
            MeteoFranceVigilanceClient.parseCurrentDayLevel(
                noYellowList, "52", LocalDate.of(2026, 12, 26)
            )
        )
    }

    @Test
    fun confirmedRedAlertIsNotHiddenByAnInconsistentYellowListCount() {
        val inconsistent = page(redToday = "Haute-Marne (52)")
            .replace("0 départements en Jaune", "1 département en Jaune")
        assertEquals(
            DepartmentVigilance.RED,
            MeteoFranceVigilanceClient.parseCurrentDayLevel(
                inconsistent, "52", LocalDate.of(2026, 12, 26)
            )
        )
    }

    @Test
    fun parsesTodayAndTomorrowIndependently() {
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            page(redToday = "Haute-Marne (52)", yellowTomorrow = "Haute-Marne (52)"),
            "52", LocalDate.of(2026, 12, 26)
        )
        assertEquals(DepartmentVigilance.RED, levels?.today)
        assertEquals(DepartmentVigilance.YELLOW, levels?.tomorrow)
    }

    @Test
    fun doesNotCopyTodaysVigilanceIntoTomorrow() {
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            page(redToday = "Haute-Marne (52)"),
            "52", LocalDate.of(2026, 12, 26)
        )
        assertEquals(DepartmentVigilance.RED, levels?.today)
        assertEquals(DepartmentVigilance.GREEN, levels?.tomorrow)
    }

    @Test
    fun missingTomorrowBulletinRemainsUnknown() {
        val todayOnly = page().substringBefore("Vigilance météo et crues pour Dimanche")
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(todayOnly, "52", LocalDate.of(2026, 12, 26))
        assertEquals(DepartmentVigilance.GREEN, levels?.today)
        assertNull(levels?.tomorrow)
    }

    @Test
    fun rejectsBulletinsWhoseHeadingDateDoesNotMatchTheExpectedDay() {
        val stalePage = page().replace("Samedi 26 décembre", "Vendredi 25 décembre")
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            stalePage, "52", LocalDate.of(2026, 12, 26)
        )
        assertNull(levels?.today)
        assertEquals(DepartmentVigilance.GREEN, levels?.tomorrow)
    }

    @Test
    fun missingYellowDepartmentListDoesNotDefaultToGreenWhenCountIsNonzero() {
        val malformed = page(yellowTomorrow = "Bouches-du-Rhône (13)")
            .replace("Nom des départements en vigilance jaune:", "Liste jaune indisponible")
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            malformed, "52", LocalDate.of(2026, 12, 26)
        )
        assertNull(levels?.tomorrow)
    }

    @Test
    fun parsesAisneDepartmentTwoAndKeepsBothGreenDaysWhenItIsAbsentFromLists() {
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            page(), "02", LocalDate.of(2026, 12, 26)
        )
        assertEquals(DepartmentVigilance.GREEN, levels?.today)
        assertEquals(DepartmentVigilance.GREEN, levels?.tomorrow)
    }

    @Test
    fun departmentTwoIsYellowOnlyWhenItAppearsInTheExactYellowList() {
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            page(yellowToday = "Aisne (02)"), "02", LocalDate.of(2026, 12, 26)
        )
        assertEquals(DepartmentVigilance.YELLOW, levels?.today)
        assertEquals(DepartmentVigilance.GREEN, levels?.tomorrow)
    }

    @Test
    fun unrelatedDepartmentMentionAfterYellowListDoesNotCreateFalseYellowAlert() {
        val pageWithUnrelatedMention = page(
            yellowTomorrow = "Bouches-du-Rhône (13)\nVaucluse (84)"
        ) + "\nVotre vigilance en outre-mer\nInformation sans rapport : Haute-Marne (52)"
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            pageWithUnrelatedMention, "52", LocalDate.of(2026, 12, 26)
        )
        assertEquals(DepartmentVigilance.GREEN, levels?.tomorrow)
    }

    @Test
    fun validatesTomorrowAcrossTheYearBoundary() {
        val yearEndPage = page()
            .replace("Samedi 26 décembre", "Jeudi 31 décembre")
            .replace("Dimanche 27 décembre", "Vendredi 1 janvier")
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            yearEndPage, "52", LocalDate.of(2026, 12, 31)
        )
        assertEquals(DepartmentVigilance.GREEN, levels?.today)
        assertEquals(DepartmentVigilance.GREEN, levels?.tomorrow)
    }


    @Test
    fun yellowCountIgnoresDepartmentsAlsoListedOrangeForAnotherPhenomenon() {
        val overlapping = page(
            orangeToday = "Aisne (02)",
            yellowToday = "Aisne (02)\nHaute-Marne (52)"
        ).replace("2 départements en Jaune", "1 département en Jaune")
        assertEquals(DepartmentVigilance.YELLOW,
            MeteoFranceVigilanceClient.parseCurrentDayLevel(overlapping, "52", LocalDate.of(2026, 12, 26)))
        assertEquals(DepartmentVigilance.ORANGE,
            MeteoFranceVigilanceClient.parseCurrentDayLevel(overlapping, "02", LocalDate.of(2026, 12, 26)))
    }

    @Test
    fun yellowCountIgnoresDepartmentsAlsoListedRedForAnotherPhenomenon() {
        val overlapping = page(
            redToday = "Aisne (02)",
            yellowToday = "Aisne (02)\nHaute-Marne (52)"
        ).replace("2 départements en Jaune", "1 département en Jaune")
        assertEquals(DepartmentVigilance.YELLOW,
            MeteoFranceVigilanceClient.parseCurrentDayLevel(overlapping, "52", LocalDate.of(2026, 12, 26)))
        assertEquals(DepartmentVigilance.RED,
            MeteoFranceVigilanceClient.parseCurrentDayLevel(overlapping, "02", LocalDate.of(2026, 12, 26)))
    }

    @Test
    fun genuinelyInconsistentYellowCountRemainsUnavailable() {
        val inconsistent = page(yellowToday = "Haute-Marne (52)")
            .replace("1 département en Jaune", "2 départements en Jaune")
        assertNull(MeteoFranceVigilanceClient.parseCurrentDayLevel(
            inconsistent, "52", LocalDate.of(2026, 12, 26)))
    }


    @Test
    fun extractsEachPhenomenonAtItsOwnVigilanceLevel() {
        val bulletin = page(
            orangeToday = "Aisne (02)Vent",
            yellowToday = "Aisne (02)Crues\nHaute-Marne (52)Pluie-inondation",
            yellowTomorrow = "Aisne (02)Neige-verglas"
        ).replace("2 départements en Jaune", "1 département en Jaune")
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            bulletin, "02", LocalDate.of(2026, 12, 26)
        )

        assertEquals(DepartmentVigilance.ORANGE, levels?.today)
        assertEquals(
            mapOf(
                VigilancePhenomenon.WIND to DepartmentVigilance.ORANGE,
                VigilancePhenomenon.FLOODS to DepartmentVigilance.YELLOW
            ),
            levels?.todayPhenomena
        )
        assertEquals(
            mapOf(VigilancePhenomenon.SNOW_ICE to DepartmentVigilance.YELLOW),
            levels?.tomorrowPhenomena
        )
    }

    @Test
    fun extractsPhenomenaWhenAccessibleTextSeparatesDepartmentLinkAndPhenomenon() {
        val bulletin = page(
            orangeToday = "• Aisne (02)\\nVent",
            yellowToday = "• Aisne (02)\\nCrues\\n• Haute-Marne (52)\\nPluie-inondation"
        ).replace("2 départements en Jaune", "1 département en Jaune")
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            bulletin, "02", LocalDate.of(2026, 12, 26)
        )

        assertEquals(DepartmentVigilance.ORANGE, levels?.today)
        assertEquals(
            mapOf(
                VigilancePhenomenon.WIND to DepartmentVigilance.ORANGE,
                VigilancePhenomenon.FLOODS to DepartmentVigilance.YELLOW
            ),
            levels?.todayPhenomena
        )
    }
    @Test
    fun emptyPhenomenonMapIsValidWhenDepartmentHasNoAlert() {
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            page(), "02", LocalDate.of(2026, 12, 26)
        )
        assertEquals(emptyMap<VigilancePhenomenon, DepartmentVigilance>(), levels?.todayPhenomena)
        assertEquals(emptyMap<VigilancePhenomenon, DepartmentVigilance>(), levels?.tomorrowPhenomena)
    }

    @Test
    fun unknownPhenomenonDoesNotProduceAnIncompletePhenomenonSnapshot() {
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            page(orangeToday = "Aisne (02)Vent, Phénomène inconnu"),
            "02", LocalDate.of(2026, 12, 26)
        )
        assertEquals(DepartmentVigilance.ORANGE, levels?.today)
        assertNull(levels?.todayPhenomena)
    }


    @Test
    fun recognizesAllNineOfficialPhenomenaLabels() {
        val bulletin = page(
            redToday = "Aisne (02)Canicule",
            orangeToday = "Aisne (02)Vent, Pluie-inondation, Orages, Neige-verglas, Avalanches, Vagues-submersion",
            yellowToday = "Aisne (02)Crues, Grand froid"
        ).replace("1 département en Jaune", "0 départements en Jaune")
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            bulletin, "02", LocalDate.of(2026, 12, 26)
        )

        assertEquals(DepartmentVigilance.RED, levels?.today)
        assertEquals(
            mapOf(
                VigilancePhenomenon.WIND to DepartmentVigilance.ORANGE,
                VigilancePhenomenon.RAIN_FLOOD to DepartmentVigilance.ORANGE,
                VigilancePhenomenon.THUNDERSTORMS to DepartmentVigilance.ORANGE,
                VigilancePhenomenon.FLOODS to DepartmentVigilance.YELLOW,
                VigilancePhenomenon.SNOW_ICE to DepartmentVigilance.ORANGE,
                VigilancePhenomenon.HEATWAVE to DepartmentVigilance.RED,
                VigilancePhenomenon.EXTREME_COLD to DepartmentVigilance.YELLOW,
                VigilancePhenomenon.AVALANCHES to DepartmentVigilance.ORANGE,
                VigilancePhenomenon.COASTAL_FLOOD to DepartmentVigilance.ORANGE
            ),
            levels?.todayPhenomena
        )
    }


    @Test
    fun recognizesTomorrowWhenItsDateWrapsToTheNextTextLine() {
        val bulletin = page(yellowTomorrow = "Haute-Marne (52)Crues")
            .replace(
                "Vigilance météo et crues pour Dimanche 27 décembre",
                "Vigilance météo et crues pour\nDimanche 27 décembre"
            )
        val levels = MeteoFranceVigilanceClient.parseCurrentAndNextDayLevels(
            bulletin, "52", LocalDate.of(2026, 12, 26)
        )

        assertEquals(DepartmentVigilance.YELLOW, levels?.tomorrow)
        assertEquals(
            mapOf(VigilancePhenomenon.FLOODS to DepartmentVigilance.YELLOW),
            levels?.tomorrowPhenomena
        )
    }

}
