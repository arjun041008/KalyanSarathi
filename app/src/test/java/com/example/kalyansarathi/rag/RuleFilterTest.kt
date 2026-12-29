/** Tests RuleFilter rules (state, age, income, gender, category, conditions, any_of, ...) and pending questions. */
package com.example.kalyansarathi.rag

import org.junit.Assert.*
import org.junit.Test

class RuleFilterTest {
    private fun eval(e: Eligibility, a: Applicant = testApplicant(), state: String? = null) =
        RuleFilter.evaluate(testScheme("s", state = state, eligibility = e), a)

    @Test fun schemeWithNoRulesIsKeptWithoutReasons() {
        val m = eval(Eligibility())!!
        assertTrue(m.reasons.isEmpty() && m.unansweredConditions.isEmpty())
    }

    @Test fun onlyExistingRulesProduceTicks() {
        val m = eval(Eligibility(age_min = 18, age_max = 60), testApplicant(age = 52))!!
        assertEquals(listOf(ReasonKind.AGE_OK), m.reasons.map { it.kind })
        assertTrue(m.reasons.single().detail.contains("52") && m.reasons.single().detail.contains("18-60"))
    }

    @Test fun centralSchemeGetsNoStateTick() {
        val m = eval(Eligibility(states = listOf("Delhi"), age_min = 18))!!
        assertFalse(m.reasons.any { it.kind == ReasonKind.STATE_OK })
        val st = eval(Eligibility(states = listOf("Delhi")), state = "Delhi")!!
        assertTrue(st.reasons.any { it.kind == ReasonKind.STATE_OK })
    }

    @Test fun stateMatchIsCaseInsensitiveAndMismatchDrops() {
        assertNotNull(eval(Eligibility(states = listOf("delhi")), state = "Delhi"))
        assertNull(eval(Eligibility(states = listOf("Bihar"))))
    }

    private fun stateScheme(id: String, state: String?, e: Eligibility = Eligibility()) = testScheme(id, state = state, eligibility = e)
        .let { if (state == null) it.copy(level = "state") else it }

    @Test fun stateSchemeWithNullEligibilityStatesUsesItsOwnState() {
        val c = testCorpus(stateScheme("up", "Uttar Pradesh"), stateScheme("mp", "Madhya Pradesh"),
            stateScheme("gj", "Gujarat"), testScheme("central"))
        val bihar = RuleFilter.filter(c, testApplicant(state = "Bihar")).map { it.scheme.id }
        assertEquals(listOf("central"), bihar)
        val up = RuleFilter.filter(c, testApplicant(state = "Uttar Pradesh"))
        assertEquals(listOf("up", "central"), up.map { it.scheme.id })
        assertTrue(up[0].reasons.any { it.kind == ReasonKind.STATE_OK })
        assertEquals(1, RuleFilter.filter(c, testApplicant(state = "uttar pradesh")).count { it.scheme.id == "up" })
    }

    @Test fun stateSchemeWithoutStateIsExcluded() {
        assertNull(RuleFilter.evaluate(stateScheme("broken", null), testApplicant()))
        // ...unless an explicit residency list names the applicant's state
        assertNotNull(RuleFilter.evaluate(stateScheme("broken", null, Eligibility(states = listOf("Delhi"))), testApplicant()))
    }

    @Test fun explicitStatesWinOverSchemeState() {
        val s = stateScheme("x", "Gujarat", Eligibility(states = listOf("Delhi")))
        assertNotNull(RuleFilter.evaluate(s, testApplicant(state = "Delhi")))
    }

    @Test fun unionTerritoryResident() {
        val a = testApplicant(state = "Ladakh")
        assertNotNull(eval(Eligibility(states = listOf("Ladakh")), a))
        assertNull(eval(Eligibility(states = listOf("Jammu and Kashmir")), a))
    }

    @Test fun ageEdgesAreInclusive() {
        val e = Eligibility(age_min = 18, age_max = 40)
        assertNull(eval(e, testApplicant(age = 17)))
        assertNotNull(eval(e, testApplicant(age = 18)))
        assertNotNull(eval(e, testApplicant(age = 40)))
        assertNull(eval(e, testApplicant(age = 41)))
    }

    // Applicant bands are the app's monthly buckets x 12 (annual rupees).
    private val buckets = listOf(
        "<5000" to IncomeBand(0, 59_999), "5-10k" to IncomeBand(60_000, 120_000),
        "10-25k" to IncomeBand(120_000, 300_000), "25-50k" to IncomeBand(300_000, 600_000),
        ">50k" to IncomeBand(600_000, null)
    )

    private fun kept(bucket: Int, cap: Long) =
        eval(Eligibility(income_annual_max_inr = cap), testApplicant(income = buckets[bucket].second))

    @Test fun incomeBucketsAgainstCaps() {
        // Excluded only when the bucket's lowest value is above the cap. Columns: <5000, 5-10k, 10-25k, 25-50k, >50k.
        val expected = mapOf(
            59_999L to listOf(true, false, false, false, false),
            60_000L to listOf(true, true, false, false, false),
            100_000L to listOf(true, true, false, false, false),
            250_000L to listOf(true, true, true, false, false),
            300_000L to listOf(true, true, true, true, false),
            600_000L to listOf(true, true, true, true, true)
        )
        for ((cap, row) in expected) for (b in buckets.indices) {
            assertEquals("cap $cap bucket ${buckets[b].first}", row[b], kept(b, cap) != null)
        }
    }

    @Test fun incomeTickOnlyWhenWholeBandIsUnderCap() {
        assertEquals(listOf(ReasonKind.INCOME_OK), kept(0, 250_000)!!.reasons.map { it.kind })
        assertTrue(kept(2, 250_000)!!.reasons.isEmpty())   // cap inside the band: kept, no reason
        assertTrue(kept(4, 700_000)!!.reasons.isEmpty())   // no upper limit: kept, no reason
    }

    @Test fun genderIncludingOther() {
        val female = Eligibility(genders = listOf("female"))
        assertNotNull(eval(female, testApplicant(gender = ApplicantGender.FEMALE)))
        assertNull(eval(female, testApplicant(gender = ApplicantGender.MALE)))
        assertNull(eval(female, testApplicant(gender = ApplicantGender.OTHER)))
        assertNotNull(eval(Eligibility(genders = listOf("female", "other")), testApplicant(gender = ApplicantGender.OTHER)))
    }

    @Test fun categoryMinorityOccupationResidence() {
        assertNull(eval(Eligibility(categories = listOf("sc", "st"))))
        assertNull(eval(Eligibility(minority_required = true)))
        assertNotNull(eval(Eligibility(minority_required = true), testApplicant(minority = true)))
        assertNull(eval(Eligibility(occupations = listOf("student"))))
        assertNotNull(eval(Eligibility(occupations = listOf("farmer"))))
        assertNull(eval(Eligibility(residence = "urban")))
        assertNotNull(eval(Eligibility(residence = "rural")))
    }

    @Test fun conditionsYesNoUnknownAreStrict() {
        val e = Eligibility(required_conditions = listOf("widow"))
        val yes = eval(e, testApplicant(conditions = mapOf("widow" to true)))!!
        assertTrue(yes.reasons.any { it.kind == ReasonKind.CONDITION_OK } && yes.unansweredConditions.isEmpty())
        assertNull(eval(e, testApplicant(conditions = mapOf("widow" to false))))
        // Not answered ("don't know") excludes too; only the question pass keeps it as pending.
        assertNull(eval(e))
        val pending = RuleFilter.evaluate(testScheme("s", eligibility = e), testApplicant(), strict = false)!!
        assertEquals(listOf("widow"), pending.unansweredConditions)
    }

    @Test fun requiredNoConditionNeedsAnExplicitNo() {
        val e = Eligibility(required_no_conditions = listOf("owns_pucca_house"))
        assertNotNull(eval(e, testApplicant(conditions = mapOf("owns_pucca_house" to false))))
        assertNull(eval(e, testApplicant(conditions = mapOf("owns_pucca_house" to true))))
        assertNull(eval(e))
        // No "you answered yes" tick for a No answer.
        assertTrue(eval(e, testApplicant(conditions = mapOf("owns_pucca_house" to false)))!!.reasons.isEmpty())
    }

    private val goodStanding = listOf(Fact("Must be in good standing", "good standing"))

    @Test fun unclearRulesNeedAPersonalMatch() {
        assertNull(eval(Eligibility(unclear_rules = goodStanding)))
        // Age or gender alone is not personal enough.
        assertNull(eval(Eligibility(age_min = 18, genders = listOf("female"), unclear_rules = goodStanding)))
        assertNotNull(eval(Eligibility(occupations = listOf("farmer"), unclear_rules = goodStanding)))
        assertNotNull(eval(Eligibility(required_conditions = listOf("widow"), unclear_rules = goodStanding),
            testApplicant(conditions = mapOf("widow" to true))))
    }

    @Test fun notesNeverFilter() {
        assertNotNull(eval(Eligibility(notes = goodStanding)))
    }

    @Test fun categoryExclusion() {
        val dnt = Eligibility(categories_excluded = listOf("sc", "st", "obc"))
        assertNotNull(eval(dnt))
        assertNull(eval(dnt, testApplicant(category = ApplicantCategory.ST)))
        assertTrue(eval(dnt)!!.reasons.isEmpty())
    }

    @Test fun schoolClassTurnsIntoAnAgeLimit() {
        val classTen = Eligibility(school_class_max = 10)
        assertNotNull(eval(classTen, testApplicant(age = 10 + RuleFilter.SCHOOL_AGE_ALLOWANCE)))
        assertNull(eval(classTen, testApplicant(age = 11 + RuleFilter.SCHOOL_AGE_ALLOWANCE)))
        assertNull(eval(Eligibility(school_class_max = 12), testApplicant(age = 21)))
        assertNull(eval(Eligibility(school_class_max = 7), testApplicant(age = 21)))
    }

    private val scOrWoman = Eligibility(age_min = 18, any_of = listOf(
        Eligibility(categories = listOf("sc", "st")), Eligibility(genders = listOf("female"))
    ))

    @Test fun anyOfNeedsOneAlternative() {
        assertNotNull(eval(scOrWoman, testApplicant(gender = ApplicantGender.FEMALE)))
        assertNotNull(eval(scOrWoman, testApplicant(gender = ApplicantGender.MALE, category = ApplicantCategory.SC)))
        assertNull(eval(scOrWoman, testApplicant(gender = ApplicantGender.MALE)))
        // Shared rules still apply.
        assertNull(eval(scOrWoman, testApplicant(age = 17)))
        val m = eval(scOrWoman, testApplicant(gender = ApplicantGender.MALE, category = ApplicantCategory.SC))!!
        assertTrue(m.reasons.any { it.kind == ReasonKind.CATEGORY_OK })
    }

    @Test fun anyOfWithConditionOrIncome() {
        val bplOrIncome = Eligibility(any_of = listOf(
            Eligibility(required_conditions = listOf("bpl_card")), Eligibility(income_annual_max_inr = 21_000)
        ))
        val middle = IncomeBand(120_000, 300_000)
        assertNull(eval(bplOrIncome, testApplicant(income = middle)))
        assertNull(eval(bplOrIncome, testApplicant(income = middle, conditions = mapOf("bpl_card" to false))))
        assertNotNull(eval(bplOrIncome, testApplicant(income = middle, conditions = mapOf("bpl_card" to true))))
        assertNotNull(eval(bplOrIncome, testApplicant(income = IncomeBand(0, 59_999))))
        // The question pass asks bpl_card only while no alternative passes outright.
        val c = testCorpus(testScheme("s", eligibility = bplOrIncome), conditions = listOf(ConditionInfo("bpl_card", "b", "b")))
        assertEquals(listOf("bpl_card"), RuleFilter.pendingConditions(c, testApplicant(income = middle)).map { it.id })
        assertTrue(RuleFilter.pendingConditions(c, testApplicant(income = IncomeBand(0, 59_999))).isEmpty())
    }

    @Test fun anyOfAlternativeCanNameStates() {
        val lpsOrBpl = Eligibility(any_of = listOf(
            Eligibility(states = listOf("Bihar")), Eligibility(required_conditions = listOf("bpl_card"))
        ))
        assertNotNull(eval(lpsOrBpl, testApplicant(state = "Bihar")))
        assertNull(eval(lpsOrBpl, testApplicant(state = "Kerala")))
        assertNotNull(eval(lpsOrBpl, testApplicant(state = "Kerala", conditions = mapOf("bpl_card" to true))))
    }

    @Test fun reasonCarriesSchemeQuote() {
        val m = eval(Eligibility(age_min = 18, eligibility_quotes = mapOf("age_min" to "at least 18 years")))!!
        assertEquals("at least 18 years", m.reasons.single { it.kind == ReasonKind.AGE_OK }.quote)
    }

    @Test fun centralAndStateBothSurvive() {
        val c = testCorpus(testScheme("c"), testScheme("d", state = "Delhi", eligibility = Eligibility(states = listOf("Delhi"))))
        assertEquals(2, RuleFilter.filter(c, testApplicant()).size)
        assertEquals(1, RuleFilter.filter(c, testApplicant(state = "Goa")).size)
    }

    @Test fun pendingConditionsOnlyFromSurvivorsAndUnanswered() {
        val vocab = listOf(ConditionInfo("widow", "w", "w"), ConditionInfo("disability", "d", "d"), ConditionInfo("artisan", "a", "a"))
        val c = testCorpus(
            testScheme("1", eligibility = Eligibility(required_conditions = listOf("widow"))),
            testScheme("2", eligibility = Eligibility(required_conditions = listOf("disability"))),
            testScheme("3", eligibility = Eligibility(states = listOf("Bihar"), required_conditions = listOf("artisan"))),
            conditions = vocab
        )
        assertEquals(listOf("widow", "disability"), RuleFilter.pendingConditions(c, testApplicant()).map { it.id })
        // A scheme with only unclear rules and no question that could match it personally is never asked about.
        val vague = testCorpus(testScheme("v", eligibility = Eligibility(unclear_rules = goodStanding)), conditions = vocab)
        assertTrue(RuleFilter.pendingConditions(vague, testApplicant()).isEmpty())
        assertEquals(listOf("disability"), RuleFilter.pendingConditions(c, testApplicant(conditions = mapOf("widow" to true))).map { it.id })
        // answered "no" drops scheme 1; widow is no longer pending either
        assertEquals(listOf("disability"), RuleFilter.pendingConditions(c, testApplicant(conditions = mapOf("widow" to false))).map { it.id })
    }

    // ---------- Screening questions (groups) ----------
    private val groupVocab = listOf(
        ConditionInfo("work_type", "w", "w", members = listOf("artisan", "street_vendor", "shg_member")),
        ConditionInfo("artisan", "a", "a"), ConditionInfo("street_vendor", "s", "s"), ConditionInfo("shg_member", "g", "g")
    )
    private fun needs(id: String, vararg conds: String) = testScheme(id, eligibility = Eligibility(required_conditions = conds.toList()))

    @Test fun groupIsAskedInsteadOfTwoOrMoreMembers() {
        val c = testCorpus(needs("1", "artisan"), needs("2", "street_vendor"), conditions = groupVocab)
        assertEquals(listOf("work_type"), RuleFilter.pendingConditions(c, testApplicant()).map { it.id })
        // Only one member relevant: ask it directly.
        val one = testCorpus(needs("1", "artisan"), conditions = groupVocab)
        assertEquals(listOf("artisan"), RuleFilter.pendingConditions(one, testApplicant()).map { it.id })
    }

    @Test fun groupNoMeansNoToEveryMemberAndYesAsksThem() {
        val c = testCorpus(needs("1", "artisan"), needs("2", "street_vendor"), conditions = groupVocab)
        val no = testApplicant(conditions = mapOf("work_type" to false))
        assertTrue(RuleFilter.pendingConditions(c, no).isEmpty())
        assertTrue(RuleFilter.filter(c, no).isEmpty())
        // A member answered Yes itself is not overridden by the group's No.
        assertEquals(listOf("1"), RuleFilter.filter(c, testApplicant(conditions = mapOf("work_type" to false, "artisan" to true))).map { it.scheme.id })
        val yes = testApplicant(conditions = mapOf("work_type" to true))
        assertEquals(listOf("artisan", "street_vendor"), RuleFilter.pendingConditions(c, yes).map { it.id })
    }

    @Test fun adaptiveQuestionsShrinkWhenAnAnswerRulesSchemesOut() {
        val vocab = listOf(ConditionInfo("bpl_card", "b", "b"), ConditionInfo("breadwinner_died", "d", "d"))
        val c = testCorpus(needs("nfbs", "bpl_card", "breadwinner_died"), conditions = vocab)
        assertEquals(listOf("bpl_card", "breadwinner_died"), RuleFilter.pendingConditions(c, testApplicant()).map { it.id })
        assertTrue(RuleFilter.pendingConditions(c, testApplicant(conditions = mapOf("bpl_card" to false))).isEmpty())
    }

    @Test fun questionsThatCannotApplyCountAsNoAndScreeningTextListsOnlyRelevantMembers() {
        val vocab = listOf(
            ConditionInfo("about_you", "static", "static", members = listOf("pregnant_or_lactating", "disability", "ex_serviceman")),
            ConditionInfo("pregnant_or_lactating", "p", "p", genders = listOf("female"), age_max = 50, label_en = "you are pregnant", label_hi = "गर्भवती"),
            ConditionInfo("disability", "d", "d", label_en = "you have a disability", label_hi = "दिव्यांग"),
            ConditionInfo("ex_serviceman", "e", "e", label_en = "you are an ex-serviceman", label_hi = "पूर्व सैनिक"))
        val c = testCorpus(needs("p", "pregnant_or_lactating"), needs("d", "disability"), needs("e", "ex_serviceman"), conditions = vocab)
        val man = testApplicant(gender = ApplicantGender.MALE)
        val q = RuleFilter.pendingConditions(c, man).single()
        assertEquals("about_you", q.id)
        assertEquals("Does any of these apply to you: you have a disability, or you are an ex-serviceman?", q.question_en)
        assertFalse(RuleFilter.filter(c, man.copy(conditions = mapOf("pregnant_or_lactating" to true))).isEmpty()) // explicit answer wins
        assertTrue(RuleFilter.filter(c, man).none { it.scheme.id == "p" })
        val woman = testApplicant(gender = ApplicantGender.FEMALE, age = 30)
        assertTrue(RuleFilter.pendingConditions(c, woman).single().question_en.contains("you are pregnant"))
        assertFalse(RuleFilter.pendingConditions(c, woman.copy(age = 66)).single().question_en.contains("pregnant"))
    }
}
