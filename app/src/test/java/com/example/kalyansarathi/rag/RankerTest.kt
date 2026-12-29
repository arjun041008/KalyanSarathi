/** Tests Ranker ordering, the AI-skipped fallback list and question re-ranking. */
package com.example.kalyansarathi.rag

import org.junit.Assert.*
import org.junit.Test

class RankerTest {
    private fun m(id: String, rules: Int = 0, unanswered: Int = 0, name: String = id, tags: List<String> = emptyList(),
                  description: String? = null, occupation: Boolean = false) =
        Match(
            testScheme(id, name = name, tags = tags, description = description),
            List(rules) { Reason(ReasonKind.AGE_OK, "d") } + (if (occupation) listOf(Reason(ReasonKind.OCCUPATION_OK, "d")) else emptyList()),
            List(unanswered) { "c$it" }
        )

    @Test fun initialOrderRulesThenUnansweredThenKeywordsThenName() {
        val ordered = Ranker.initialOrder(listOf(
            m("z-none"), m("b-two", rules = 2), m("a-two-unanswered", rules = 2, unanswered = 1),
            m("a-one", rules = 1), m("c-one-kw", rules = 1, tags = listOf("farmer")), m("a-none")
        ), setOf("farmer"))
        assertEquals(listOf("b-two", "a-two-unanswered", "c-one-kw", "a-one", "a-none", "z-none"), ordered.map { it.scheme.id })
    }

    @Test fun occupationCountsThree() {
        val ordered = Ranker.initialOrder(listOf(m("three-rules", rules = 3), m("occupation", occupation = true), m("two", rules = 2)))
        assertEquals(listOf("occupation", "three-rules", "two"), ordered.map { it.scheme.id }) // 3 vs 3: name order
    }

    @Test fun farmerSchemeBeatsUnrelatedForFarmer() {
        val a = testApplicant()
        val farm = RuleFilter.evaluate(testScheme("farm", eligibility = Eligibility(occupations = listOf("farmer"))), a)!!
        val other = RuleFilter.evaluate(testScheme("other", eligibility = Eligibility(age_min = 18, genders = listOf("female"))), a)!!
        val none = RuleFilter.evaluate(testScheme("none"), a)!!
        assertEquals(listOf("farm", "other", "none"), Ranker.initialOrder(listOf(none, other, farm)).map { it.scheme.id })
    }

    @Test fun keywordOverlapUsesNameTagsDescriptionAndBenefits() {
        val ordered = Ranker.initialOrder(listOf(
            m("plain"), m("by-desc", description = "Support for farmers"), m("by-name", name = "Farmer helper")
        ), setOf("farmer", "farmers"))
        assertEquals(setOf("by-desc", "by-name"), ordered.take(2).map { it.scheme.id }.toSet())
        assertEquals("plain", ordered.last().scheme.id)
    }

    @Test fun hindiTokensStayWhole() {
        assertTrue("किसान" in Tokens.of("किसानों के लिए, किसान योजना"))
        assertTrue("के" !in Tokens.of("किसान के लिए"))
        val ordered = Ranker.initialOrder(listOf(m("x"), m("y", tags = listOf("किसान"))), setOf("किसान"))
        assertEquals("y", ordered[0].scheme.id)
    }

    @Test fun profileKeywordsForFarmer() {
        assertTrue("agriculture" in Ranker.profileKeywords(testApplicant()))
    }

    @Test fun questionWordsFirstThenName() {
        val out = Ranker.byQuery(listOf(m("b"), m("a"), m("c", tags = listOf("pension"))), "pension")
        assertEquals(listOf("c", "a", "b"), out.map { it.scheme.id })
    }

    @Test fun ownStateBeforeCentralAndPersonalRulesAmongCentral() {
        val a = testApplicant()
        val state = RuleFilter.evaluate(testScheme("state", state = "Delhi", eligibility = Eligibility(age_min = 18, age_max = 60)), a)!!
        val centralPersonal = RuleFilter.evaluate(testScheme("central-gender", eligibility = Eligibility(genders = listOf("female"), age_min = 18)), a)!!
        val centralAge = RuleFilter.evaluate(testScheme("central-age", eligibility = Eligibility(age_min = 18, residence = "rural")), a)!!
        // all three have 2 checked rules
        val ordered = Ranker.initialOrder(listOf(centralAge, centralPersonal, state)).map { it.scheme.id }
        assertEquals(listOf("state", "central-gender", "central-age"), ordered)
    }

    @Test fun personalRulesRankFirst() {
        val condition = Match(testScheme("cond"), listOf(Reason(ReasonKind.CONDITION_OK, "d")))
        val manyGeneric = m("generic", rules = 4)
        assertEquals(listOf("cond", "generic"), Ranker.initialOrder(listOf(manyGeneric, condition)).map { it.scheme.id })
    }

    @Test fun fallbackDoesNotPadWithGenericSchemes() {
        val personal = (1..4).map { m("p$it", occupation = true) }
        val generic = (1..20).map { m("g$it", rules = 3) }
        val ranked = Ranker.initialOrder(generic + personal)
        assertEquals(personal.map { it.scheme.id }.toSet(), Ranker.fallback(ranked).map { it.scheme.id }.toSet())
        assertEquals(10, Ranker.fallback((1..15).map { m("p$it", occupation = true) }).size)
        // Nothing personal at all: a few generic ones so the screen is not empty.
        assertEquals(Ranker.GENERIC_FALLBACK, Ranker.fallback(generic).size)
    }
}
