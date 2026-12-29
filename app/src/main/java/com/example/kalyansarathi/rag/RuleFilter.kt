/** Strict, deterministic eligibility filter and the adaptive list of conditional questions still worth asking. */
package com.example.kalyansarathi.rag

/**
 * Deterministic eligibility filter. The LLM never decides eligibility. Pure Kotlin.
 *
 * STRICT (owner decision): a scheme is shown only when every stated rule passes.
 * - A condition the scheme needs that is answered No, or not answered ("don't know"), excludes it.
 * - A scheme that still has [Eligibility.unclear_rules] (criteria the app cannot check) is shown only when at least one
 *   [PERSONAL] rule matched, so a vague scheme never reaches someone just because nothing excluded it.
 * - Income: the scheme is excluded only when the lowest annual value of the user's band is above the cap.
 * The non-strict pass ([pendingConditions]) treats unanswered conditions as still possible, to decide which questions to ask.
 */
object RuleFilter {

    /** A school-class scheme is excluded when age > highest class + this. Class 1 starts at about 6, plus 2 years of slack. */
    const val SCHOOL_AGE_ALLOWANCE = 8

    /** Rules about this person's situation (not just state, age, income or gender). */
    val PERSONAL = setOf(ReasonKind.OCCUPATION_OK, ReasonKind.CATEGORY_OK, ReasonKind.MINORITY_OK, ReasonKind.CONDITION_OK)

    /** Schemes whose every stated rule passes for [applicant] (strict: unanswered conditions exclude). */
    fun filter(corpus: Corpus, applicant: Applicant): List<Match> {
        val a = withGroupAnswers(corpus, applicant)
        return corpus.schemes.mapNotNull { evaluate(it, a) }
    }

    /**
     * Answers as the filter sees them: a screening question answered No means No to each of its members, and a question
     * that cannot apply to this person (e.g. pregnancy for a man or a 66-year-old) is No. An explicit answer always wins.
     */
    fun withGroupAnswers(corpus: Corpus, a: Applicant): Applicant {
        val implied = HashMap<String, Boolean>()
        corpus.conditions.filter { it.members.isNotEmpty() && a.conditions[it.id] == false }.forEach { g -> g.members.forEach { implied[it] = false } }
        corpus.conditions.filter { !appliesTo(it, a) }.forEach { implied[it.id] = false }
        return if (implied.isEmpty()) a else a.copy(conditions = implied + a.conditions)
    }

    /** Whether question [c] can apply to [a] at all (gender and age bounds of the question). */
    fun appliesTo(c: ConditionInfo, a: Applicant): Boolean =
        (c.genders == null || c.genders.any { it.equals(a.gender.name, ignoreCase = true) }) &&
            (c.age_min == null || a.age >= c.age_min) && (c.age_max == null || a.age <= c.age_max)

    /** Null = excluded. With [strict] false, unanswered conditions are collected instead of excluding (for questions). */
    fun evaluate(scheme: Scheme, a: Applicant, strict: Boolean = true): Match? {
        val e = scheme.eligibility
        val reasons = ArrayList<Reason>()
        val unanswered = ArrayList<String>()

        if (!stateOk(scheme, a, reasons)) return null
        if (!rulesOk(e, a, strict, reasons, unanswered)) return null

        val alternatives = e.any_of.orEmpty()
        if (alternatives.isNotEmpty()) {
            val alt = bestAlternative(alternatives, a, strict) ?: return null
            reasons += alt.first
            unanswered += alt.second
        }

        // Undecidable criteria remain: only show the scheme when something specific to this person matched.
        // In the question pass, a pending condition could still provide that match.
        if (e.unclear_rules.isNotEmpty() && reasons.none { it.kind in PERSONAL } && (strict || unanswered.isEmpty())) return null
        return Match(scheme, reasons, unanswered.distinct())
    }

    /**
     * Questions that could still change the result, in vocabulary order: conditions needed by schemes that can still
     * pass and not yet answered. When two or more members of an unanswered screening question are needed, the
     * screening question is asked instead of them. Questions marked ask=false are never offered. Call again after every answer: the list shrinks as schemes drop out.
     */
    fun pendingConditions(corpus: Corpus, applicant: Applicant): List<ConditionInfo> {
        // A never-asked condition can never be met, so nothing else is asked for the sake of a scheme that needs it.
        val neverMet = corpus.conditions.filter { it.ask == false }.associate { it.id to false }
        val a = withGroupAnswers(corpus, applicant).let { it.copy(conditions = neverMet + it.conditions) }
        val needed = corpus.schemes.mapNotNull { evaluate(it, a, strict = false) }.flatMap { it.unansweredConditions }.toSet()
        val byId = corpus.conditions.associateBy { it.id }
        val groups = corpus.conditions.filter { it.members.isNotEmpty() }
        val askedAsGroup = groups.filter { g -> a.conditions[g.id] == null && g.members.count { it in needed } >= 2 }
        val covered = askedAsGroup.flatMap { it.members }.toSet()
        return corpus.conditions.mapNotNull { c ->
            when {
                c.members.isNotEmpty() -> if (c in askedAsGroup) tailored(c, c.members.filter { it in needed }.mapNotNull { byId[it] }) else null
                c.id in needed && c.id !in covered -> c
                else -> null
            }
        }
    }

    /** A screening question that lists only [members] (the ones still relevant), when they all have short labels. */
    private fun tailored(group: ConditionInfo, members: List<ConditionInfo>): ConditionInfo {
        if (members.any { it.label_en == null || it.label_hi == null }) return group
        return group.copy(
            question_en = "Does any of these apply to you: " + joinOr(members.map { it.label_en!! }, "or") + "?",
            question_hi = "क्या इनमें से कोई बात आप पर लागू होती है: " + joinOr(members.map { it.label_hi!! }, "या") + "?"
        )
    }

    private fun joinOr(items: List<String>, or: String) =
        if (items.size <= 1) items.joinToString() else items.dropLast(1).joinToString(", ") + ", $or " + items.last()

    private fun stateOk(scheme: Scheme, a: Applicant, reasons: MutableList<Reason>): Boolean {
        val states = scheme.eligibility.states
        if (states != null) {
            // An explicit residency list wins over the scheme's own state.
            if (states.none { it.equals(a.state, ignoreCase = true) }) return false
            // Central schemes that list states are still filtered, but "your state" is not a selling point there.
            if (scheme.level == "state") reasons += reason(scheme.eligibility, ReasonKind.STATE_OK, "Available to residents of ${a.state}", "states")
        } else if (scheme.level == "state") {
            // Curated state schemes often have no quoted state rule; the scheme's own state is the implicit rule.
            // A state scheme with no state at all is an invalid record: never show it.
            if (scheme.state == null || !scheme.state.equals(a.state, ignoreCase = true)) return false
            reasons += reason(scheme.eligibility, ReasonKind.STATE_OK, "Available to residents of ${a.state}", "states")
        }
        return true
    }

    /** Every structured rule of [e] except states and any_of. Appends reasons and (non-strict) unanswered ids. */
    private fun rulesOk(e: Eligibility, a: Applicant, strict: Boolean, reasons: MutableList<Reason>, unanswered: MutableList<String>): Boolean {
        fun ok(kind: ReasonKind, detail: String, field: String) { reasons += reason(e, kind, detail, field) }

        if (e.age_min != null || e.age_max != null) {
            if (e.age_min != null && a.age < e.age_min) return false
            if (e.age_max != null && a.age > e.age_max) return false
            val range = when {
                e.age_min != null && e.age_max != null -> "${e.age_min}-${e.age_max}"
                e.age_min != null -> "${e.age_min} or older"
                else -> "up to ${e.age_max}"
            }
            ok(ReasonKind.AGE_OK, "Your age (${a.age}) fits the age limit: $range", if (e.age_min != null) "age_min" else "age_max")
        }
        // No tick: a typical school age is a plausibility check, not a stated rule.
        e.school_class_max?.let { if (a.age > it + SCHOOL_AGE_ALLOWANCE) return false }

        e.income_annual_max_inr?.let { cap ->
            val band = a.income
            // Only the band's lowest value decides. A cap inside the band keeps the scheme and shows no tick.
            if (band.minInr > cap) return false
            if (band.maxInr != null && band.maxInr <= cap) {
                ok(ReasonKind.INCOME_OK, "Your household income band is within the limit of Rs $cap per year", "income_annual_max_inr")
            }
        }

        e.genders?.let { genders ->
            if (genders.none { it.equals(a.gender.name, ignoreCase = true) }) return false
            ok(ReasonKind.GENDER_OK, "Open to ${a.gender.name.lowercase()} applicants (scheme lists: ${genders.joinToString()})", "genders")
        }
        e.categories?.let { cats ->
            if (cats.none { it.equals(a.category.name, ignoreCase = true) }) return false
            ok(ReasonKind.CATEGORY_OK, "Open to your category (${a.category.name}); scheme lists: ${cats.joinToString()}", "categories")
        }
        e.categories_excluded?.let { cats -> if (cats.any { it.equals(a.category.name, ignoreCase = true) }) return false }
        if (e.minority_required == true) {
            if (!a.minority) return false
            ok(ReasonKind.MINORITY_OK, "For minority community applicants", "minority_required")
        }
        e.occupations?.let { occ ->
            if (occ.none { it.equals(a.occupation.name, ignoreCase = true) }) return false
            ok(ReasonKind.OCCUPATION_OK, "Meant for your occupation (${a.occupation.name.lowercase()})", "occupations")
        }
        e.residence?.let { res ->
            if (!res.equals(a.residence.name, ignoreCase = true)) return false
            ok(ReasonKind.RESIDENCE_OK, "For ${res.lowercase()} residents, which matches you", "residence")
        }

        for (id in e.required_conditions) {
            when (a.conditions[id]) {
                true -> reasons += Reason(ReasonKind.CONDITION_OK, "Condition met: $id", conditionQuote(e, "required_conditions", id))
                false -> return false
                null -> if (strict) return false else unanswered += id
            }
        }
        // Must be answered No. No tick: the card label says "you answered yes", which would be wrong here.
        for (id in e.required_no_conditions) {
            when (a.conditions[id]) {
                false -> Unit
                true -> return false
                null -> if (strict) return false else unanswered += id
            }
        }
        return true
    }

    /**
     * The first alternative that passes with no unanswered condition, as (reasons, unanswered). In the non-strict pass,
     * if none passes outright, every alternative that could still pass contributes its unanswered conditions.
     */
    private fun bestAlternative(alternatives: List<Eligibility>, a: Applicant, strict: Boolean): Pair<List<Reason>, List<String>>? {
        var possible: Pair<List<Reason>, MutableList<String>>? = null
        for (alt in alternatives) {
            val reasons = ArrayList<Reason>()
            val unanswered = ArrayList<String>()
            if (alt.states != null && alt.states.none { it.equals(a.state, ignoreCase = true) }) continue
            if (!rulesOk(alt, a, strict, reasons, unanswered)) continue
            if (unanswered.isEmpty()) return reasons to emptyList()
            if (possible == null) possible = reasons to unanswered else possible.second += unanswered
        }
        return possible
    }

    private fun reason(e: Eligibility, kind: ReasonKind, detail: String, field: String) = Reason(kind, detail, e.eligibility_quotes[field])

    /** Quote keys used by the corpus: "required_conditions:<id>", plain "required_conditions", or the bare id. */
    private fun conditionQuote(e: Eligibility, field: String, id: String) =
        e.eligibility_quotes["$field:$id"] ?: e.eligibility_quotes[field] ?: e.eligibility_quotes[id]
}
