/** Tests matching spoken words to form answers in English and Hindi. */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.data.Category
import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.data.IncomeRange
import com.example.kalyansarathi.data.LivingArea
import com.example.kalyansarathi.data.Occupation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeechMatchTest {
    private fun <T> options(all: List<T>, kw: (T) -> List<String>) = all.map { it to kw(it) }

    private val genders = options(Gender.entries) { it.spokenKeywords() + listOf(it.name) }
    private val categories = options(Category.entries) { it.spokenKeywords() }
    private val jobs = options(Occupation.entries) { it.spokenKeywords() }

    @Test fun normalizeIsCaseAndScriptTolerant() {
        assertEquals("हां जी", SpeechMatch.normalize("हाँ, जी!"))
        assertEquals("मजदूर", SpeechMatch.normalize("मज़दूर"))
        assertEquals("farmer", SpeechMatch.normalize("  FARMER. "))
        assertEquals("10000 to 25000", SpeechMatch.normalize("10,000 to 25,000"))
    }

    @Test fun genderInBothLanguagesAndCase() {
        assertEquals(Gender.FEMALE, SpeechMatch.pick("I am FEMALE", genders))
        assertEquals(Gender.MALE, SpeechMatch.pick("male", genders))   // "female" must not match "male"
        assertEquals(Gender.FEMALE, SpeechMatch.pick("महिला", genders))
        assertEquals(Gender.MALE, SpeechMatch.pick("मैं पुरुष हूँ", genders))
        assertEquals(Gender.OTHER, SpeechMatch.pick("other", genders))
    }

    @Test fun categoryWordsAndAbbreviations() {
        assertEquals(Category.SC, SpeechMatch.pick("scheduled caste", categories))
        assertEquals(Category.ST, SpeechMatch.pick("ST", categories))
        assertEquals(Category.OBC, SpeechMatch.pick("ओबीसी", categories))
        assertEquals(Category.GENERAL, SpeechMatch.pick("सामान्य", categories))
        assertEquals(Category.ST, SpeechMatch.pick("अनुसूचित जनजाति", categories))
    }

    @Test fun occupationEnglishHindiAndRomanised() {
        assertEquals(Occupation.FARMER, SpeechMatch.pick("I am a farmer", jobs))
        assertEquals(Occupation.FARMER, SpeechMatch.pick("किसान", jobs))
        assertEquals(Occupation.FARMER, SpeechMatch.pick("kisan", jobs))
        assertEquals(Occupation.DAILY_WAGE_WORKER, SpeechMatch.pick("मज़दूर", jobs))
        assertEquals(Occupation.UNEMPLOYED, SpeechMatch.pick("looking for work", jobs))
        assertEquals(Occupation.STUDENT, SpeechMatch.pick("विद्यार्थी", jobs))
    }

    @Test fun livingArea() {
        val areas = options(LivingArea.entries) { it.spokenKeywords() }
        assertEquals(LivingArea.RURAL, SpeechMatch.pick("गाँव", areas))
        assertEquals(LivingArea.URBAN, SpeechMatch.pick("I live in a city", areas))
    }

    @Test fun incomeRangesBySpokenNumbers() {
        val income = options(IncomeRange.entries) { it.spokenKeywords() }
        assertEquals(IncomeRange.BETWEEN_10000_25000, SpeechMatch.pick("10,000 to 25,000", income))
        assertEquals(IncomeRange.LESS_THAN_5000, SpeechMatch.pick("less than 5000", income))
        assertEquals(IncomeRange.MORE_THAN_50000, SpeechMatch.pick("above 50000", income))
    }

    @Test fun unknownOrAmbiguousGivesNull() {
        assertNull(SpeechMatch.pick("banana", genders))
        assertNull(SpeechMatch.pick("", genders))
    }

    @Test fun yesNo() {
        assertEquals(true, SpeechMatch.yesNo("Yes"))
        assertEquals(true, SpeechMatch.yesNo("हाँ जी"))
        assertEquals(true, SpeechMatch.yesNo("haan"))
        assertEquals(false, SpeechMatch.yesNo("नहीं"))
        assertEquals(false, SpeechMatch.yesNo("No, I am not"))
        assertEquals(true, SpeechMatch.yesNo("जी"))
        assertEquals(false, SpeechMatch.yesNo("जी नहीं"))
        assertEquals(false, SpeechMatch.yesNo("ji nahi"))
        assertNull(SpeechMatch.yesNo("maybe"))
        assertNull(SpeechMatch.yesNo("yes no"))
    }

    @Test fun spokenAge() {
        assertEquals(35, SpeechMatch.spokenAge("35"))
        assertEquals(35, SpeechMatch.spokenAge("I am 35 years old"))
        assertEquals(34, SpeechMatch.spokenAge("३४ साल"))
        assertEquals(35, SpeechMatch.spokenAge("thirty five"))
        assertEquals(20, SpeechMatch.spokenAge("twenty"))
        assertEquals(7, SpeechMatch.spokenAge("seven"))
        assertEquals(100, SpeechMatch.spokenAge("one hundred"))
        assertNull(SpeechMatch.spokenAge("one hundred fifty"))
        assertNull(SpeechMatch.spokenAge("200"))
        assertNull(SpeechMatch.spokenAge("hello"))
    }
}
