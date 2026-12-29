/**
 * The contract between data, retrieval and UI: corpus models (mirroring assets/schemes.json and assets/questions.json, schema_version 2), the
 * [Applicant] built from the form, filter and assistant results, and the [KalyanRag] facade the ViewModel calls.
 * Implementations live in the other files of this package; see docs/ARCHITECTURE.md.
 */
package com.example.kalyansarathi.rag

import android.content.Context
import com.example.kalyansarathi.network.ErrorReason

// ---------- Corpus models (mirror assets/schemes.json + assets/questions.json, schema_version 2) ----------

data class Fact(val text: String, val quote: String)

data class UrlFact(val url: String, val quote: String?, val checked_at: String?, val http_status: Int?)

data class Eligibility(
    val states: List<String>? = null,
    val age_min: Int? = null,
    val age_max: Int? = null,
    val income_annual_max_inr: Long? = null,
    val genders: List<String>? = null,       // male | female | other
    val categories: List<String>? = null,    // general | obc | sc | st
    val minority_required: Boolean? = null,
    val occupations: List<String>? = null,   // see ARCHITECTURE.md
    val residence: String? = null,           // rural | urban
    val required_conditions: List<String> = emptyList(),     // must be answered Yes
    val unclear_rules: List<Fact> = emptyList(),
    val eligibility_quotes: Map<String, String> = emptyMap(),
    val categories_excluded: List<String>? = null,           // e.g. DNT scholarship: not for sc | st | obc
    /** Highest school class the scheme covers. The filter turns it into an age limit (RuleFilter.SCHOOL_AGE_ALLOWANCE). */
    val school_class_max: Int? = null,
    val required_no_conditions: List<String> = emptyList(),  // must be answered No (e.g. owns_pucca_house)
    /** Alternatives ("SC/ST OR woman", "BPL OR income up to Rs 21,000"): at least one must pass. One level only. */
    val any_of: List<Eligibility>? = null,
    /** Shown on the card, never used by the filter: rules already encoded above, or details that are not eligibility rules. */
    val notes: List<Fact> = emptyList()
)

/** Benefit with optional structured parts. Unknown parts are null. */
data class Benefit(
    val text: String,
    val quote: String,
    val amount_inr: Long? = null,
    val kind: String? = null,        // cash | loan | subsidy | insurance | pension | scholarship | in_kind | service | other
    val frequency: String? = null    // one_time | monthly | quarterly | yearly | per_event | other
)

/** One "how to apply" step. [url] is set only when the official page gives a link for exactly this step. */
data class ApplyStep(val text: String, val quote: String, val url: String? = null)

data class Helpline(val label: String, val number: String? = null, val url: String? = null, val quote: String? = null)

data class Scheme(
    val id: String,
    val name: String,
    val name_hi: String? = null,
    val level: String,                       // central | state
    val state: String? = null,
    val ministry: String? = null,            // ministry or department
    val tags: List<String> = emptyList(),
    val description: Fact? = null,           // concise description
    val summary: Fact? = null,               // kept for schema v1 files
    val benefits: List<Benefit> = emptyList(),
    val eligibility_text: List<Fact> = emptyList(),
    val exclusions: List<Fact> = emptyList(),
    val documents: List<Fact> = emptyList(),
    val apply_steps: List<ApplyStep> = emptyList(),
    val apply_url: UrlFact? = null,
    val helplines: List<Helpline> = emptyList(),
    val deadlines: List<Fact> = emptyList(), // application windows, last dates, scheme periods
    val source_url: String,
    val source_urls: List<String> = emptyList(),
    val fetched_at: String,
    val last_verified: String,
    val eligibility: Eligibility = Eligibility(),
    /** This scheme with its texts in Hindi (assets/schemes_hi.json), set by [CorpusLoader]. Rules, links and ids are the same. */
    val hindi: Scheme? = null
)

/** The scheme with its texts in [language]; English where there is no translation. */
fun Scheme.inLanguage(language: AnswerLanguage): Scheme = if (language == AnswerLanguage.HINDI) hindi ?: this else this

/**
 * A yes/no question. With [members] it is a screening question ("does any of these apply?"): No means No to every
 * member; Yes or "not sure" means the members are asked one by one. Schemes only ever require member ids.
 * [genders], [age_min], [age_max] say who the question can apply to (e.g. pregnancy: women 15-50); for anyone else
 * the answer is taken as No and it is never asked. [label_en]/[label_hi] are the short phrases a screening question
 * lists ("you have a disability"); the screening text is built from the members still relevant to this person.
 * [ask] false means the app never asks it (too sensitive, e.g. widowhood), so schemes that need it stay hidden.
 */
data class ConditionInfo(
    val id: String,
    val question_en: String,
    val question_hi: String,
    val members: List<String> = emptyList(),
    val genders: List<String>? = null,
    val age_min: Int? = null,
    val age_max: Int? = null,
    val label_en: String? = null,
    val label_hi: String? = null,
    val ask: Boolean? = null // null (missing in the JSON) means true
)

data class Attribution(val source_name: String, val source_site: String, val note: String, val source_name_hi: String? = null)

data class Corpus(
    val schema_version: Int,
    val generated_at: String,
    val attribution: Attribution,
    val conditions: List<ConditionInfo>,
    val schemes: List<Scheme>
)

// ---------- Applicant (built by the UI from its profile) ----------

enum class ApplicantGender { MALE, FEMALE, OTHER }
enum class ApplicantCategory { GENERAL, OBC, SC, ST }
enum class ApplicantOccupation { FARMER, DAILY_WAGE_WORKER, SELF_EMPLOYED, STUDENT, SALARIED, UNEMPLOYED, HOMEMAKER, RETIRED, OTHER }
enum class ApplicantResidence { RURAL, URBAN }

/** Annual household income band in rupees. maxInr == null means "no upper limit". */
data class IncomeBand(val minInr: Long, val maxInr: Long?)

data class Applicant(
    val state: String,                       // canonical name from the STATES list
    val age: Int,
    val gender: ApplicantGender,
    val category: ApplicantCategory,
    val income: IncomeBand,
    val occupation: ApplicantOccupation,
    val residence: ApplicantResidence,
    val minority: Boolean,
    /** Answers to conditional questions. Missing id = not answered (unknown). */
    val conditions: Map<String, Boolean> = emptyMap()
)

// ---------- Filter results ----------

/** Why a scheme matched. The UI localises [kind]; [detail] is English text for debugging and prompts. */
enum class ReasonKind { STATE_OK, AGE_OK, INCOME_OK, GENDER_OK, CATEGORY_OK, MINORITY_OK,
    OCCUPATION_OK, RESIDENCE_OK, CONDITION_OK }

data class Reason(val kind: ReasonKind, val detail: String, val quote: String? = null)

/**
 * A scheme whose every stated rule passes (strict, see RuleFilter). Rules the profile cannot decide are asked as
 * conditional questions; a condition answered No, or not answered, excludes the scheme.
 * [unansweredConditions] is only filled by the non-strict pass that computes the pending questions; it is empty in search results.
 */
data class Match(val scheme: Scheme, val reasons: List<Reason>, val unansweredConditions: List<String> = emptyList())

// ---------- Assistant results ----------

sealed class AnswerResult {
    /**
     * [text] comes from the scheme entries only (checked; [citedIds] are the entries used). [web] is set when the model
     * also used web search: those facts are kept apart (not checked) and shown with their sources.
     */
    data class Answer(val text: String, val citedIds: List<String>, val web: WebAnswer? = null) : AnswerResult()
    /** Model output rejected or model said it does not know. `message` is safe to show. */
    data class Refused(val message: String) : AnswerResult()
    /** [reason] says what went wrong (busy, timeout, offline, ...) so the UI can show a specific message. */
    data class Error(val message: String, val reason: ErrorReason = ErrorReason.OTHER) : AnswerResult()
}

// ---------- Internet part of a chat answer (web search). NOT covered by the no-invented-schemes guarantee ----------

/** A page the answer's internet part was based on, as reported by the API, never from model-typed text. */
data class WebSource(val title: String, val url: String)

/** What the chat agent found on the internet: shown under the checked answer with [sources]. */
data class WebAnswer(val text: String, val sources: List<WebSource>)

enum class AnswerLanguage { ENGLISH, HINDI }

data class ChatTurn(val fromUser: Boolean, val text: String)

// ---------- Facade used by the UI ----------

interface KalyanRag {
    /** Loads schemes.json and questions.json from assets (idempotent, call off the main thread). */
    suspend fun load(): Corpus

    /** Deterministic filter + initial ranking (no network). */
    suspend fun search(applicant: Applicant): List<Match>

    /**
     * Picks the 8-10 schemes that fit [applicant] best out of [matches] (the ranked rule-filter result).
     * Never throws: any failure returns [Ranker.fallback] (personal matches only, up to 10). See SchemeSelector.
     */
    suspend fun select(applicant: Applicant, matches: List<Match>, language: AnswerLanguage): Selection

    /** Conditional questions worth asking now: required by schemes that survive the filter and not yet answered. */
    suspend fun pendingConditions(applicant: Applicant): List<ConditionInfo>

    /**
     * Rewrites the advice of the cards already shown in [language], keeping the same schemes in the same order
     * (no new selection). Cards whose text fails the checks, or all cards if the call fails, come back with stored text.
     */
    suspend fun translateAdvice(applicant: Applicant, picks: List<Pick>, language: AnswerLanguage): AdviceRewrite

    /**
     * Grounded follow-up with the same grounding as the results: the [applicant] profile, the [shortlist] of cards
     * shown for this search, plus the [retrieved] rule-filtered matches re-ranked by the words of [question].
     * The answer uses these entries; the model may also use web search for what they do not cover, returned separately in [AnswerResult.Answer.web].
     */
    suspend fun ask(
        applicant: Applicant,
        shortlist: List<Match>,
        retrieved: List<Match>,
        question: String,
        history: List<ChatTurn>,
        language: AnswerLanguage
    ): AnswerResult

    /** Short plain-language explanation of one retrieved scheme in the chosen language (grounded). */
    suspend fun explain(match: Match, language: AnswerLanguage): AnswerResult
}

fun createKalyanRag(context: Context): KalyanRag = DefaultKalyanRag(context.applicationContext)
