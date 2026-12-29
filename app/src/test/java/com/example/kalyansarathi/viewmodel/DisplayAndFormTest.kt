/** Tests display helpers (₹ sign, lead benefit by gender) and when the form asks before discarding answers. */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.rag.Benefit
import com.example.kalyansarathi.rag.Fact
import com.example.kalyansarathi.rag.testScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DisplayAndFormTest {
    // stored "Rs" amounts are shown with ₹ (the scheme object itself is not changed).
    @Test fun storedTextIsShownWithTheRupeeSign() {
        val s = testScheme("a").copy(
            benefits = listOf(Benefit("Rs 6,000 a year", "q")),
            eligibility_text = listOf(Fact("Income up to Rs 8 lakh", "q")),
            documents = listOf(Fact("Income certificate", "q"))
        )
        val shown = s.withRupeeSign()
        assertEquals("₹6,000 a year", shown.benefits[0].text)
        assertEquals("Income up to ₹8 lakh", shown.eligibility_text[0].text)
        assertEquals("Income certificate", shown.documents[0].text)
        assertEquals("Rs 6,000 a year", s.benefits[0].text)
    }

    // the card leads with the benefit for the user's gender when the benefits differ by gender.
    @Test fun headlineBenefitMatchesGender() {
        val lines = listOf("Male students: 50% of the fee", "Female students: 75% of the fee")
        assertEquals(1, headlineBenefitIndex(lines, Gender.FEMALE))
        assertEquals(0, headlineBenefitIndex(lines, Gender.MALE))
        assertEquals(0, headlineBenefitIndex(lines, null))
        assertEquals(0, headlineBenefitIndex(listOf("₹6,000 a year", "Women get priority"), Gender.MALE))
        assertEquals(0, headlineBenefitIndex(listOf("Boys: ₹500", "Girls: ₹700"), Gender.OTHER))
        assertEquals(2, headlineBenefitIndex(listOf("Boys: ₹500", "Boys hostel", "All students: books"), Gender.FEMALE))
    }

    // no "discard?" question once these answers were searched (and saved).
    @Test fun discardIsAskedOnlyForUnsearchedAnswers() {
        val filled = FormState().withState("Bihar").withAge("30").withGender(Gender.FEMALE)
            .withCategory(com.example.kalyansarathi.data.Category.SC).withIncome(com.example.kalyansarathi.data.IncomeRange.LESS_THAN_5000)
            .withOccupation(com.example.kalyansarathi.data.Occupation.FARMER).withLivingArea(com.example.kalyansarathi.data.LivingArea.RURAL)
            .withMinority(false)
        assertFalse(FormState().needsDiscardConfirm())
        assertTrue(filled.needsDiscardConfirm())
        val searched = filled.copy(searched = filled.toProfile(Language.HINDI))
        assertFalse(searched.needsDiscardConfirm())
        assertTrue(searched.withAge("31").needsDiscardConfirm())
    }
}
