/** Tests FormState reducers, validation and profile round trips. */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.data.Category
import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.data.IncomeRange
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.data.LivingArea
import com.example.kalyansarathi.data.Occupation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormStateTest {

    private fun complete() = FormState()
        .withState("Bihar").withAge("34").withGender(Gender.FEMALE).withCategory(Category.OBC)
        .withIncome(IncomeRange.BETWEEN_10000_25000).withOccupation(Occupation.FARMER)
        .withLivingArea(LivingArea.RURAL).withMinority(false)

    @Test
    fun emptyFormReportsAllEightFieldsMissing() {
        val s = FormState()
        assertEquals(FormField.entries.toSet(), s.errors())
        assertEquals(FORM_FIELD_COUNT, FormField.entries.size)
        assertEquals(0, s.answeredCount())
        assertNull(s.toProfile(Language.ENGLISH))
    }

    @Test
    fun reducersAreImmutableAndRemoveOneErrorEach() {
        val start = FormState()
        val next = start.withGender(Gender.MALE)
        assertNull(start.gender)
        assertEquals(Gender.MALE, next.gender)
        assertFalse(FormField.GENDER in next.errors())
        assertEquals(1, next.answeredCount())
    }

    @Test
    fun completeFormHasNoErrorsAndBuildsProfile() {
        val s = complete()
        assertTrue(s.errors().isEmpty())
        assertEquals(FORM_FIELD_COUNT, s.answeredCount())
        val p = s.toProfile(Language.HINDI)!!
        assertEquals("Bihar", p.state)
        assertEquals(34, p.age)
        assertEquals(Gender.FEMALE, p.gender)
        assertEquals(Category.OBC, p.category)
        assertEquals(IncomeRange.BETWEEN_10000_25000, p.monthlyIncome)
        assertEquals(Occupation.FARMER, p.occupation)
        assertEquals(LivingArea.RURAL, p.livingArea)
        assertFalse(p.isMinority)
        assertEquals(Language.HINDI, p.preferredLanguage)
    }

    @Test
    fun minorityFalseCountsAsAnswered() {
        assertFalse(FormField.MINORITY in complete().withMinority(false).errors())
        assertTrue(FormField.MINORITY in complete().copy(minority = null).errors())
    }

    @Test
    fun unknownStateIsAnError() {
        assertTrue(FormField.STATE in complete().withState("Atlantis").errors())
        assertTrue(FormField.STATE in complete().withState("bihar").errors()) // canonical spelling only
    }

    @Test
    fun invalidAgeIsAnErrorAndBlocksProfile() {
        for (bad in listOf("", " ", "abc", "-5", "121", "12a", "3.5")) {
            val s = complete().withAge(bad)
            assertTrue("age '$bad'", FormField.AGE in s.errors())
            assertNull(s.toProfile(Language.ENGLISH))
        }
    }

    @Test
    fun overlongAgeStaysInvalidInsteadOfBeingCutIntoAnotherNumber() {
        assertEquals(null, parseAge(FormState().withAge("123456").ageText))
    }

    @Test
    fun fromProfileRoundTrips() {
        val p = complete().toProfile(Language.ENGLISH)!!
        val back = FormState.fromProfile(p)
        assertEquals(complete(), back)
        // toProfile stamps the current time, which can differ by a millisecond between the two calls.
        assertEquals(p.copy(timestamp = 0), back.toProfile(Language.ENGLISH)!!.copy(timestamp = 0))
    }

    @Test
    fun fromProfileDropsUnknownState() {
        val p = complete().toProfile(Language.ENGLISH)!!.copy(state = "Old Spelling")
        assertNull(FormState.fromProfile(p).state)
    }

    // ---- view model ----

    @Test
    fun submitIncompleteTurnsOnErrorsAndReturnsNull() {
        val vm = FormViewModel()
        assertFalse(vm.form.value.showErrors)
        assertNull(vm.submit(Language.ENGLISH))
        assertTrue(vm.form.value.showErrors)
    }

    @Test
    fun submitCompleteReturnsProfile() {
        val vm = FormViewModel()
        vm.setState("Delhi"); vm.setAge("40"); vm.setGender(Gender.OTHER); vm.setCategory(Category.GENERAL)
        vm.setIncome(IncomeRange.MORE_THAN_50000); vm.setOccupation(Occupation.SALARIED)
        vm.setLivingArea(LivingArea.URBAN); vm.setMinority(true)
        val p = vm.submit(Language.ENGLISH)
        assertNotNull(p)
        assertEquals("Delhi", p!!.state)
        assertTrue(p.isMinority)
    }

    @Test
    fun resetAndLoad() {
        val vm = FormViewModel()
        vm.load(complete().toProfile(Language.ENGLISH)!!)
        assertTrue(vm.form.value.errors().isEmpty())
        vm.reset()
        assertEquals(FormState(), vm.form.value)
    }
}
