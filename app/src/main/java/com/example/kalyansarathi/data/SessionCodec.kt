/**
 * Pure helpers (no Android) that turn the stored profile into the retrieval input, encode the small lists kept in
 * ChatSession columns (plain strings avoid a Room TypeConverter), and save / restore the checked advice.
 */
package com.example.kalyansarathi.data

import com.example.kalyansarathi.rag.Applicant
import com.example.kalyansarathi.rag.ApplicantCategory
import com.example.kalyansarathi.rag.ApplicantGender
import com.example.kalyansarathi.rag.ApplicantOccupation
import com.example.kalyansarathi.rag.ApplicantResidence
import com.example.kalyansarathi.rag.IncomeBand
import com.example.kalyansarathi.rag.Match
import com.example.kalyansarathi.rag.Pick
import com.example.kalyansarathi.rag.WebAnswer
import com.google.gson.Gson

/** The one place the UI profile becomes the retrieval `Applicant`. */
fun UserProfile.toApplicant(conditions: Map<String, Boolean> = emptyMap()): Applicant = Applicant(
    state = state,
    age = age,
    gender = when (gender) {
        Gender.MALE -> ApplicantGender.MALE
        Gender.FEMALE -> ApplicantGender.FEMALE
        Gender.OTHER -> ApplicantGender.OTHER
    },
    category = when (category) {
        Category.GENERAL -> ApplicantCategory.GENERAL
        Category.OBC -> ApplicantCategory.OBC
        Category.SC -> ApplicantCategory.SC
        Category.ST -> ApplicantCategory.ST
    },
    income = IncomeBand(monthlyIncome.minInr, monthlyIncome.maxInr),
    occupation = when (occupation) {
        Occupation.FARMER -> ApplicantOccupation.FARMER
        Occupation.DAILY_WAGE_WORKER -> ApplicantOccupation.DAILY_WAGE_WORKER
        Occupation.SELF_EMPLOYED -> ApplicantOccupation.SELF_EMPLOYED
        Occupation.STUDENT -> ApplicantOccupation.STUDENT
        Occupation.SALARIED -> ApplicantOccupation.SALARIED
        Occupation.UNEMPLOYED -> ApplicantOccupation.UNEMPLOYED
        Occupation.HOMEMAKER -> ApplicantOccupation.HOMEMAKER
        Occupation.RETIRED -> ApplicantOccupation.RETIRED
        Occupation.OTHER -> ApplicantOccupation.OTHER
    },
    residence = if (livingArea == LivingArea.RURAL) ApplicantResidence.RURAL else ApplicantResidence.URBAN,
    minority = isMinority,
    conditions = conditions
)

fun encodeIds(ids: List<String>): String = ids.joinToString(",")

/** Saved ids, mapped through [SCHEME_ID_ALIASES] so renamed schemes still resolve. */
fun decodeIds(text: String): List<String> = text.split(",").filter { it.isNotBlank() }.map(::currentSchemeId)

/**
 * Old scheme id -> current id, so saved searches (scheme lists, advice, chat links) survive a rename in schemes.json.
 * Add an entry here when an id is renamed, e.g. "old-id" to "new-id". Ids should not normally change.
 */
val SCHEME_ID_ALIASES: Map<String, String> = emptyMap()

/** The current id for a saved one (follows [SCHEME_ID_ALIASES]). */
fun currentSchemeId(id: String, aliases: Map<String, String> = SCHEME_ID_ALIASES): String = aliases[id] ?: id

fun encodeConditions(answers: Map<String, Boolean>): String =
    answers.entries.joinToString(",") { "${it.key}=${if (it.value) 1 else 0}" }

/** "id=1,id=0" back to answers; pairs with any other value are skipped, never read as No. */
fun decodeConditions(text: String): Map<String, Boolean> =
    text.split(",").mapNotNull { pair ->
        val parts = pair.split("=")
        if (parts.size == 2 && parts[0].isNotBlank() && (parts[1] == "0" || parts[1] == "1")) parts[0] to (parts[1] == "1") else null
    }.toMap()

/**
 * The form answers only: the database id, the time and the display language are dropped, so the same answers given
 * in English and in Hindi count as the same search.
 */
fun UserProfile.answersKey(): UserProfile = copy(id = 0, timestamp = 0, preferredLanguage = Language.ENGLISH)

/**
 * The saved search that already holds the same form answers and the same conditional answers (whatever the
 * language), so re-saving identical answers can refresh that row instead of adding a duplicate.
 * [candidates] are (session, its profile).
 */
fun findDuplicateSession(candidates: List<Pair<ChatSession, UserProfile>>, profile: UserProfile, conditionAnswers: String): ChatSession? {
    val wanted = decodeConditions(conditionAnswers)
    val key = profile.answersKey()
    return candidates.firstOrNull { (session, saved) ->
        saved.answersKey() == key && decodeConditions(session.conditionAnswers) == wanted
    }?.first
}

// ---- saved advice (model-written text that already passed AdviceValidator) ----

private data class SavedCard(val fit: String?, val advice: String?, val docs: List<Int>?)
private data class SavedAdvice(val language: String, val cards: Map<String, SavedCard>)

/** The advice of [picks] as JSON, tagged with the language it is written in. Empty when no card has advice. */
fun encodeAdvice(language: Language, picks: List<Pick>): String {
    val cards = picks.filter { it.advice != null }
        .associate { it.match.scheme.id to SavedCard(it.fit, it.advice, it.keyDocuments) }
    return if (cards.isEmpty()) "" else Gson().toJson(SavedAdvice(language.name, cards))
}

/** The language the saved advice is written in, or null when there is none (old session, or unreadable text). */
fun adviceLanguage(text: String): Language? = readAdvice(text)?.let { saved -> Language.entries.firstOrNull { it.name == saved.language } }

/** Puts saved fit/advice back on [matches] (in that order). Cards without saved advice keep the stored scheme text. */
fun picksWithSavedAdvice(matches: List<Match>, text: String): List<Pick> {
    val cards = readAdvice(text)?.cards.orEmpty().mapKeys { currentSchemeId(it.key) }
    return matches.map { m ->
        val c = cards[m.scheme.id]
        // The doc positions must still exist in the scheme as it is now (the corpus may have been updated).
        if (c?.advice == null) Pick(m)
        else Pick(m, c.fit, c.advice, c.docs.orEmpty().filter { it in 1..m.scheme.documents.size })
    }
}

private fun readAdvice(text: String): SavedAdvice? =
    if (text.isBlank()) null else try { Gson().fromJson(text, SavedAdvice::class.java) } catch (e: Exception) { null }

/**
 * [existing] updated for a new result shown with the same answers: new time, language, scheme ids and advice.
 * Saved AI advice is never replaced by cards without advice (offline or AI-skipped re-run, or a rewrite whose every card
 * failed its checks): then only the time changes, so reopening still shows the AI cards.
 */
fun refreshedSession(existing: ChatSession, language: Language, picks: List<Pick>, now: Long): ChatSession {
    val advice = encodeAdvice(language, picks)
    if (advice.isEmpty() && existing.adviceJson.isNotBlank()) return existing.copy(timestamp = now)
    return existing.copy(timestamp = now, language = language, schemeIds = encodeIds(picks.map { it.match.scheme.id }), adviceJson = advice)
}

/** Saved chat without unanswered questions: a user message is kept only when an assistant message follows it. */
fun answeredOnly(messages: List<ChatMessage>): List<ChatMessage> =
    messages.filterIndexed { i, m -> !m.isFromUser || messages.getOrNull(i + 1)?.isFromUser == false }

/** The internet part of a chat answer as JSON for [ChatMessage.webJson]; "" when there is none. */
fun encodeWeb(web: WebAnswer?): String = if (web == null) "" else Gson().toJson(web)

/** Reads [encodeWeb]; null for "" or anything unreadable (a saved answer then shows without its internet part). */
fun decodeWeb(text: String): WebAnswer? =
    if (text.isBlank()) null else try { Gson().fromJson(text, WebAnswer::class.java)?.takeIf { it.text.isNotBlank() } } catch (e: Exception) { null }
