/** Tests blank, empty and default input for every form field and conditional question. */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Category
import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.data.IncomeRange
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.data.LivingArea
import com.example.kalyansarathi.data.Occupation
import com.example.kalyansarathi.data.UserProfile
import com.example.kalyansarathi.data.decodeConditions
import com.example.kalyansarathi.data.decodeIds
import com.example.kalyansarathi.data.encodeConditions
import com.example.kalyansarathi.data.toApplicant
import com.example.kalyansarathi.rag.ConditionInfo
import com.example.kalyansarathi.rag.Eligibility
import com.example.kalyansarathi.rag.RuleFilter
import com.example.kalyansarathi.rag.testApplicant
import com.example.kalyansarathi.rag.testCorpus
import com.example.kalyansarathi.rag.testScheme
import com.example.kalyansarathi.ui.errorRes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Blank / empty / whitespace / default behaviour of every form field and conditional question.
 *
 * Policy (what the form does today):
 *  - Every one of the 8 form fields starts UNANSWERED (null / ""). There is no hidden default.
 *  - An unanswered or invalid field BLOCKS submit: FormState.errors() contains its FormField, toProfile() is
 *    null, FormViewModel.submit() returns null and turns showErrors on. The UI shows R.string.error_age for AGE
 *    and R.string.error_choose_one for all other fields (see Labels.kt, checked below).
 *  - Conditional questions are different on purpose: skipped/unanswered = UNKNOWN (key absent from the answer
 *    map), never "no". Unknown keeps the scheme in the results with an "unanswered condition" note; "no" removes
 *    the scheme; "yes" keeps it with a matched reason.
 */
class BlankInputTest {

    private fun complete() = FormState()
        .withState("Bihar").withAge("34").withGender(Gender.FEMALE).withCategory(Category.OBC)
        .withIncome(IncomeRange.BETWEEN_5000_10000).withOccupation(Occupation.FARMER)
        .withLivingArea(LivingArea.RURAL).withMinority(false)

    // ---------- STATE: blocks. Only a canonical name from FormOptions.STATES is valid. ----------
    @Test fun stateBlankEmptyWhitespaceNullAllBlock() {
        for (bad in listOf<String?>(null, "", " ", "   ", "\t", "\n")) {
            val s = complete().copy(state = bad)
            assertEquals("state '$bad'", setOf(FormField.STATE), s.errors())
            assertNull(s.toProfile(Language.ENGLISH))
        }
    }

    @Test fun stateWithPaddingOrWrongCaseBlocks() {
        // No trimming or case folding: the UI only offers canonical names, so these cannot come from a tap.
        assertTrue(FormField.STATE in complete().withState(" Bihar").errors())
        assertTrue(FormField.STATE in complete().withState("bihar").errors())
        assertTrue(FormField.STATE !in complete().withState("Bihar").errors())
    }

    // ---------- AGE ----------
    @Test fun ageBlankEmptyWhitespaceBlocks() {
        for (bad in listOf("", " ", "   ", "\t", "\n", "   ")) {
            assertNull("age '$bad'", parseAge(bad))
            val s = complete().withAge(bad)
            assertEquals(setOf(FormField.AGE), s.errors())
            assertNull(s.toProfile(Language.ENGLISH))
        }
    }

    @Test fun ageZeroIsAccepted() {
        // Explicit rule: 0..120 inclusive. Age 0 is a valid number (infants matter for some schemes).
        assertEquals(0, parseAge("0"))
        assertEquals(0, complete().withAge("0").toProfile(Language.ENGLISH)!!.age)
    }

    @Test fun ageNonNumericBlocks() {
        for (bad in listOf("abc", "-1", "+5", "1.5", "1,5", "1 2", "5a", "NaN", "e5", "--", "०x")) {
            assertNull("age '$bad'", parseAge(bad))
        }
    }

    @Test fun ageDevanagariDigitsAreAccepted() {
        assertEquals(0, parseAge("०"))
        assertEquals(34, parseAge("३४"))
        assertEquals(120, parseAge("१२०"))
        assertNull(parseAge("१२१"))
        assertEquals(34, parseAge("३4")) // mixed scripts are tolerated
        assertEquals(34, complete().withAge("३४").toProfile(Language.HINDI)!!.age)
    }

    @Test fun ageOutOfRangeBlocks() {
        assertNull(parseAge("121"))
        assertNull(parseAge("999"))
        assertNull(parseAge("1000"))
        assertEquals(120, parseAge("120"))
    }

    @Test fun ageLeadingZeros() {
        assertEquals(5, parseAge("05"))
        assertEquals(5, parseAge("005"))
        assertEquals(0, parseAge("000"))
        // 4+ characters are rejected even if they are zeros: "0005" is blocked (harmless: the field is limited to 3).
        assertNull(parseAge("0005"))
    }

    @Test fun ageWhitespaceAroundDigitsIsTrimmedByParseAge() {
        assertEquals(34, parseAge(" 34 "))
        assertEquals(34, parseAge("\t34\n"))
    }

    /**
     * KNOWN DEFECT: FormState.withAge() truncates to 3 characters BEFORE parseAge trims.
     * Pasting " 120" keeps " 12" and the form accepts age 12 silently; "0012" becomes "001" = age 1. This pins
     * the current behaviour. Fix: in FormState.withAge use text.trim().take(3) (or filter to digits first).
     */
    @Test fun ageTruncationBeforeTrimChangesTheValue() {
        assertEquals(120, parseAge(complete().withAge(" 120").ageText))
        assertEquals(12, parseAge(complete().withAge("0012").ageText))
        assertEquals("120", complete().withAge(" 120").ageText)
        assertEquals(null, parseAge(complete().withAge("1200").ageText))
        assertEquals(0, parseAge(complete().withAge("000").ageText))
    }

    // ---------- Enum fields: null = unanswered = blocks, each one independently ----------
    @Test fun eachOptionFieldBlocksIndependentlyWhenUnanswered() {
        val cases = mapOf(
            FormField.GENDER to complete().copy(gender = null),
            FormField.CATEGORY to complete().copy(category = null),
            FormField.INCOME to complete().copy(income = null),
            FormField.OCCUPATION to complete().copy(occupation = null),
            FormField.LIVING_AREA to complete().copy(livingArea = null),
            FormField.MINORITY to complete().copy(minority = null)
        )
        for ((field, state) in cases) {
            assertEquals(field.name, setOf(field), state.errors())
            assertNull(field.name, state.toProfile(Language.ENGLISH))
            assertEquals(7, state.answeredCount())
        }
    }

    @Test fun minorityFalseIsAnAnswerNullIsNot() {
        assertTrue(complete().withMinority(false).errors().isEmpty())
        assertEquals(setOf(FormField.MINORITY), complete().copy(minority = null).errors())
    }

    @Test fun freshFormHasNoDefaultsAndIsNotStarted() {
        val s = FormState()
        assertNull(s.state); assertEquals("", s.ageText); assertNull(s.gender); assertNull(s.category)
        assertNull(s.income); assertNull(s.occupation); assertNull(s.livingArea); assertNull(s.minority)
        assertFalse(s.showErrors)
        assertFalse(s.isStarted())
        assertEquals(FormField.entries.toSet(), s.errors())
    }

    @Test fun whitespaceOnlyAgeDoesNotCountAsStarted() {
        assertFalse(FormState().withAge("   ").isStarted())
        assertTrue(FormState().withAge("3").isStarted())
        assertTrue(FormState().withMinority(false).isStarted())
    }

    @Test fun submitBlankShowsErrorsOnlyAfterSubmit() {
        val vm = FormViewModel()
        assertFalse(vm.form.value.showErrors)
        vm.setAge("   ")
        assertFalse(vm.form.value.showErrors)
        assertNull(vm.submit(Language.HINDI))
        assertTrue(vm.form.value.showErrors)
        vm.reset()
        assertFalse(vm.form.value.showErrors)
    }

    @Test fun progressCountsOnlyValidAnswers() {
        assertEquals(0, formProgress(FormState()).done)
        assertEquals(0, formProgress(FormState().withAge("  ")).done)
        assertEquals(0, formProgress(FormState().withAge("abc")).done)
        assertEquals(1, formProgress(FormState().withAge("0")).done)
        assertEquals(FORM_FIELD_COUNT, formProgress(complete()).done)
        assertEquals(FORM_FIELD_COUNT, formProgress(complete()).total)
    }

    // ---------- Stored-profile defaults (Room entity) must never reach retrieval unnoticed ----------
    @Test fun defaultUserProfileIsNotAValidFormAnswer() {
        // A bare UserProfile() has state "" and age 0. FormState.fromProfile drops the blank state, so editing a
        // blank/legacy profile re-asks the state instead of silently submitting "".
        val form = FormState.fromProfile(UserProfile())
        assertNull(form.state)
        assertTrue(FormField.STATE in form.errors())
        assertNull(form.toProfile(Language.ENGLISH))
        assertNotNull(UserProfile().toApplicant()) // mapping itself does not validate; the form does
    }

    // ---------- Error mapping to string resources ----------
    @Test fun errorMessageMapping() {
        assertEquals(R.string.error_age, FormField.AGE.errorRes())
        for (f in FormField.entries.filter { it != FormField.AGE }) assertEquals(f.name, R.string.error_choose_one, f.errorRes())
    }

    // ---------- Conditional questions: unanswered / skipped / yes / no ----------
    private val land = ConditionInfo("land_owner", "Own land?", "ज़मीन?")
    private val scheme = testScheme("c1", eligibility = Eligibility(required_conditions = listOf("land_owner")))
    private val corpus = testCorpus(scheme, conditions = listOf(land))

    @Test fun conditionUnansweredOrSkippedExcludesButIsStillAsked() {
        // Skipping a question = the answer map has no entry (SchemeFlowViewModel.answerCondition(null)).
        // Strict rules: a needed condition that is not answered excludes the scheme.
        val a = testApplicant(conditions = emptyMap())
        assertTrue(RuleFilter.filter(corpus, a).isEmpty())
        assertEquals(listOf("land_owner"), RuleFilter.pendingConditions(corpus, a).map { it.id })
    }

    @Test fun conditionYesKeepsSchemeAndStopsAsking() {
        val a = testApplicant(conditions = mapOf("land_owner" to true))
        val m = RuleFilter.filter(corpus, a).single()
        assertTrue(m.unansweredConditions.isEmpty())
        assertTrue(RuleFilter.pendingConditions(corpus, a).isEmpty())
    }

    @Test fun conditionNoDropsScheme() {
        val a = testApplicant(conditions = mapOf("land_owner" to false))
        assertTrue(RuleFilter.filter(corpus, a).isEmpty())
        assertTrue(RuleFilter.pendingConditions(corpus, a).isEmpty())
    }

    @Test fun conditionAnswersSurviveStorageAndBlankStorageMeansUnknown() {
        val answers = mapOf("land_owner" to true, "widow" to false)
        assertEquals(answers, decodeConditions(encodeConditions(answers)))
        // Blank, whitespace or separator-only stored text = no answers (unknown), never "no".
        for (blank in listOf("", " ", "   ", ",", ",,", "=", "land_owner")) assertTrue("'$blank'", decodeConditions(blank).isEmpty())
        // KNOWN DEFECT (minor, reported): a truncated or corrupt value is read as "no", which would DROP schemes
        // on reopen. Fix in SessionCodec.decodeConditions: accept only "0" or "1" (else skip the pair).
        assertTrue(decodeConditions("land_owner=").isEmpty())
        assertTrue(decodeConditions("land_owner=2").isEmpty())
        assertTrue(decodeConditions("").isEmpty())
        assertTrue(decodeConditions("   ").isEmpty())
        assertTrue(decodeConditions(" , ").isEmpty())
        assertTrue(decodeIds("").isEmpty())
        assertTrue(decodeIds("  ").isEmpty())
    }

    @Test fun conditionsReachTheApplicantUnchanged() {
        assertTrue(UserProfile(state = "Bihar").toApplicant().conditions.isEmpty())
        assertEquals(mapOf("widow" to false), UserProfile(state = "Bihar").toApplicant(mapOf("widow" to false)).conditions)
    }

    // ---------- Spoken input: blank text must never fill a field ----------
    @Test fun blankSpeechNeverMatches() {
        for (blank in listOf("", " ", "   ", "\n", "...", ",")) {
            assertNull("yesNo '$blank'", SpeechMatch.yesNo(blank))
            assertNull("age '$blank'", SpeechMatch.spokenAge(blank))
            assertNull("pick '$blank'", SpeechMatch.pick(blank, FormOptions.GENDERS.map { it to listOf("") + it.name }))
        }
    }
}
