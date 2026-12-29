/** Opt-in live latency probe for the chat / explain models (skipped by default). */
package com.example.kalyansarathi.rag

import com.example.kalyansarathi.network.AI_MODEL
import com.example.kalyansarathi.network.AiException
import com.example.kalyansarathi.network.AnthropicHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * LIVE latency probe for the chat / explain path. Opt-in (file app/build/live-eval/chat-run), key from .env (see liveApiKey),
 * never printed. One explain call per model in app/build/live-eval/chat-models.txt (optional, one id per line; default AI_MODEL). Report:
 * app/build/live-eval/chat-report.txt.
 */
class LiveChatProbeTest {
    @Test fun probe() {
        val dir = File("build/live-eval").apply { mkdirs() }
        assumeTrue(File(dir, "chat-run").exists())
        val key = liveApiKey()
        assumeTrue(key.isNotBlank())
        val corpus = realCorpus()
        val scheme = corpus.schemes.first { it.id == "pm-kisan" }
        val models = File(dir, "chat-models.txt").takeIf { it.exists() }?.readLines().orEmpty().map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { listOf(AI_MODEL) }
        val http = OkHttpClient.Builder().readTimeout(90, TimeUnit.SECONDS).callTimeout(95, TimeUnit.SECONDS).build()
        val report = StringBuilder()
        for (m in models) {
            val client = AnthropicHttpClient(key, http, model = m)
            val t = System.currentTimeMillis()
            val outcome = runBlocking {
                try { SchemeAssistant(client).explain(scheme, AnswerLanguage.HINDI).toString().take(300) }
                catch (e: AiException) { "EXC ${e.reason}" }
            }
            report.append("model=$m ms=${System.currentTimeMillis() - t} -> $outcome\n")
        }
        // The follow-up path, with web search as a tool (falls back to entries only if the search is refused).
        val client = AnthropicHttpClient(key, http)
        val t = System.currentTimeMillis()
        val asked = runBlocking {
            SchemeAssistant(client, log = { report.append("log: $it\n") })
                .ask(testApplicant(), listOf(scheme), emptyList(), "When is the next PM-Kisan instalment?", emptyList(), AnswerLanguage.ENGLISH)
        }
        report.append("ask ms=${System.currentTimeMillis() - t} -> ${asked.toString().take(600)}\n")
        File(dir, "chat-report.txt").writeText(report.toString())
    }
}
