/** Tests the form and conditional-question progress values. */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.data.Category
import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.data.IncomeRange
import com.example.kalyansarathi.data.LivingArea
import com.example.kalyansarathi.data.Occupation
import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressTest {
    private fun full() = FormState().withState("Bihar").withAge("34").withGender(Gender.FEMALE)
        .withCategory(Category.OBC).withIncome(IncomeRange.BETWEEN_10000_25000).withOccupation(Occupation.FARMER)
        .withLivingArea(LivingArea.RURAL).withMinority(false)

    @Test fun formProgressCountsAnsweredOverEight() {
        assertEquals(Progress(0, 8), formProgress(FormState()))
        assertEquals(Progress(1, 8), formProgress(FormState().withAge("40")))
        assertEquals(Progress(8, 8), formProgress(full()))
    }

    @Test fun invalidAgeDoesNotCount() {
        assertEquals(0, formProgress(FormState().withAge("abc")).done)
        assertEquals(0, formProgress(FormState().withAge("150")).done)
    }

    @Test fun editingBackLowersTheCount() {
        assertEquals(7, formProgress(full().withAge("")).done)
    }

    @Test fun conditionsHaveTheirOwnCount() {
        assertEquals(Progress(1, 4), conditionsProgress(0, 4))
        assertEquals(Progress(2, 4), conditionsProgress(1, 4))
        assertEquals(Progress(4, 4), conditionsProgress(3, 4))
    }

    @Test fun noConditionsIsEmpty() {
        assertEquals(Progress(0, 0), conditionsProgress(0, 0))
    }

    @Test fun neverExceedsOneHundredPercent() {
        assertEquals(Progress(5, 5), progressOf(9, 5))
        assertEquals(1f, conditionsProgress(7, 3).fraction, 0f)
        assertEquals(0f, progressOf(-2, 8).fraction, 0f)
        assertEquals(0f, progressOf(3, 0).fraction, 0f)
        assertEquals(0.5f, progressOf(4, 8).fraction, 0f)
    }
}
