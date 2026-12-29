/** Tests card text clean-up (duplicate lines and benefits, developer notes). */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.data.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultsAndCardLinesTest {
    @Test fun repeatedEligibilityLinesAreRemoved() {
        val lines = listOf("Children below 18 who lost a parent", "children below 18 who lost a parent.", "Must be a resident")
        assertEquals(listOf("Children below 18 who lost a parent", "Must be a resident"), dedupeLines(lines))
        assertTrue(dedupeLines(listOf("", "  ")).isEmpty())
        assertEquals(2, dedupeLines(listOf("Income cap Rs 15,000", "Must be a senior citizen")).size)
    }

    @Test fun benefitRowsAreDeduped() {
        val rows = dedupeBenefitRows(listOf(
            BenefitRow("Walking sticks", "In kind"),
            BenefitRow("Wheelchairs", "In kind"),
            BenefitRow("Wheelchairs", ""),
            BenefitRow("", "In kind"),
            BenefitRow("", "₹10 · Cash"),
            BenefitRow("Free lamp", "Free lamp")
        ))
        assertEquals(listOf("Walking sticks" to "In kind", "Wheelchairs" to "", "" to "₹10 · Cash", "Free lamp" to ""), rows.map { it.text to it.chip })
    }

    @Test fun ageErrorShowsOnceAndClearsWhenValid() {
        val blank = FormState(showErrors = true)
        assertEquals(1, blank.visibleErrors().count { it == FormField.AGE })
        assertTrue(FormState().visibleErrors().isEmpty())
        val filled = blank.withAge("30")
        assertFalse(FormField.AGE in filled.visibleErrors())
        assertTrue(FormField.GENDER in filled.visibleErrors())
        assertFalse(FormField.GENDER in filled.withGender(com.example.kalyansarathi.data.Gender.FEMALE).visibleErrors())
    }

    @Test fun sameProfileIgnoresIdAndTimestamp() {
        val a = UserProfile(id = 1, timestamp = 5)
        assertTrue(a.sameAnswersAs(UserProfile(id = 9, timestamp = 99)))
        assertFalse(a.sameAnswersAs(UserProfile(age = 40)))
        // the display language is not an answer, so a language switch keeps the condition answers.
        assertTrue(a.sameAnswersAs(UserProfile(preferredLanguage = com.example.kalyansarathi.data.Language.HINDI)))
    }

    @Test fun internalNotesNeverReachTheCard() {
        assertEquals("Must be SC/ST and/or woman", userFacingLine("Must be SC/ST and/or woman (not encoded because categories are alternatives)"))
        assertEquals(null, userFacingLine("(not encoded because it is complicated)"))
        assertEquals(null, userFacingLine("Note: Not Encoded yet"))
        assertEquals("Age 18+", userFacingLine("Age 18+"))
        assertEquals(listOf("Must be a resident"), dedupeLines(listOf("(not encoded because x)", "Must be a resident")))
    }
}
