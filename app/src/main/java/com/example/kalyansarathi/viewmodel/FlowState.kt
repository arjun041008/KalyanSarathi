/** UI state types of the search flow (FlowState, ChatItem, Explanation, AiStatus). */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.network.ErrorReason
import com.example.kalyansarathi.rag.Attribution
import com.example.kalyansarathi.rag.ConditionInfo
import com.example.kalyansarathi.rag.Match
import com.example.kalyansarathi.rag.Pick
import com.example.kalyansarathi.rag.WebAnswer

/** What kind of failure a screen shows: no internet, the online service failed, or the bundled data could not be read. */
enum class FailureKind { OFFLINE, SERVICE, DATA_UNAVAILABLE }

/** Coarse kind for a specific AI error cause (the UI may show the cause itself, see ErrorReason). */
fun ErrorReason.toFailureKind(): FailureKind = if (this == ErrorReason.OFFLINE) FailureKind.OFFLINE else FailureKind.SERVICE

/** Whether the AI step chose the cards on the results screen. */
sealed interface AiStatus {
    /** The model picked the cards and wrote advice (single cards may still show stored text if their advice failed checks). */
    data object Ran : AiStatus
    /** 10 or fewer matches: all are shown, no AI call was needed. */
    data object NotNeeded : AiStatus
    /** The AI step did not run or failed; the cards are the rule-based top 10 with stored text. [reason] says why. */
    data class Skipped(val reason: ErrorReason) : AiStatus
}

/** Where the search flow is: idle, loading, conditional questions, model selecting, results, or failure. */
sealed interface FlowState {
    data object Idle : FlowState
    data object Loading : FlowState
    data class Conditions(
        val questions: List<ConditionInfo>,
        val index: Int,
        /** Answers given so far (id -> yes/no); skipped questions are absent. Used to show the earlier choice on Back. */
        val answers: Map<String, Boolean> = emptyMap(),
        /** Answers from the previous search with the same form ("Change my answers"): shown pre-selected, display only. */
        val previous: Map<String, Boolean> = emptyMap()
    ) : FlowState
    /** The model is choosing the best 8-10 of the rule-filter matches and writing advice (10 to 20 s typically; at most 30 s plus one 20 s retry). */
    data object Selecting : FlowState
    data class Results(
        /** Every scheme the rule filter kept (before selection). The follow-up chat retrieves from these. */
        val matches: List<Match>,
        /** The 8-10 cards shown, best first. [Pick.fit] and [Pick.advice] are the model's checked text; null means stored text. */
        val picks: List<Pick>,
        val attribution: Attribution?,
        /** Whether the AI chose these cards, or why the rule-based top 10 is shown ("AI step skipped"). */
        val ai: AiStatus = AiStatus.NotNeeded
    ) : FlowState
    data class Failure(val kind: FailureKind) : FlowState
}

/** One chat line. [error] set means "show the localised error text"; [cited] are corpus entries the answer used. */
data class ChatItem(
    val fromUser: Boolean,
    val text: String,
    val cited: List<Match> = emptyList(),
    val error: FailureKind? = null,
    /** On an error bubble: the specific cause (busy, timeout, server, offline, bad output), when known. */
    val errorReason: ErrorReason? = null,
    /** On an error bubble: the question to send again with "Try again". */
    val retryQuestion: String? = null,
    /** On an error bubble: the language the question was asked in, which can differ from the app's; null means the app's. */
    val language: Language? = null,
    /** The answer's internet part (web search), kept apart from the checked [text]; null if none. */
    val web: WebAnswer? = null,
    /** False when the answer used no scheme entry. Set from the saved ids on reopening: a cited scheme may be gone from [cited]. */
    val citesScheme: Boolean = cited.isNotEmpty()
)

/**
 * The answer as shown and read aloud: the checked text, then the internet text as one more paragraph. An answer that
 * cites no scheme only says "not found in the schemes", so when the internet did answer, just that text is used.
 */
fun ChatItem.fullText(): String = when {
    web == null -> text
    citesScheme -> "$text\n\n${web.text}"
    else -> web.text
}

/** Progress of one card's plain-language "explain" request. */
sealed interface Explanation {
    data object Loading : Explanation
    data class Text(val text: String) : Explanation
    data class Failed(val kind: FailureKind, val reason: ErrorReason? = null) : Explanation
}
