/** Tests that English and Hindi strings have the same keys and placeholders and are really translated. */
package com.example.kalyansarathi.viewmodel

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * English and Hindi string resources: every key exists in both, none is blank, placeholders match, and the form
 * errors / prompts / questions are really translated (Hindi differs from English and contains Devanagari).
 * Reads src/main/res/values{,-hi}/strings.xml directly (unit tests run with the app module as working dir).
 */
class FormStringsParityTest {

    private fun load(dir: String): Map<String, String> {
        val file = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("string")
        val out = LinkedHashMap<String, String>()
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n.attributes.getNamedItem("translatable")?.nodeValue == "false") continue
            out[n.attributes.getNamedItem("name").nodeValue] = n.textContent
        }
        return out
    }

    private val en = load("values")
    private val hi = load("values-hi")

    /** Keys the form shows: title, progress, submit, every question, hint, option label, error, voice prompt, yes/no/skip. */
    private val formKeys = listOf(
        "form_title", "form_progress", "form_privacy_note", "form_submit",
        "q_state", "state_choose", "q_age", "age_hint", "error_age", "error_choose_one",
        "q_gender", "gender_male", "gender_female", "gender_other",
        "q_category", "q_category_hint", "category_general", "category_obc", "category_sc", "category_st",
        "q_income", "q_income_hint", "q_occupation", "occupation_farmer", "occupation_daily_wage",
        "occupation_self_employed", "occupation_student", "occupation_salaried", "occupation_unemployed",
        "occupation_homemaker", "occupation_other",
        "q_area", "area_rural", "area_urban", "q_minority", "q_minority_hint",
        "yes", "no", "skip", "condition_intro", "speak_prompt_answer"
    )

    @Test fun bothFilesAreNonEmpty() {
        assertTrue(en.size > 50)
        assertTrue(hi.size > 50)
    }

    @Test fun everyKeyExistsInBothLanguages() {
        assertEquals("missing in Hindi", emptySet<String>(), en.keys - hi.keys)
        assertEquals("missing in English", emptySet<String>(), hi.keys - en.keys)
    }

    @Test fun formKeysExistAndAreNotBlankInBothLanguages() {
        for (k in formKeys) {
            assertTrue("en missing $k", k in en)
            assertTrue("hi missing $k", k in hi)
            assertTrue("en blank $k", en.getValue(k).isNotBlank())
            assertTrue("hi blank $k", hi.getValue(k).isNotBlank())
        }
    }

    @Test fun noValueIsBlankAnywhere() {
        for ((k, v) in en) assertTrue("en blank $k", v.isNotBlank())
        for ((k, v) in hi) assertTrue("hi blank $k", v.isNotBlank())
    }

    @Test fun hindiFormTextIsActuallyTranslated() {
        val devanagari = Regex("[\\u0900-\\u097F]")
        for (k in formKeys) {
            val h = hi.getValue(k)
            assertTrue("hi $k has no Devanagari: $h", devanagari.containsMatchIn(h))
            assertNotEquals("hi $k identical to English", en.getValue(k), h)
        }
    }

    @Test fun formatPlaceholdersMatch() {
        val ph = Regex("%\\d*\\$?[sd]")
        for ((k, e) in en) {
            val h = hi[k] ?: continue
            assertEquals("placeholders differ in $k", ph.findAll(e).map { it.value }.sorted().toList(), ph.findAll(h).map { it.value }.sorted().toList())
        }
    }

    @Test fun errorTextsMentionWhatToDo() {
        // error_age states the valid range in both languages; the digits are Latin in both (0 and 120).
        assertTrue("0" in en.getValue("error_age") && "120" in en.getValue("error_age"))
        assertTrue("120" in hi.getValue("error_age"))
    }
}
