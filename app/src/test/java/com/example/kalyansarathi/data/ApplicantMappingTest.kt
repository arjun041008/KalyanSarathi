/** Tests UserProfile.toApplicant(): every form option maps to the right rule-filter value. */
package com.example.kalyansarathi.data

import com.example.kalyansarathi.rag.ApplicantCategory
import com.example.kalyansarathi.rag.ApplicantGender
import com.example.kalyansarathi.rag.ApplicantOccupation
import com.example.kalyansarathi.rag.ApplicantResidence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApplicantMappingTest {
    private val base = UserProfile(state = "Kerala", age = 29)

    @Test fun everyGenderMapsToSameNamedValue() {
        for (g in Gender.entries) assertEquals(g.name, base.copy(gender = g).toApplicant().gender.name)
        assertEquals(ApplicantGender.entries.size, Gender.entries.size)
    }

    @Test fun everyCategoryMapsToSameNamedValue() {
        for (c in Category.entries) assertEquals(c.name, base.copy(category = c).toApplicant().category.name)
        assertEquals(ApplicantCategory.entries.size, Category.entries.size)
    }

    @Test fun everyOccupationMapsToSameNamedValue() {
        for (o in Occupation.entries) assertEquals(o.name, base.copy(occupation = o).toApplicant().occupation.name)
        assertEquals(ApplicantOccupation.entries.size, Occupation.entries.size)
    }

    @Test fun residenceMapping() {
        assertEquals(ApplicantResidence.RURAL, base.copy(livingArea = LivingArea.RURAL).toApplicant().residence)
        assertEquals(ApplicantResidence.URBAN, base.copy(livingArea = LivingArea.URBAN).toApplicant().residence)
    }

    @Test fun incomeBandBoundsAreCopied() {
        for (b in IncomeRange.entries) {
            val inc = base.copy(monthlyIncome = b).toApplicant().income
            assertEquals(b.minInr, inc.minInr)
            assertEquals(b.maxInr, inc.maxInr)
        }
        assertNull(base.copy(monthlyIncome = IncomeRange.MORE_THAN_50000).toApplicant().income.maxInr)
    }

    @Test fun scalarFieldsAndConditions() {
        val a = base.copy(isMinority = true).toApplicant(mapOf("widow" to true, "land_owner" to false))
        assertEquals("Kerala", a.state)
        assertEquals(29, a.age)
        assertEquals(true, a.minority)
        assertEquals(mapOf("widow" to true, "land_owner" to false), a.conditions)
        assertEquals(emptyMap<String, Boolean>(), base.toApplicant().conditions)
    }
}
