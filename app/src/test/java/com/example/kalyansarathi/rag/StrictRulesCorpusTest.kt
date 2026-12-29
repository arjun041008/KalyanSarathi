/** Tests on the shipped corpus that no scheme is shown whose stated rules the profile breaks. */
package com.example.kalyansarathi.rag

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

/** With the shipped corpus, no scheme is shown whose stated rules the profile breaks. */
class StrictRulesCorpusTest {
    // Gradle runs unit tests from the app/ directory.
    private val corpus = realCorpus()
    private val allConditions = corpus.conditions.map { it.id }
    private fun allNo() = allConditions.associateWith { false }

    private fun ids(a: Applicant) = RuleFilter.filter(corpus, a).map { it.scheme.id }.toSet()

    // Reviewer's profile: Maharashtra / 21 / Other / ST / Rs 10k-25k a month / Student / Urban / not minority.
    private fun reviewer(conditions: Map<String, Boolean>) = Applicant(
        "Maharashtra", 21, ApplicantGender.OTHER, ApplicantCategory.ST, IncomeBand(120_000, 300_000),
        ApplicantOccupation.STUDENT, ApplicantResidence.URBAN, false, conditions
    )

    private val reviewerMustNotGet = listOf(
        "mh-kanyadan-scheme",                                   // SC (Neo-Buddhist) couples getting married
        "dr-ambedkar-scholarship-dnt",                          // DNT, not covered under SC/ST/OBC
        "pre-matric-scholarship-unclean-occupations",           // children of sanitation / hazardous-cleaning workers
        "mh-secondary-school-merit-scholarship-backward-class", // classes 5 to 10
        "mh-savitribai-phule-scholarship",                      // girls in classes 5 to 10
        "nmmss",                                                // classes IX to XII
        "mh-sanjay-gandhi-niradhar-anudan-yojana",              // BPL or income up to Rs 21,000 a year
        "stand-up-india"                                        // SC/ST or woman, starting a business
    )

    @Test fun reviewerExampleIdsExist() {
        val all = corpus.schemes.map { it.id }.toSet()
        (reviewerMustNotGet + listOf("up-yuva-swarojgar", "up-cm-yuva")).forEach { assertTrue(it, it in all) }
    }

    @Test fun reviewerProfileWithAllConditionsNo() {
        val got = ids(reviewer(allNo()))
        reviewerMustNotGet.forEach { assertFalse("$it shown to the reviewer profile", it in got) }
    }

    @Test fun reviewerProfileWithConditionsUnanswered() {
        val got = ids(reviewer(emptyMap()))
        reviewerMustNotGet.forEach { assertFalse("$it shown with no answers", it in got) }
    }

    @Test fun dntScholarshipStillReachesAnEligibleStudent() {
        val dnt = Applicant("Maharashtra", 16, ApplicantGender.MALE, ApplicantCategory.GENERAL, IncomeBand(60_000, 120_000),
            ApplicantOccupation.STUDENT, ApplicantResidence.RURAL, false, mapOf("dnt_community" to true))
        assertTrue("dr-ambedkar-scholarship-dnt" in ids(dnt))
        assertFalse("dr-ambedkar-scholarship-dnt" in ids(dnt.copy(category = ApplicantCategory.ST)))
    }

    // UP / 35 / male / farmer: the youth self-employment loans need a business plan and (for Yuva Swarojgar) class 10.
    private fun upFarmer(conditions: Map<String, Boolean>) = Applicant(
        "Uttar Pradesh", 35, ApplicantGender.MALE, ApplicantCategory.OBC, IncomeBand(60_000, 120_000),
        ApplicantOccupation.FARMER, ApplicantResidence.RURAL, false, conditions
    )

    @Test fun upFarmerGetsYouthLoanOnlyWhenItsConditionsAreMet() {
        for (id in listOf("up-yuva-swarojgar", "up-cm-yuva")) {
            assertFalse(id in ids(upFarmer(emptyMap())))
            assertFalse(id in ids(upFarmer(allNo())))
        }
        val starting = allNo() + mapOf("runs_business" to true)
        assertFalse("high school pass not confirmed", "up-yuva-swarojgar" in ids(upFarmer(starting)))
        assertTrue("up-yuva-swarojgar" in ids(upFarmer(starting + mapOf("passed_10th" to true))))
        assertTrue("up-cm-yuva" in ids(upFarmer(starting)))
        assertFalse("age 41 is over the limit", "up-cm-yuva" in ids(upFarmer(starting).copy(age = 41)))
    }

    @Test fun everyRequiredConditionIsInTheVocabulary() {
        fun conds(e: Eligibility): List<String> = e.required_conditions + e.required_no_conditions + e.any_of.orEmpty().flatMap { conds(it) }
        val unknown = corpus.schemes.flatMap { s -> conds(s.eligibility).filter { it !in allConditions }.map { "${s.id}:$it" } }
        assertEquals(emptyList<String>(), unknown)
    }

    @Test fun conditionQuestionsHaveBothLanguages() {
        corpus.conditions.forEach { assertTrue(it.id, it.question_en.isNotBlank() && it.question_hi.isNotBlank()) }
    }

    // ---------- Property-style check over varied profiles ----------

    /** Independent re-check of one structured rule block. Null = passes; otherwise the broken rule. */
    private fun broken(e: Eligibility, a: Applicant): String? {
        val gender = a.gender.name.lowercase()
        val category = a.category.name.lowercase()
        return when {
            e.age_min?.let { a.age < it } == true -> "age_min"
            e.age_max?.let { a.age > it } == true -> "age_max"
            e.school_class_max?.let { a.age > it + RuleFilter.SCHOOL_AGE_ALLOWANCE } == true -> "school_class_max"
            e.income_annual_max_inr?.let { a.income.minInr > it } == true -> "income"
            e.genders?.let { gender !in it } == true -> "gender"
            e.categories?.let { category !in it } == true -> "category"
            e.categories_excluded?.let { category in it } == true -> "categories_excluded"
            e.minority_required == true && !a.minority -> "minority"
            e.occupations?.let { a.occupation.name.lowercase() !in it } == true -> "occupation"
            e.residence?.let { it != a.residence.name.lowercase() } == true -> "residence"
            e.required_conditions.any { a.conditions[it] != true } -> "needs yes: ${e.required_conditions}"
            e.required_no_conditions.any { a.conditions[it] != false } -> "needs no: ${e.required_no_conditions}"
            e.states?.let { st -> st.none { it.equals(a.state, ignoreCase = true) } } == true -> "states"
            else -> null
        }
    }

    private fun violation(m: Match, a: Applicant): String? {
        val s = m.scheme
        if (s.level == "state" && s.eligibility.states == null && s.state != a.state) return "other state"
        broken(s.eligibility, a)?.let { return it }
        val alts = s.eligibility.any_of.orEmpty()
        if (alts.isNotEmpty() && alts.all { broken(it, a) != null }) return "no any_of alternative passes"
        if (s.eligibility.unclear_rules.isNotEmpty() && m.reasons.none { it.kind in RuleFilter.PERSONAL }) return "unclear rules without a personal match"
        return null
    }

    private val states = listOf("Maharashtra", "Uttar Pradesh", "Bihar", "Tamil Nadu", "Madhya Pradesh", "Gujarat", "Telangana", "Rajasthan", "Delhi")
    private val bands = listOf(IncomeBand(0, 59_999), IncomeBand(60_000, 120_000), IncomeBand(120_000, 300_000),
        IncomeBand(300_000, 600_000), IncomeBand(600_000, null))

    private fun randomProfile(r: Random) = Applicant(
        states[r.nextInt(states.size)], listOf(8, 14, 17, 21, 26, 35, 44, 58, 63, 70)[r.nextInt(10)],
        ApplicantGender.entries[r.nextInt(3)], ApplicantCategory.entries[r.nextInt(4)], bands[r.nextInt(bands.size)],
        ApplicantOccupation.entries[r.nextInt(ApplicantOccupation.entries.size)], ApplicantResidence.entries[r.nextInt(2)],
        r.nextBoolean(),
        // Each condition: yes, no, or not answered.
        allConditions.mapNotNull { id -> when (r.nextInt(3)) { 0 -> id to true; 1 -> id to false; else -> null } }.toMap()
    )

    @Test fun noReturnedSchemeBreaksItsStructuredRules() {
        val r = Random(2026)
        var shown = 0
        repeat(20) {
            val a = randomProfile(r)
            for (m in RuleFilter.filter(corpus, a)) {
                shown++
                violation(m, a)?.let { fail("${m.scheme.id} shown to $a breaks: $it") }
            }
            // The offline fallback only uses those matches and never more than 10.
            val ranked = Ranker.initialOrder(RuleFilter.filter(corpus, a))
            assertTrue(Ranker.fallback(ranked).size <= 10)
        }
        assertTrue("the check must look at real matches", shown > 50)
    }

    // ---------- Question count (owner target: about 6 for typical profiles) ----------

    /** Questions asked when every answer is No and the list is recomputed after each answer (as the app does). */
    private fun adaptiveAllNo(a: Applicant): List<String> {
        val asked = ArrayList<String>()
        val answers = HashMap<String, Boolean>()
        while (true) {
            val next = RuleFilter.pendingConditions(corpus, a.copy(conditions = answers)).firstOrNull { it.id !in asked } ?: return asked
            asked += next.id
            answers[next.id] = false
        }
    }

    @Test fun typicalProfilesGetAtMostSevenQuestions() {
        val profiles = listOf(
            reviewer(emptyMap()), upFarmer(emptyMap()),
            Applicant("Bihar", 28, ApplicantGender.FEMALE, ApplicantCategory.SC, IncomeBand(0, 59_999),
                ApplicantOccupation.HOMEMAKER, ApplicantResidence.RURAL, false),
            Applicant("Tamil Nadu", 66, ApplicantGender.MALE, ApplicantCategory.GENERAL, IncomeBand(120_000, 300_000),
                ApplicantOccupation.RETIRED, ApplicantResidence.URBAN, false),
            Applicant("Madhya Pradesh", 30, ApplicantGender.FEMALE, ApplicantCategory.GENERAL, IncomeBand(300_000, 600_000),
                ApplicantOccupation.SALARIED, ApplicantResidence.URBAN, false),
            Applicant("Gujarat", 45, ApplicantGender.MALE, ApplicantCategory.ST, IncomeBand(0, 59_999),
                ApplicantOccupation.DAILY_WAGE_WORKER, ApplicantResidence.RURAL, false)
        )
        for (p in profiles) assertTrue("${p.state} ${p.age}: ${adaptiveAllNo(p)}", adaptiveAllNo(p).size <= 7)
    }

    @Test fun formerlyHiddenSchemesHaveAGate() {
        // Owner: PM-JAY, Ujjwala and NFSA (DAY-NULM was removed later) must reach someone who meets their quoted gate.
        val poorUrbanWoman = Applicant("Delhi", 30, ApplicantGender.FEMALE, ApplicantCategory.GENERAL, IncomeBand(0, 59_999),
            ApplicantOccupation.HOMEMAKER, ApplicantResidence.URBAN, false, allNo() + mapOf("bpl_card" to true))
        val got = ids(poorUrbanWoman)
        listOf("pm-jay", "pmuy", "nfsa-2013").forEach { assertTrue(it, it in got) }
        val notPoor = ids(poorUrbanWoman.copy(conditions = allNo()))
        listOf("pm-jay", "pmuy", "nfsa-2013").forEach { assertFalse(it, it in notPoor) }
    }

    @Test fun reSourcedRuleChanges() {
        val by = corpus.schemes.associateBy { it.id }
        assertEquals(60, by.getValue("mh-indira-gandhi-national-old-age-pension").eligibility.age_min)
        assertNull(by.getValue("e-shram-card").eligibility.age_max)
        assertTrue("income_tax_payer" in by.getValue("e-shram-card").eligibility.required_no_conditions)
        assertFalse("land_owner" in by.getValue("pmfby").eligibility.required_conditions)
        listOf("pmvvy", "mgnrega", "day-nulm").forEach { assertFalse(it, it in by) }
    }

    @Test fun tamilNaduPensionsNeedTheirSituation() {
        val tnWoman = Applicant("Tamil Nadu", 35, ApplicantGender.FEMALE, ApplicantCategory.GENERAL, IncomeBand(0, 59_999),
            ApplicantOccupation.HOMEMAKER, ApplicantResidence.RURAL, false, allNo())
        assertFalse("tn-destitute-deserted-wives-pension" in ids(tnWoman))
        assertTrue("tn-destitute-deserted-wives-pension" in ids(tnWoman.copy(conditions = allNo() + mapOf("divorced_or_deserted" to true))))
        assertFalse("tn-destitute-widow-pension" in ids(tnWoman))
    }

    // Owner decision: widowhood and divorce are never asked, so the schemes that need them stay hidden.
    @Test fun maritalStatusIsNeverAsked() {
        val woman = Applicant("Tamil Nadu", 35, ApplicantGender.FEMALE, ApplicantCategory.GENERAL, IncomeBand(0, 59_999),
            ApplicantOccupation.HOMEMAKER, ApplicantResidence.RURAL, false)
        val sensitive = setOf("widow", "divorced_or_deserted")
        val pending = RuleFilter.pendingConditions(corpus, woman)
        assertFalse(pending.any { it.id in sensitive })
        pending.forEach { assertFalse(it.question_en, it.question_en.contains("widow") || it.question_en.contains("divorced")) }
        // This one needs widow AND wedding_planned: it can never be shown, so the wedding is not asked about either.
        val remarriage = corpus.copy(schemes = corpus.schemes.filter { it.id == "gj-ganga-swarupa-punah-lagna-sahay" })
        assertEquals(1, remarriage.schemes.size)
        assertTrue(RuleFilter.pendingConditions(remarriage, woman.copy(state = "Gujarat")).isEmpty())
        // Answering every askable question still never shows these schemes.
        val askable = corpus.conditions.filter { it.ask != false && it.members.isEmpty() }.associate { it.id to true }
        val shown = ids(woman.copy(conditions = askable))
        assertFalse("tn-destitute-widow-pension" in shown)
        assertFalse("tn-destitute-deserted-wives-pension" in shown)
    }

    // ---------- Re-review 3 ----------
    private fun mhStudent(cat: ApplicantCategory, gender: ApplicantGender = ApplicantGender.MALE) = Applicant(
        "Maharashtra", 20, gender, cat, IncomeBand(120_000, 300_000), ApplicantOccupation.STUDENT, ApplicantResidence.URBAN, false, allNo())

    @Test fun generalCategoryOnlyMaharashtraFeeSchemes() {
        for (id in listOf("mh-dr-panjabrao-deshmukh-vasatigruh-nirvah-bhatta", "mh-rajarshi-shahu-maharaj-shikshan-shulkh-shishyavrutti")) {
            assertTrue(id, id in ids(mhStudent(ApplicantCategory.GENERAL)))
            for (c in listOf(ApplicantCategory.SC, ApplicantCategory.ST, ApplicantCategory.OBC)) assertFalse("$id for $c", id in ids(mhStudent(c)))
        }
    }

    @Test fun workingWomenHostelIsNotForStudents() {
        assertFalse("working-women-hostel" in ids(mhStudent(ApplicantCategory.GENERAL, ApplicantGender.FEMALE)))
    }

    @Test fun pragatiAndUjjwalaNeedTheirChecks() {
        val girl = mhStudent(ApplicantCategory.GENERAL, ApplicantGender.FEMALE).copy(age = 18)
        assertFalse("pragati-scholarship" in ids(girl))
        assertTrue("pragati-scholarship" in ids(girl.copy(conditions = allNo() + mapOf("first_year_college" to true))))
        val poorWoman = Applicant("Bihar", 30, ApplicantGender.FEMALE, ApplicantCategory.GENERAL, IncomeBand(0, 59_999),
            ApplicantOccupation.HOMEMAKER, ApplicantResidence.RURAL, false, allNo() + mapOf("bpl_card" to true))
        assertTrue("pmuy" in ids(poorWoman))
        assertFalse("pmuy" in ids(poorWoman.copy(conditions = poorWoman.conditions + mapOf("has_lpg_connection" to true))))
        assertFalse("pmuy" in ids(poorWoman.copy(conditions = poorWoman.conditions - "has_lpg_connection")))
    }

    @Test fun screeningQuestionIsTailoredToTheApplicant() {
        val man = upFarmer(emptyMap())
        val pendingMan = RuleFilter.pendingConditions(corpus, man)
        assertFalse(pendingMan.any { it.id in setOf("pregnant_or_lactating", "widow", "divorced_or_deserted", "woman_in_distress") })
        pendingMan.firstOrNull { it.id == "about_you" }?.let {
            assertFalse(it.question_en, it.question_en.contains("pregnant") || it.question_en.contains("widow"))
        }
        // A 66-year-old woman who says "yes, something applies" is never asked about pregnancy.
        val elder = Applicant("Tamil Nadu", 66, ApplicantGender.FEMALE, ApplicantCategory.GENERAL, IncomeBand(0, 59_999),
            ApplicantOccupation.RETIRED, ApplicantResidence.URBAN, false)
        val asked = ArrayList<String>(); val answers = HashMap<String, Boolean>()
        while (true) {
            val next = RuleFilter.pendingConditions(corpus, elder.copy(conditions = answers)).firstOrNull { it.id !in asked } ?: break
            asked += next.id
            if (next.id == "about_you") assertFalse(next.question_en, next.question_en.contains("pregnant"))
            answers[next.id] = next.members.isNotEmpty()   // Yes to screening questions, No to the rest
        }
        assertFalse(asked.toString(), "pregnant_or_lactating" in asked)
    }

    @Test fun tamilNaduOldAgePension() {
        val elder = Applicant("Tamil Nadu", 66, ApplicantGender.MALE, ApplicantCategory.GENERAL, IncomeBand(0, 59_999),
            ApplicantOccupation.RETIRED, ApplicantResidence.RURAL, false, allNo() + mapOf("bpl_card" to true))
        assertTrue("tn-old-age-pension" in ids(elder))
        assertFalse("tn-old-age-pension" in ids(elder.copy(age = 59)))
        assertFalse("tn-old-age-pension" in ids(elder.copy(occupation = ApplicantOccupation.SALARIED)))
        assertFalse("tn-old-age-pension" in ids(elder.copy(conditions = allNo())))
    }
}
