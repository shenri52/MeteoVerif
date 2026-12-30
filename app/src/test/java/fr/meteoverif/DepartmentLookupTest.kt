package fr.meteoverif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DepartmentLookupTest {
    @Test
    fun parsesMetropolitanDepartmentCode() {
        assertEquals("52", DepartmentLookup.parseDepartmentCode("""[{"code":"52250","codeDepartement":"52"}]"""))
    }

    @Test
    fun parsesCorsicanDepartmentCodes() {
        assertEquals("2A", DepartmentLookup.parseDepartmentCode("""[{"code":"2A004","codeDepartement":"2A"}]"""))
        assertEquals("2B", DepartmentLookup.parseDepartmentCode("""[{"code":"2B033","codeDepartement":"2B"}]"""))
    }

    @Test
    fun parsesOverseasDepartmentCode() {
        assertEquals("971", DepartmentLookup.parseDepartmentCode("""[{"code":"97105","codeDepartement":"971"}]"""))
    }

    @Test
    fun parsesDepartmentNamesWithoutLosingAccentsOrHyphens() {
        assertEquals("Haute-Marne", DepartmentLookup.parseDepartmentName("""{"nom":"Haute-Marne"}"""))
        assertEquals("Côtes-d'Armor", DepartmentLookup.parseDepartmentName("""{"nom":"Côtes-d'Armor"}"""))
        assertNull(DepartmentLookup.parseDepartmentName("""{"name":"Haute-Marne"}"""))
    }

    @Test
    fun createsDepartmentPageSlugsFromOfficialNames() {
        assertEquals("haute-marne", DepartmentLookup.parseDepartmentPageSlug("""{"nom":"Haute-Marne"}"""))
        assertEquals("cotes-d-armor", DepartmentLookup.parseDepartmentPageSlug("""{"nom":"Côtes-d'Armor"}"""))
        assertEquals("val-d-oise", DepartmentLookup.parseDepartmentPageSlug("""{"nom":"Val-d’Oise"}"""))
    }


    @Test
    fun buildsDepartmentVigilanceUrlWhenSlugIsMissing() {
        assertEquals(
            "https://vigilance.meteofrance.fr/fr/widget-vigilance/vigilance-departement/52",
            DepartmentLookup.departmentPageUrl("52", null, false)
        )
        assertEquals(
            "https://vigilance.meteofrance.fr/fr/widget-vigilance/vigilance-departement/2A",
            DepartmentLookup.departmentPageUrl("2A", null, true)
        )
    }

    @Test
    fun prefersDepartmentSlugWhenAvailable() {
        assertEquals(
            "https://vigilance.meteofrance.fr/fr/haute-marne",
            DepartmentLookup.departmentPageUrl("52", "haute-marne", false)
        )
        assertEquals(
            "https://vigilance.meteofrance.fr/fr/haute-marne/demain",
            DepartmentLookup.departmentPageUrl("52", "haute-marne", true)
        )
    }

    @Test
    fun rejectsMissingOrInvalidDepartmentCode() {
        assertNull(DepartmentLookup.parseDepartmentCode("[]"))
        assertNull(DepartmentLookup.parseDepartmentCode("""[{"code":"99999","codeDepartement":"XX"}]"""))
    }
}
