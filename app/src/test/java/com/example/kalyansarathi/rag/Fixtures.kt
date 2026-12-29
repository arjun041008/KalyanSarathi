/** Clearly fictitious schemes and applicants for unit tests. None of these are real schemes. */
package com.example.kalyansarathi.rag

fun testScheme(
    id: String,
    name: String = "Test Scheme $id (fixture, not a real scheme)",
    state: String? = null,
    eligibility: Eligibility = Eligibility(),
    apply: String? = null,
    description: String? = null,
    tags: List<String> = emptyList()
) = Scheme(
    id = id, name = name, level = if (state == null) "central" else "state", state = state,
    tags = tags, description = description?.let { Fact(it, "q") },
    benefits = listOf(Benefit("Fictitious benefit", "q")),
    apply_url = apply?.let { UrlFact(it, null, null, null) },
    source_url = "https://example.gov.in/$id", fetched_at = "x", last_verified = "x",
    eligibility = eligibility
)

fun testApplicant(
    state: String = "Delhi", age: Int = 30, gender: ApplicantGender = ApplicantGender.FEMALE,
    income: IncomeBand = IncomeBand(0, 100_000), conditions: Map<String, Boolean> = emptyMap(),
    minority: Boolean = false, category: ApplicantCategory = ApplicantCategory.GENERAL,
    occupation: ApplicantOccupation = ApplicantOccupation.FARMER, residence: ApplicantResidence = ApplicantResidence.RURAL
) = Applicant(state, age, gender, category, income, occupation, residence, minority, conditions)

fun testCorpus(vararg s: Scheme, conditions: List<ConditionInfo> = emptyList()) =
    Corpus(1, "x", Attribution("t", "t", "t"), conditions, s.toList())

/**
 * API key for the opt-in LIVE tests, read the same way as app/build.gradle.kts: the gitignored `.env`
 * (ANTHROPIC_API_KEY=...) first, then local.properties `anthropicApiKey`. Never printed. Empty when there is none.
 */
fun liveApiKey(): String {
    val env = java.io.File("../.env")
    if (env.exists()) {
        env.readLines().map { it.trim() }.firstOrNull { it.startsWith("ANTHROPIC_API_KEY=") }
            ?.substringAfter("=")?.trim()?.trim('"')?.takeIf { it.isNotEmpty() && it != "YOUR_ANTHROPIC_API_KEY_HERE" }
            ?.let { return it }
    }
    val local = java.io.File("../local.properties").takeIf { it.exists() } ?: return ""
    return java.util.Properties().apply { local.reader().use { load(it) } }.getProperty("anthropicApiKey").orEmpty()
}

/** The real bundled corpus (schemes, questions and Hindi texts), as the app loads it. */
fun realCorpus(): Corpus = CorpusLoader.load(
    java.io.File("src/main/assets/schemes.json").readBytes(), java.io.File("src/main/assets/questions.json").readBytes(),
    java.io.File("src/main/assets/schemes_hi.json").readBytes()
)
