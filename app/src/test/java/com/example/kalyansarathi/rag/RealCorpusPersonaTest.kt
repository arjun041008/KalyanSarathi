/** Tests that the shipped corpus shows no wrong-fit schemes to a UP salaried persona. */
package com.example.kalyansarathi.rag

import org.junit.Assert.*
import org.junit.Test

/** The shipped corpus must not show wrong-fit schemes to the UP salaried persona. */
class RealCorpusPersonaTest {
    // Gradle runs unit tests from the app/ directory.
    private val corpus = realCorpus()

    // UP, 29 F, OBC, urban, 25-50k per month (annual 300,000-600,000), salaried.
    private fun persona(conditions: Map<String, Boolean>) = Applicant(
        "Uttar Pradesh", 29, ApplicantGender.FEMALE, ApplicantCategory.OBC, IncomeBand(300_000, 600_000),
        ApplicantOccupation.SALARIED, ApplicantResidence.URBAN, false, conditions
    )

    @Test fun answeringNoToEveryConditionDropsWrongFitSchemes() {
        val noToAll = corpus.conditions.associate { it.id to false }
        val ids = RuleFilter.filter(corpus, persona(noToAll)).map { it.scheme.id }.toSet()
        assertFalse("newborn-girl scheme needs a daughter", "up-kanya-sumangala" in ids)
        assertFalse("'not employed' scheme must not match a salaried user", "up-yuva-swarojgar" in ids)
        assertFalse("bihar-kushal-yuva-program" in ids)
    }

    @Test fun kanyaSumangalaAsksTheDaughterQuestionInsteadOfUsingOwnGender() {
        val s = corpus.schemes.first { it.id == "up-kanya-sumangala" }
        assertEquals(listOf("has_girl_child"), s.eligibility.required_conditions)
        assertNull(s.eligibility.genders)
    }

    @Test fun userVisibleTextHasNoInternalNotes() {
        val bad = Regex("not encoded|not representable|age_max|vocabulary", RegexOption.IGNORE_CASE)
        for (s in corpus.schemes) {
            val shown = s.eligibility_text + s.exclusions + s.eligibility.unclear_rules + s.eligibility.notes + s.documents + s.deadlines
            shown.forEach { assertFalse("${s.id}: ${it.text}", bad.containsMatchIn(it.text)) }
        }
    }
}
