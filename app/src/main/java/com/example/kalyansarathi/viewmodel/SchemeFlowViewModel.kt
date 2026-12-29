/**
 * The search flow after the form is submitted. One instance is shared by the Conditions, Results,
 * Follow-up and History screens (activity scoped). The UI never talks to the AI service or the network directly:
 * everything goes through the injected [KalyanRag] facade.
 *
 * Public API (all non-blocking, results arrive through the StateFlows):
 *  - language / toggleLanguage() / setLanguage(l)
 *  - startSearch(profile): asks KalyanRag.pendingConditions; if none -> straight to results. The extra questions are
 *      always asked; after "Change my answers" with the same form, the earlier choices are pre-selected.
 *      flow: Loading -> Conditions(questions, index) -> Results(matches, attribution) | Failure(kind)
 *      then: Selecting (one model call picks the best 8-10 AND writes personalised advice for them; skipped when 10 or
 *      fewer matches or offline) -> Results. Results.ai says whether the AI step ran or why the rule-based list is shown.
 *      Changing the language on the results screen keeps the SAME cards in the same order and only rewrites their
 *      advice in the new language (cached per language); [writingAdvice] is true meanwhile and the cards stay on screen.
 *  - answerCondition(true|false|null)   null = skip. Answers go into Applicant.conditions.
 *  - retry(): repeats the last step that failed (search or reopening a session).
 *  - explain(match): per-card "explain in <language>"; progress in [explanations] keyed by scheme id.
 *  - ask(question): grounded follow-up with the same grounding as the results (profile + condition answers, the
 *      shown cards, retrieval over every rule-filtered match); appends to [chat]. Refused/errors are shown as chat items.
 *      The chat agent may also use web search for what the entries do not cover; that part arrives separately
 *      (ChatItem.web), is shown as one more paragraph with its sources and is saved with the answer, never treated as a scheme.
 *  - openSession(sessionId): reopens a saved search from history (recomputes from the stored profile).
 *  - reset(): back to Idle (new search).
 * Searches and chat turns are saved to Room (profile + session + messages) when results are shown.
 */
package com.example.kalyansarathi.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.kalyansarathi.data.ChatMessage
import com.example.kalyansarathi.data.ChatSession
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.data.UserProfile
import com.example.kalyansarathi.data.adviceLanguage
import com.example.kalyansarathi.data.answeredOnly
import com.example.kalyansarathi.data.answersKey
import com.example.kalyansarathi.data.decodeConditions
import com.example.kalyansarathi.data.decodeIds
import com.example.kalyansarathi.data.decodeWeb
import com.example.kalyansarathi.data.encodeAdvice
import com.example.kalyansarathi.data.encodeConditions
import com.example.kalyansarathi.data.encodeIds
import com.example.kalyansarathi.data.encodeWeb
import com.example.kalyansarathi.data.picksWithSavedAdvice
import com.example.kalyansarathi.data.refreshedSession
import com.example.kalyansarathi.data.toApplicant
import com.example.kalyansarathi.network.ErrorReason
import com.example.kalyansarathi.rag.AnswerLanguage
import com.example.kalyansarathi.rag.AnswerResult
import com.example.kalyansarathi.rag.Applicant
import com.example.kalyansarathi.rag.ChatTurn
import com.example.kalyansarathi.rag.KalyanRag
import com.example.kalyansarathi.rag.Match
import com.example.kalyansarathi.rag.Pick
import com.example.kalyansarathi.rag.Ranker
import com.example.kalyansarathi.rag.ReplyLanguage
import com.example.kalyansarathi.rag.SELECT_MAX
import com.example.kalyansarathi.repository.KalyanSarathiRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Longest the chat waits for an answer before showing the friendly error. */
const val CHAT_TIMEOUT_MS = 50_000L   // covers SchemeAssistant's 25 s call + one 20 s retry
/** After this long the thinking bubble adds a "still working" line. */
const val CHAT_SLOW_HINT_MS = 15_000L

/** Activity-scoped state machine for everything after the form; see the file comment for its public API. */
class SchemeFlowViewModel(
    private val repository: KalyanSarathiRepository,
    private val rag: KalyanRag,
    private val isOnline: () -> Boolean = { true }
) : ViewModel() {

    private val _language = MutableStateFlow(Language.ENGLISH)
    val language: StateFlow<Language> = _language.asStateFlow()

    private val _flow = MutableStateFlow<FlowState>(FlowState.Idle)
    val flow: StateFlow<FlowState> = _flow.asStateFlow()

    private val _chat = MutableStateFlow<List<ChatItem>>(emptyList())
    val chat: StateFlow<List<ChatItem>> = _chat.asStateFlow()

    private val _isAsking = MutableStateFlow(false)
    val isAsking: StateFlow<Boolean> = _isAsking.asStateFlow()

    private val _explanations = MutableStateFlow<Map<String, Explanation>>(emptyMap())
    val explanations: StateFlow<Map<String, Explanation>> = _explanations.asStateFlow()

    private val _writingAdvice = MutableStateFlow(false)
    /**
     * True while the advice of the cards on the results screen is being rewritten in the newly selected language.
     * The Results state (same cards, same order) stays on screen meanwhile: show a small "translating" note, not a loader.
     */
    val writingAdvice: StateFlow<Boolean> = _writingAdvice.asStateFlow()

    private val _adviceRewriteFailed = MutableStateFlow<ErrorReason?>(null)
    /**
     * Set when rewriting the advice in the newly selected language failed (busy, timeout, offline ...). The cards then
     * keep their advice in the PREVIOUS language; show a notice with this reason and a "Try again" button
     * ([retryAdviceRewrite]). Nothing is saved in that case. Null otherwise.
     */
    val adviceRewriteFailed: StateFlow<ErrorReason?> = _adviceRewriteFailed.asStateFlow()

    /** "Try again" on the advice-rewrite notice. */
    fun retryAdviceRewrite() {
        if (!_writingAdvice.value) rewriteAdvice()
    }

    private val _profile = MutableStateFlow<UserProfile?>(null)
    /** Profile of the search being shown (used to pre-fill the form when the user edits answers). */
    val profile: StateFlow<UserProfile?> = _profile.asStateFlow()

    private var answers = mutableMapOf<String, Boolean>()
    private var sessionId: Long? = null
    private var profileId: Long? = null
    private var retryAction: () -> Unit = {}
    /** The latest results, kept so the cards can be rewritten in another language. */
    private var shownResults: FlowState.Results? = null
    /** The shown cards with their advice per language, for this search only (switching back costs no call). */
    private var adviceByLanguage = mutableMapOf<Language, List<Pick>>()

    /**
     * Bumped whenever a new search/session starts. Every async job remembers the value it started with and drops
     * its result if it changed, so a slow answer can never land in a different session.
     */
    private var generation = 0

    fun toggleLanguage() = setLanguage(if (_language.value == Language.ENGLISH) Language.HINDI else Language.ENGLISH)

    /** Switches the app language; on the results screen the same cards get their advice rewritten. */
    fun setLanguage(language: Language) {
        if (language == _language.value) return
        _language.value = language
        // Explanations are in the previous language (and would be read with the wrong voice): ask again if wanted.
        _explanations.value = emptyMap()
        // The advice is written in one language; on the results screen it is written again in the new one (cached per language).
        if (shownResults != null && _flow.value !is FlowState.Failure) rewriteAdvice()
    }

    /** Forgets the current search, chat and explanations (back to Idle). */
    fun reset() {
        generation++
        _isAsking.value = false
        _flow.value = FlowState.Idle
        _chat.value = emptyList()
        _explanations.value = emptyMap()
        answers = mutableMapOf()
        sessionId = null
        profileId = null
        shownResults = null
        adviceByLanguage = mutableMapOf()
        _writingAdvice.value = false
        _adviceRewriteFailed.value = null
    }

    /** Starts a search with no condition answers yet. */
    fun startSearch(profile: UserProfile) {
        // Same form answers as the search being shown ("Change my answers"): the extra questions are asked AGAIN so any
        // of them can be changed, with the earlier choice pre-selected. (Reusing them silently left no way to change one.)
        val previous = if (_profile.value?.sameAnswersAs(profile) == true) answers.toMap() else emptyMap()
        reset()
        _profile.value = profile
        retryAction = { startSearch(profile) }
        _flow.value = FlowState.Loading
        val gen = generation
        viewModelScope.launch {
            try {
                val questions = rag.pendingConditions(profile.toApplicant())
                if (gen != generation) return@launch
                if (questions.isEmpty()) showResults(profile, save = true)
                else _flow.value = FlowState.Conditions(questions, 0, previous = previous)
            } catch (e: Exception) {
                if (gen == generation) _flow.value = FlowState.Failure(FailureKind.DATA_UNAVAILABLE)
            }
        }
    }

    /**
     * [answer] null means the user skipped the question ("not sure"): schemes that need it are excluded, but a skipped
     * screening question asks its members one by one. Adaptive: after every answer the pending questions are computed
     * again, so a question that can no longer change any result is not asked.
     */
    fun answerCondition(answer: Boolean?) {
        val state = _flow.value as? FlowState.Conditions ?: return
        val question = state.questions[state.index]
        val stored = storedAnswer(question, answer)
        if (stored != null) answers[question.id] = stored else answers.remove(question.id)
        val profile = _profile.value ?: return
        val gen = generation
        viewModelScope.launch {
            // If this fails, keep the list we have: asking a question that no longer matters is harmless.
            val pending = try { rag.pendingConditions(profile.toApplicant(answers)) } catch (e: Exception) { null }
            if (gen != generation || _flow.value !== state) return@launch   // a newer tap or search won
            val questions = if (pending == null) state.questions else nextQuestions(state.questions, state.index, pending)
            answers = answersStillAsked(answers, state.questions, questions).toMutableMap()
            val next = state.index + 1
            if (next < questions.size) {
                _flow.value = state.copy(questions = questions, index = next, answers = answers.toMap())
            } else {
                runResults(profile)
            }
        }
    }

    /** Back inside the conditional questions: step to the previous question (answers kept). False on the first one. */
    fun previousCondition(): Boolean {
        val state = _flow.value as? FlowState.Conditions ?: return false
        if (state.index == 0) return false
        _flow.value = state.copy(index = state.index - 1, answers = answers.toMap())
        return true
    }

    private fun runResults(profile: UserProfile) {
        _flow.value = FlowState.Loading
        retryAction = { runResults(profile) }   // keeps the answers already given
        viewModelScope.launch { showResults(profile, save = true) }
    }

    /** Repeats the last step that failed (search, results, or reopening a session). */
    fun retry() = retryAction()

    private suspend fun showResults(profile: UserProfile, save: Boolean) {
        val gen = generation
        _flow.value = FlowState.Loading
        try {
            val applicant = profile.toApplicant(answers)
            val matches = rag.search(applicant)
            val corpus = rag.load()
            if (gen != generation) return
            var language = _language.value
            var (picks, ai) = choosePicks(applicant, matches, language)
            if (gen != generation) return
            // AI step skipped (offline, busy ...) but these same answers were saved earlier WITH AI advice: show that
            // instead of the rule-based fallback, and keep it in history.
            if (ai is AiStatus.Skipped) savedAiPicks(profile, matches)?.let { (savedPicks, savedLanguage) ->
                picks = savedPicks; ai = AiStatus.Ran; language = savedLanguage
            }
            if (gen != generation) return
            if (save) saveSession(profile, picks, language)
            adviceByLanguage[language] = picks
            show(FlowState.Results(matches, picks, corpus.attribution, ai))
            // The user switched language while the model was choosing (or the saved advice is in the other language):
            // keep these cards, only rewrite their advice.
            if (language != _language.value) rewriteAdvice()
        } catch (e: Exception) {
            if (gen == generation) _flow.value = FlowState.Failure(FailureKind.DATA_UNAVAILABLE)
        }
    }

    /** The saved AI cards (and their language) for the same form and condition answers, if that search had advice. */
    private suspend fun savedAiPicks(profile: UserProfile, matches: List<Match>): Pair<List<Pick>, Language>? = runCatching {
        val saved = repository.findSavedSearch(profile, encodeConditions(answers)) ?: return@runCatching null
        val savedIn = adviceLanguage(saved.adviceJson) ?: return@runCatching null
        val kept = decodeIds(saved.schemeIds).mapNotNull { sid -> matches.firstOrNull { it.scheme.id == sid } }
        val picks = picksWithSavedAdvice(kept.take(SELECT_MAX), saved.adviceJson)
        if (picks.none { it.advice != null }) null else picks to savedIn
    }.getOrNull()

    private fun show(results: FlowState.Results) {
        shownResults = results
        _flow.value = results
    }

    /**
     * The cards to show and whether the AI chose them. The model call only happens when there is something to choose
     * from and the phone is online; otherwise (or if the call fails) this is [Ranker.fallback] (personal matches only) with stored text,
     * and [AiStatus.Skipped] says why (the UI shows a short note, not an error).
     */
    private suspend fun choosePicks(applicant: Applicant, matches: List<Match>, language: Language): Pair<List<Pick>, AiStatus> {
        if (matches.size <= SELECT_MAX) return Ranker.fallback(matches, SELECT_MAX).map { Pick(it) } to AiStatus.NotNeeded
        if (!isOnline()) return Ranker.fallback(matches, SELECT_MAX).map { Pick(it) } to AiStatus.Skipped(ErrorReason.OFFLINE)
        _flow.value = FlowState.Selecting
        val s = rag.select(applicant, matches, language.toAnswerLanguage())
        return s.picks to if (s.fromModel) AiStatus.Ran else AiStatus.Skipped(s.failure ?: ErrorReason.OTHER)
    }

    /**
     * After a language switch: the SAME cards in the same order, only their advice rewritten in the new language
     * (cached per language for this search). The cards stay on screen while [writingAdvice] is true.
     */
    private fun rewriteAdvice() {
        val base = shownResults ?: return
        val profile = _profile.value ?: return
        val language = _language.value
        val gen = generation
        _adviceRewriteFailed.value = null
        adviceByLanguage[language]?.let { cached ->
            _writingAdvice.value = false
            show(base.copy(picks = cached))
            viewModelScope.launch { saveAdvice(cached, language) }
            return
        }
        // Translate from the cards that still have model text (the current ones may already be stored text).
        val source = adviceByLanguage.values.firstOrNull { list -> list.any { it.advice != null } } ?: return
        if (!isOnline()) {
            // Keep the previous-language advice on screen with a notice and "Try again"; nothing is saved.
            _writingAdvice.value = false
            _adviceRewriteFailed.value = ErrorReason.OFFLINE
            show(base.copy(picks = source))
            return
        }
        _writingAdvice.value = true
        viewModelScope.launch {
            // The Results state stays, so the cards and the follow-up chat keep working while the advice is rewritten.
            val rewrite = rag.translateAdvice(profile.toApplicant(answers), source, language.toAnswerLanguage())
            // A newer search, or another language switch, owns the screen now.
            if (gen != generation || language != _language.value) return@launch
            _writingAdvice.value = false
            val failure = rewrite.failure
            if (failure != null) {
                // Keep the previous-language advice (not stored text) and say why; the saved session stays as it was.
                logWarning("advice rewrite failed: $failure")
                _adviceRewriteFailed.value = failure
                show(base.copy(picks = source))
                return@launch
            }
            adviceByLanguage[language] = rewrite.picks
            show(base.copy(picks = rewrite.picks))
            saveAdvice(rewrite.picks, language)
        }
    }

    private suspend fun saveAdvice(picks: List<Pick>, language: Language) {
        val id = sessionId ?: return
        runCatching {
            repository.getChatSessionById(id)?.let { repository.updateChatSession(refreshedSession(it, language, picks, it.timestamp)) }
        }
    }

    // History is a convenience: if saving fails the user still gets their results.
    private suspend fun saveSession(profile: UserProfile, picks: List<Pick>, language: Language) {
        runCatching {
            val encodedAnswers = encodeConditions(answers)
            val ids = encodeIds(picks.map { it.match.scheme.id })
            // Same answers saved before: refresh that row (new time, current schemes) instead of listing it twice.
            val existing = repository.findSavedSearch(profile, encodedAnswers)
            if (existing != null) {
                // Never replaces saved AI advice with advice-less (rule-based) cards; see refreshedSession.
                repository.updateChatSession(refreshedSession(existing, language, picks, System.currentTimeMillis()))
                profileId = existing.userProfileId
                sessionId = existing.id
                return@runCatching
            }
            val newProfileId = repository.insertUserProfile(profile)
            profileId = newProfileId
            sessionId = repository.insertChatSession(
                ChatSession(
                    userProfileId = newProfileId,
                    title = profile.state,
                    language = language,
                    schemeIds = ids,
                    conditionAnswers = encodedAnswers,
                    adviceJson = encodeAdvice(language, picks)
                )
            )
        }
    }

    /** Reopens a saved search: recomputes matches from the stored profile and reuses saved cards, advice and chat. */
    fun openSession(id: Long) {
        retryAction = { openSession(id) }
        generation++
        _writingAdvice.value = false
        _adviceRewriteFailed.value = null
        _isAsking.value = false
        _flow.value = FlowState.Loading
        val gen = generation
        viewModelScope.launch {
            try {
                val session = repository.getChatSessionById(id)
                val profile = session?.let { repository.getUserProfileById(it.userProfileId) }
                if (gen != generation) return@launch
                if (session == null || profile == null) {
                    _flow.value = FlowState.Failure(FailureKind.DATA_UNAVAILABLE)
                    return@launch
                }
                val savedConditions = decodeConditions(session.conditionAnswers)
                val all = rag.search(profile.toApplicant(savedConditions))
                val corpus = rag.load()
                if (gen != generation) return@launch
                _explanations.value = emptyMap()
                answers = savedConditions.toMutableMap()
                sessionId = session.id
                profileId = session.userProfileId
                _profile.value = profile
                val saved = repository.getChatMessagesBySessionId(session.userProfileId)
                // Answers keep their official-page links: the cited ids were saved with the message.
                // A question saved without an answer (older versions saved it before the answer came) is left out.
                _chat.value = answeredOnly(saved).map { m ->
                    val citedIds = decodeIds(m.citedIds)
                    val cited = citedIds.mapNotNull { sid -> all.firstOrNull { it.scheme.id == sid } }
                    ChatItem(m.isFromUser, m.message, cited = cited, web = decodeWeb(m.webJson), citesScheme = citedIds.isNotEmpty())
                }
                // Recomputed from the stored profile; keep the saved order/subset if those schemes still exist.
                val savedIds = decodeIds(session.schemeIds)
                val kept = savedIds.mapNotNull { sid -> all.firstOrNull { it.scheme.id == sid } }
                // Old sessions saved every match; only the first SELECT_MAX are shown. Saved advice is reused, no model call,
                // when it is in the language now selected; if not, it is written again in that language below.
                val shown = picksWithSavedAdvice(kept.ifEmpty { all }.take(SELECT_MAX), session.adviceJson)
                val ai = when {
                    all.size <= SELECT_MAX -> AiStatus.NotNeeded
                    shown.any { it.advice != null } -> AiStatus.Ran
                    else -> AiStatus.Skipped(ErrorReason.OTHER)   // saved when the AI step had been skipped
                }
                val savedIn = adviceLanguage(session.adviceJson)
                adviceByLanguage = mutableMapOf()
                if (savedIn != null) adviceByLanguage[savedIn] = shown
                show(FlowState.Results(all, shown, corpus.attribution, ai))
                if (savedIn != null && savedIn != _language.value) rewriteAdvice()
            } catch (e: Exception) {
                if (gen == generation) _flow.value = FlowState.Failure(FailureKind.DATA_UNAVAILABLE)
            }
        }
    }

    /** Requests a plain-language explanation for one card; progress appears in [explanations]. */
    fun explain(match: Match) {
        val id = match.scheme.id
        if (_explanations.value[id] is Explanation.Loading) return
        if (!isOnline()) {
            setExplanation(id, Explanation.Failed(FailureKind.OFFLINE))
            return
        }
        setExplanation(id, Explanation.Loading)
        val gen = generation
        val language = _language.value
        viewModelScope.launch {
            val result = rag.explain(match, language.toAnswerLanguage())
            if (gen != generation || language != _language.value) return@launch
            setExplanation(
                id, when (result) {
                    is AnswerResult.Answer -> Explanation.Text(result.text)
                    is AnswerResult.Refused -> Explanation.Text(result.message)
                    is AnswerResult.Error -> Explanation.Failed(result.reason.toFailureKind(), result.reason)
                }
            )
        }
    }

    private fun setExplanation(id: String, value: Explanation) {
        _explanations.update { it + (id to value) }
    }

    /** Sends a follow-up question; the answer (or an error bubble) is appended to [chat]. */
    fun ask(question: String) {
        val text = question.trim()
        if (text.isEmpty() || _isAsking.value) return
        if (_flow.value !is FlowState.Results) return
        val history = _chat.value.toHistory()
        _chat.update { it + ChatItem(fromUser = true, text = text) }
        // The question is saved together with its answer (see send), so history never holds an unanswered question.
        send(text, history)
    }

    /** "Try again" on an error bubble: removes the error and sends the same question without retyping. */
    fun retryAsk(question: String) {
        if (_isAsking.value || _flow.value !is FlowState.Results) return
        val trimmed = _chat.value.dropLastWhile { it.error != null }
        if (trimmed.lastOrNull()?.fromUser != true) return
        _chat.value = trimmed
        val history = trimmed.dropLast(1).toHistory()
        send(question, history)
    }

    private fun send(text: String, history: List<ChatTurn>) {
        val results = _flow.value as? FlowState.Results ?: return
        val profile = _profile.value ?: return
        // A question asked in Hindi gets a Hindi answer (and error text) even when the app is in English.
        val answerLanguage = ReplyLanguage.forQuestion(text, _language.value.toAnswerLanguage())
        val language = if (answerLanguage == AnswerLanguage.HINDI) Language.HINDI else Language.ENGLISH
        val gen = generation
        if (!isOnline()) {
            _chat.update { it + ChatItem(false, "", error = FailureKind.OFFLINE, errorReason = ErrorReason.OFFLINE, retryQuestion = text, language = language) }
            return
        }
        _isAsking.value = true
        val askedAt = System.currentTimeMillis()
        viewModelScope.launch {
            // A hard limit so the user is never left waiting for minutes; the late answer is dropped.
            // Same grounding as the results: the profile with condition answers, the cards shown, and every match.
            val result = withTimeoutOrNull(CHAT_TIMEOUT_MS) {
                rag.ask(profile.toApplicant(answers), results.picks.map { it.match }, results.matches, text, history, answerLanguage)
            }
            if (gen != generation) return@launch
            val item = when (result) {
                null -> ChatItem(false, "", error = FailureKind.SERVICE, errorReason = ErrorReason.TIMEOUT, retryQuestion = text, language = language)
                is AnswerResult.Answer -> ChatItem(
                    fromUser = false,
                    text = result.text,
                    // Links come from the corpus entries the answer cited, never from model text.
                    cited = results.matches.filter { it.scheme.id in result.citedIds },
                    web = result.web
                )
                is AnswerResult.Refused -> ChatItem(false, result.message)
                is AnswerResult.Error -> ChatItem(false, "", error = result.reason.toFailureKind(), errorReason = result.reason, retryQuestion = text, language = language)
            }
            if (result == null) logWarning("chat answer timed out after $CHAT_TIMEOUT_MS ms")
            _chat.update { it + item }
            if (item.error == null) {
                saveMessage(text, fromUser = true, gen, language, timestamp = askedAt)
                saveMessage(item.text, fromUser = false, gen, language, item.cited.map { it.scheme.id }, web = encodeWeb(item.web))
            }
            _isAsking.value = false
        }
    }

    /**
     * [citedIds] are the schemes an answer cited, saved so a reopened answer keeps its official-page links; [web] is its
     * encoded internet part (see encodeWeb).
     */
    private suspend fun saveMessage(
        text: String, fromUser: Boolean, gen: Int, language: Language, citedIds: List<String> = emptyList(),
        timestamp: Long = System.currentTimeMillis(), web: String = ""
    ) {
        if (gen != generation) return
        val id = profileId ?: return
        runCatching {
            repository.insertChatMessage(
                ChatMessage(userProfileId = id, message = text, isFromUser = fromUser, timestamp = timestamp,
                    language = language, citedIds = encodeIds(citedIds), webJson = web)
            )
        }
    }

    /** android.util.Log is not available in JVM unit tests; logging must never break the flow. */
    private fun logWarning(message: String) {
        runCatching { android.util.Log.w("SchemeFlow", message) }
    }
}

/** Chat lines sent to the model as earlier conversation; error bubbles carry no text worth sending. */
private fun List<ChatItem>.toHistory(): List<ChatTurn> =
    filter { it.error == null }.map { ChatTurn(it.fromUser, it.text) }

/** True when two profiles hold the same answers (ignores the database id, the timestamp and the display language). */
fun UserProfile.sameAnswersAs(other: UserProfile): Boolean = answersKey() == other.answersKey()

/** The rag-layer language for an app [Language]. */
fun Language.toAnswerLanguage(): AnswerLanguage =
    if (this == Language.HINDI) AnswerLanguage.HINDI else AnswerLanguage.ENGLISH
