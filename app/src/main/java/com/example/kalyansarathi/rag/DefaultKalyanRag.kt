/** The production [KalyanRag]: loads the corpus once and wires RuleFilter, Ranker, SchemeSelector and SchemeAssistant. */
package com.example.kalyansarathi.rag

import android.content.Context
import com.example.kalyansarathi.network.AiClient
import com.example.kalyansarathi.network.NetworkModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class DefaultKalyanRag(
    private val context: Context,
    private val client: AiClient = NetworkModule.ai
) : KalyanRag {

    // Logs say which call failed and why (busy, timeout, ...) and how long it took; never the key, the profile or the text.
    private val assistant = SchemeAssistant(client, log = { android.util.Log.w("SchemeAssistant", it) })
    // One cache for the whole app run (this object is created once by the Application).
    private val selector = SchemeSelector(client, log = { android.util.Log.w("SchemeSelector", it) })
    private val mutex = Mutex()
    private var loaded: Corpus? = null

    private suspend fun data(): Corpus = mutex.withLock {
        loaded ?: withContext(Dispatchers.IO) {
            val json = context.assets.open("schemes.json").use { it.readBytes() }
            val questions = context.assets.open("questions.json").use { it.readBytes() }
            val hindi = context.assets.open("schemes_hi.json").use { it.readBytes() }
            CorpusLoader.load(json, questions, hindi)
        }.also { loaded = it }
    }

    override suspend fun load(): Corpus = data()

    override suspend fun search(applicant: Applicant): List<Match> =
        Ranker.initialOrder(RuleFilter.filter(data(), applicant), Ranker.profileKeywords(applicant))

    override suspend fun select(applicant: Applicant, matches: List<Match>, language: AnswerLanguage): Selection =
        selector.select(applicant, matches, language)

    override suspend fun translateAdvice(applicant: Applicant, picks: List<Pick>, language: AnswerLanguage): AdviceRewrite =
        selector.translate(applicant, picks, language)

    override suspend fun pendingConditions(applicant: Applicant): List<ConditionInfo> =
        RuleFilter.pendingConditions(data(), applicant)

    override suspend fun ask(
        applicant: Applicant,
        shortlist: List<Match>,
        retrieved: List<Match>,
        question: String,
        history: List<ChatTurn>,
        language: AnswerLanguage
    ): AnswerResult {
        try { data() } catch (e: CorpusException) {
            return AnswerResult.Error(ReplyLanguage.pick(language, "The scheme data could not be loaded.", "योजनाओं का डेटा लोड नहीं हो सका।"))
        }
        val q = question.trim().take(SchemeAssistant.MAX_QUESTION_CHARS)
        // Retrieval runs over the full rule-filtered set; the shortlist is always included as well.
        val ranked = Ranker.byQuery(retrieved, q)
        return assistant.ask(applicant, shortlist.map { it.scheme }, ranked.map { it.scheme }, q, history, language)
    }

    override suspend fun explain(match: Match, language: AnswerLanguage): AnswerResult =
        assistant.explain(match.scheme, language)

}
