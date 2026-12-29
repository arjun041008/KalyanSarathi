/** Tests the form option lists (36 states/UTs, every enum value listed, income buckets). */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.data.Category
import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.data.IncomeRange
import com.example.kalyansarathi.data.LivingArea
import com.example.kalyansarathi.data.Occupation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormOptionsTest {
    @Test fun thirtySixDistinctStatesAndUts() {
        assertEquals(36, FormOptions.STATES.size)
        assertEquals(36, FormOptions.STATES.toSet().size)
        for (s in listOf("Ladakh", "Lakshadweep", "Puducherry", "Delhi", "Jammu and Kashmir", "Chandigarh",
            "Andaman and Nicobar Islands", "Dadra and Nagar Haveli and Daman and Diu")) {
            assertTrue(s, s in FormOptions.STATES)
        }
    }

    @Test fun optionListsCoverEveryEnumValue() {
        assertEquals(Gender.entries.toSet(), FormOptions.GENDERS.toSet())
        assertEquals(Category.entries.toSet(), FormOptions.CATEGORIES.toSet())
        assertEquals(Occupation.entries.toSet(), FormOptions.OCCUPATIONS.toSet())
        assertEquals(LivingArea.entries.toSet(), FormOptions.LIVING_AREAS.toSet())
        assertEquals(IncomeRange.entries, FormOptions.INCOME_RANGES)
        assertEquals(FormOptions.OCCUPATIONS.size, FormOptions.OCCUPATIONS.toSet().size)
    }

    @Test fun incomeRangesAreTheOriginalMonthlyBucketsAsAnnualRanges() {
        // Contract v2 table: annual = monthly x 12; the filter uses the bucket's lowest annual value.
        val expected = listOf(0L to 59_999L, 60_000L to 120_000L, 120_000L to 300_000L, 300_000L to 600_000L, 600_000L to null)
        assertEquals(expected, IncomeRange.entries.map { it.minInr to it.maxInr })
        assertEquals(
            listOf("LESS_THAN_5000", "BETWEEN_5000_10000", "BETWEEN_10000_25000", "BETWEEN_25000_50000", "MORE_THAN_50000"),
            IncomeRange.entries.map { it.name }
        )
        assertNull(IncomeRange.entries.last().maxInr)
    }
}
