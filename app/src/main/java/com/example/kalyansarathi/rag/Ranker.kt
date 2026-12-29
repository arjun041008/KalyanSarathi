/** Deterministic ordering of rule-filter matches, the AI-skipped fallback list, and re-ranking for a chat question. */
package com.example.kalyansarathi.rag

/** Ranking without any network call. Plain, readable rules; see docs/ARCHITECTURE.md ("Ranking and fallback"). */
object Ranker {

    /**
     * Order for matches that already passed the strict [RuleFilter]: more [RuleFilter.PERSONAL] rules matched first
     * (occupation, category, minority, answered conditions), then more checked rules overall (occupation counts 3),
     * own-state schemes, a gender match, keyword overlap with [profileKeywords], then name.
     */
    fun initialOrder(matches: List<Match>, profileKeywords: Set<String> = emptySet()): List<Match> = matches.sortedWith(
        compareByDescending<Match> { personalRules(it) }
            .thenByDescending { ruleScore(it) }
            .thenBy { it.scheme.level != "state" }              // own-state schemes (the filter already removed other states)
            .thenByDescending { m -> m.reasons.any { it.kind == ReasonKind.GENDER_OK } }
            .thenBy { it.unansweredConditions.size }
            .thenByDescending { overlap(it.scheme, profileKeywords) }
            .thenBy { it.scheme.name }
    )

    /**
     * Cards to show when the AI step is skipped (offline, timeout, error): the first [max] of [ranked] that match at
     * least one personal rule. Fewer than [max] is fine; generic schemes are not used as padding. Only when nothing
     * personal matched at all, the first [GENERIC_FALLBACK] generic ones are shown so the screen is not empty.
     */
    fun fallback(ranked: List<Match>, max: Int = 10): List<Match> {
        val personal = ranked.filter { personalRules(it) > 0 }
        return if (personal.isNotEmpty()) personal.take(max) else ranked.take(minOf(max, GENERIC_FALLBACK))
    }

    const val GENERIC_FALLBACK = 3

    /** Re-rank for a follow-up question by how many of its words the scheme text contains. */
    fun byQuery(matches: List<Match>, question: String): List<Match> {
        val words = Tokens.of(question)
        // A Hindi question shares words only with the Hindi texts.
        fun score(s: Scheme) = maxOf(overlap(s, words), s.hindi?.let { overlap(it, words) } ?: 0)
        return matches.map { it to score(it.scheme) }.sortedWith(
            compareByDescending<Pair<Match, Int>> { it.second }
                .thenBy { it.first.unansweredConditions.size }
                .thenBy { it.first.scheme.name }
        ).map { it.first }
    }

    private fun ruleScore(m: Match) = m.reasons.fold(0) { sum, r -> sum + if (r.kind == ReasonKind.OCCUPATION_OK) 3 else 1 }

    fun personalRules(m: Match) = m.reasons.count { it.kind in RuleFilter.PERSONAL }

    /** How many of [words] appear in the scheme's name, tags, description and benefit texts. */
    fun overlap(s: Scheme, words: Set<String>): Int {
        if (words.isEmpty()) return 0
        val text = buildString {
            append(s.name).append(' ').append(s.name_hi.orEmpty()).append(' ')
            append(s.tags.joinToString(" ")).append(' ')
            append((s.description ?: s.summary)?.text.orEmpty()).append(' ')
            s.benefits.forEach { append(it.text).append(' ') }
        }
        val have = Tokens.of(text)
        return words.count { it in have }
    }

    /** Keywords describing the applicant, matched against scheme text. Small hand-made map, no stemming. */
    fun profileKeywords(a: Applicant): Set<String> {
        val words = HashSet<String>()
        words += when (a.occupation) {
            ApplicantOccupation.FARMER -> listOf("farmer", "farmers", "agriculture", "agricultural", "kisan")
            ApplicantOccupation.DAILY_WAGE_WORKER -> listOf("worker", "workers", "labour", "labourer", "wage")
            ApplicantOccupation.SELF_EMPLOYED -> listOf("entrepreneur", "enterprise", "business", "self-employed", "loan")
            ApplicantOccupation.STUDENT -> listOf("student", "students", "scholarship", "education")
            ApplicantOccupation.SALARIED -> listOf("employee", "employees", "salaried")
            ApplicantOccupation.UNEMPLOYED -> listOf("unemployed", "employment", "skill", "training")
            ApplicantOccupation.HOMEMAKER -> listOf("women", "woman", "mother", "family")
            ApplicantOccupation.RETIRED -> listOf("pension", "pensioner", "retired", "senior", "elderly", "old")
            ApplicantOccupation.OTHER -> emptyList()
        }
        if (a.gender == ApplicantGender.FEMALE) words += listOf("women", "woman", "girl", "girls", "mother")
        if (a.category != ApplicantCategory.GENERAL) words += a.category.name.lowercase()
        if (a.age >= 60) words += listOf("senior", "elderly", "old", "pension")
        return words.flatMap { Tokens.of(it) }.toSet()
    }
}

/** Lowercased word tokens. Splitting on non-letters keeps Devanagari words (letters plus vowel signs) whole. */
object Tokens {
    private val SPLIT = Regex("[^\\p{L}\\p{M}\\p{N}]+")
    private val STOPWORDS = setOf(
        "the", "and", "for", "are", "you", "your", "with", "that", "this", "from", "have", "has", "can", "who",
        "what", "how", "any", "all", "get", "under", "scheme", "yojana", "के", "की", "का", "है", "हैं", "में", "से",
        "को", "और", "या", "पर", "एक", "यह", "वह", "कि", "तो", "भी", "ने",
        "योजना", "योजनाओं", "लिए", "क्या", "कैसे", "कौन", "सी", "मुझे", "मैं", "मेरे", "इस", "इसके", "होगा", "करने", "वाली", "वाले"
    )

    fun of(text: String): Set<String> =
        text.lowercase().split(SPLIT).filter { it.length >= 2 && it !in STOPWORDS }.toSet()
}
