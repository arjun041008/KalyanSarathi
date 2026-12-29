/** Opt-in live evaluation of selection and advice against the real API (skipped by default). */
package com.example.kalyansarathi.rag

import com.example.kalyansarathi.network.AI_MODEL
import com.example.kalyansarathi.network.AiClient
import com.example.kalyansarathi.network.AnthropicHttpClient
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * LIVE evaluation of the real pipeline against the bundled corpus. Opt-in (file app/build/live-eval/run) and skipped unless the key is in
 * .env (gitignored, see liveApiKey). It never prints the key. The report goes to app/build/live-eval/report.txt so the owner can judge
 * faithfulness. Optional app/build/live-eval/model.txt overrides the model id (one line).
 */
class LiveAdviceEvalTest {
    private val corpus = realCorpus()

    private class Recording(val inner: AiClient) : AiClient {
        var raw = ""
        var millis = 0L
        var promptChars = 0
        override suspend fun generateJson(systemInstruction: String, prompt: String, schema: JsonObject) = inner.generateJson(systemInstruction, prompt, schema)
        override suspend fun selectJson(systemInstruction: String, prompt: String, schema: JsonObject): String {
            val t = System.currentTimeMillis()
            promptChars = prompt.length
            try { return inner.selectJson(systemInstruction, prompt, schema).also { raw = it } }
            finally { millis = System.currentTimeMillis() - t }
        }
    }

    private fun profile(state: String, age: Int, g: ApplicantGender, c: ApplicantCategory, inc: IncomeBand,
                        o: ApplicantOccupation, r: ApplicantResidence, minority: Boolean = false) =
        Applicant(state, age, g, c, inc, o, r, minority, emptyMap())

    private val profiles = listOf(
        Triple("UP farmer (English)", AnswerLanguage.ENGLISH, profile("Uttar Pradesh", 45, ApplicantGender.MALE, ApplicantCategory.OBC,
            IncomeBand(60_000, 120_000), ApplicantOccupation.FARMER, ApplicantResidence.RURAL)),
        Triple("Maharashtra student (Hindi)", AnswerLanguage.HINDI, profile("Maharashtra", 20, ApplicantGender.FEMALE, ApplicantCategory.SC,
            IncomeBand(0, 60_000), ApplicantOccupation.STUDENT, ApplicantResidence.URBAN)),
        Triple("Bihar elderly woman (English)", AnswerLanguage.ENGLISH, profile("Bihar", 67, ApplicantGender.FEMALE, ApplicantCategory.GENERAL,
            IncomeBand(0, 60_000), ApplicantOccupation.HOMEMAKER, ApplicantResidence.RURAL)),
        Triple("Gujarat salaried man (Hindi)", AnswerLanguage.HINDI, profile("Gujarat", 34, ApplicantGender.MALE, ApplicantCategory.GENERAL,
            IncomeBand(300_000, 600_000), ApplicantOccupation.SALARIED, ApplicantResidence.URBAN))
    )

    @Test fun livePipelineReport() {
        val dir = File("build/live-eval").apply { mkdirs() }
        // Opt-in: it calls the real API (minutes, quota). Create app/build/live-eval/run to enable.
        assumeTrue("live evaluation is opt-in (create build/live-eval/run)", File(dir, "run").exists())
        val key = liveApiKey()
        assumeTrue("no API key in .env: live evaluation skipped", key.isNotBlank())
        val model = File(dir, "model.txt").takeIf { it.exists() }?.readText()?.trim().orEmpty().ifEmpty { AI_MODEL }
        val http = OkHttpClient.Builder().readTimeout(120, TimeUnit.SECONDS).callTimeout(130, TimeUnit.SECONDS).build()
        val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
        val report = StringBuilder("model=$model\n")

        // Optional profiles.txt ("1" = only the first profile) keeps model-speed probes short.
        val count = File(dir, "profiles.txt").takeIf { it.exists() }?.readText()?.trim()?.toIntOrNull() ?: profiles.size
        for ((name, lang, applicant) in profiles.take(count)) {
            if (report.contains("===")) Thread.sleep(65_000)
            val ranked = Ranker.initialOrder(RuleFilter.filter(corpus, applicant), Ranker.profileKeywords(applicant))
            val rec = Recording(AnthropicHttpClient(key, http, model = model))
            // Long timeout here: the point is to measure the real latency; the app uses SELECTOR_TIMEOUT_MS.
            fun run() = runBlocking { SchemeSelector(rec, log = { report.append("log: $it\n") }, timeoutMs = 120_000).select(applicant, ranked, lang) }
            // The key's rate limit answers 429 to calls that follow each other closely: wait a minute and retry once.
            var sel = run()
            if (!sel.fromModel) { Thread.sleep(65_000); sel = run() }
            report.append("\n=== $name ===\n")
            report.append("rule-filter matches=${ranked.size} candidates=${minOf(ranked.size, SELECTOR_CANDIDATES)} fromModel=${sel.fromModel}\n")
            val withAdvice = sel.picks.count { it.advice != null }
            report.append("model returned=${sel.returned} shown=${sel.picks.size} advice-passed=$withAdvice stored-text cards=${sel.picks.size - withAdvice}\n")
            report.append("latency_ms=${rec.millis} prompt_chars=${rec.promptChars} raw_chars=${rec.raw.length}\n")
            sel.cardProblems.forEach { (id, p) -> report.append("  problems $id: $p\n") }
            if (!sel.fromModel) report.append("RAW (truncated): ${rec.raw.take(400)}\n")
            // The model's text for every card that failed a check, so a false alarm can be told from a real catch.
            AdviceValidator.parse(rec.raw, sel.cardProblems.keys).forEach { d ->
                report.append("  DROPPED ${d.id}: fit=${d.fit} | advice=${d.advice}\n")
            }
            sel.picks.forEach { p -> report.append("  - ${p.match.scheme.id}: fit=${p.fit}\n") }
            val sample = sel.picks.firstOrNull { it.advice != null }
            if (sample != null) {
                report.append("\nSAMPLE ${sample.match.scheme.id}\nfit: ${sample.fit}\nadvice: ${sample.advice}\nkey_documents: ${sample.keyDocuments}\n")
                report.append("ENTRY FACTS:\n${gson.toJson(SchemeSelector.candidateJson(sample.match))}\n")
            }
        }
        File(dir, "report-${model.replace('/', '_')}.txt").writeText(report.toString())
    }
}
