/** Tests AnthropicHttpClient against canned Messages API replies (an OkHttp interceptor answers; nothing is sent). */
package com.example.kalyansarathi.network

import com.example.kalyansarathi.rag.SchemeAssistant
import com.example.kalyansarathi.rag.SchemeSelector
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class AnthropicHttpClientTest {
    private val requests = mutableListOf<Request>()
    private val bodies = mutableListOf<JsonObject>()

    /** A client whose calls are answered by [replies] (HTTP code to body), in order. */
    private fun client(vararg replies: Pair<Int, String>, key: String = KEY): AnthropicHttpClient {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            bodies += JsonParser.parseString(Buffer().also { request.body!!.writeTo(it) }.readUtf8()).asJsonObject
            val (code, body) = replies[requests.size - 1]
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
        return AnthropicHttpClient(key, http)
    }

    private fun reply(content: String, stop: String = "end_turn") =
        200 to """{"type":"message","role":"assistant","content":[$content],"stop_reason":"$stop"}"""

    private fun text(t: String, citations: String = "null") = """{"type":"text","text":${JsonObject().apply { addProperty("t", t) }.get("t")},"citations":$citations}"""
    private fun cite(url: String, title: String) = """{"type":"web_search_result_location","url":"$url","title":"$title","cited_text":"x","encrypted_index":"e"}"""
    private fun result(url: String) = """{"type":"web_search_result","url":"$url","title":"T","encrypted_content":"c","page_age":null}"""
    private fun searchResult(content: String) = """{"type":"web_search_tool_result","tool_use_id":"srvtoolu_1","content":$content}"""
    private val thinking = """{"type":"thinking","thinking":"","signature":"sig"}"""
    private val searchCall = """{"type":"server_tool_use","id":"srvtoolu_1","name":"web_search","input":{"query":"pm kisan"}}"""

    private fun json(c: AnthropicHttpClient) = runBlocking { c.generateJson("sys", "hello", SchemeAssistant.ANSWER_SCHEMA) }
    private fun search(c: AnthropicHttpClient) = runBlocking { c.generateJsonWithSearch("sys", "hello") }
    private fun failure(block: () -> Unit): AiException = assertThrows(AiException::class.java) { block() }

    // ---- requests ----

    @Test fun jsonRequestHasTheSchemaAndNoRejectedFields() {
        json(client(reply(text("{}"))))
        val r = requests.single()
        assertEquals("https://api.anthropic.com/v1/messages", r.url.toString())
        assertEquals(KEY, r.header("x-api-key"))
        assertEquals("2026-10-21", r.header("anthropic-version"))
        assertTrue(r.body!!.contentType().toString().startsWith("application/json"))
        val b = bodies.single()
        assertEquals(AI_MODEL, b.get("model").asString)
        assertTrue(b.get("max_tokens").asInt > 0)
        assertEquals("sys", b.get("system").asString)
        assertEquals("""[{"role":"user","content":"hello"}]""", b.get("messages").toString())
        val format = b.getAsJsonObject("output_config").getAsJsonObject("format")
        assertEquals("json_schema", format.get("type").asString)
        assertEquals(SchemeAssistant.ANSWER_SCHEMA, format.get("schema"))
        assertFalse(b.has("tools"))
        for (field in listOf("temperature", "top_p", "top_k", "budget_tokens")) assertFalse(field, b.toString().contains(field))
        assertFalse(b.toString().contains(KEY))
    }

    @Test fun searchRequestHasTheToolAndNoSchema() {
        search(client(reply(text("{}"))))
        val b = bodies.single()
        val tool = b.getAsJsonArray("tools").single().asJsonObject
        assertEquals("web_search_20250305", tool.get("type").asString)
        assertEquals("IN", tool.getAsJsonObject("user_location").get("country").asString)
        assertTrue(tool.get("max_uses").asInt in 1..3)
        assertFalse(b.getAsJsonObject("output_config").has("format"))   // citations and a schema cannot be combined
        for (field in listOf("temperature", "top_p", "top_k", "budget_tokens")) assertFalse(field, b.toString().contains(field))
    }

    /** Structured outputs need standard JSON Schema: every object closed, every field required. */
    @Test fun schemasFollowTheStructuredOutputRules() {
        fun check(s: JsonObject) {
            val type = s.get("type").asString
            assertEquals(type.lowercase(), type)
            if (type == "object") {
                assertFalse(s.get("additionalProperties").asBoolean)
                val fields = s.getAsJsonObject("properties")
                assertEquals(fields.keySet(), s.getAsJsonArray("required").map { it.asString }.toSet())
                fields.entrySet().forEach { check(it.value.asJsonObject) }
            }
            if (type == "array") check(s.getAsJsonObject("items"))
        }
        check(SchemeAssistant.ANSWER_SCHEMA)
        check(SchemeSelector.SCHEMA)
    }

    // ---- structured replies ----

    @Test fun textIsReadByTypeSoThinkingIsSkipped() {
        assertEquals("""{"answer":"ok"}""", json(client(reply("$thinking,${text("""{"answer":"ok"}""")}"))))
    }

    @Test fun cutOffReplyIsAnErrorNotAHalfAnswer() {
        val half = text("""{"answer":"Bring your""")
        assertEquals(ErrorReason.BAD_OUTPUT, failure { json(client(reply(half, "max_tokens"))) }.reason)
        requests.clear()
        assertEquals(ErrorReason.BAD_OUTPUT, failure { search(client(reply(half, "max_tokens"))) }.reason)
    }

    @Test fun refusalIsItsOwnError() {
        val e = failure { json(client(reply("", "refusal"))) }
        assertEquals(ErrorReason.REFUSED, e.reason)
        assertNotNull(e.messageHi)
        requests.clear()
        assertEquals(ErrorReason.REFUSED, failure { search(client(reply(text("{\"answer\":\"par"), "refusal"))) }.reason)
    }

    @Test fun replyWithoutTextIsAnError() {
        assertEquals(ErrorReason.BAD_OUTPUT, failure { json(client(reply(thinking))) }.reason)
        requests.clear()
        assertEquals(ErrorReason.BAD_OUTPUT, failure { json(client(200 to "not json")) }.reason)
    }

    // ---- web search replies ----

    @Test fun citedPagesAreTheSourcesAndSplitTextIsJoined() {
        val r = search(client(reply(listOf(
            thinking, text("I will use {search}."), searchCall,
            searchResult("[${result("https://a.gov.in/1")},${result("https://b.gov.in/2")}]"),
            text("""{"answer":"No.","from_web":""""),
            text("It is due in March.", "[${cite("https://b.gov.in/2", "B")},${cite("https://b.gov.in/2", "B")},${cite("http://plain.example/3", "C")}]"),
            text(""""}""")
        ).joinToString(","))))
        assertEquals("""{"answer":"No.","from_web":"It is due in March."}""", r.text)
        assertEquals(listOf(WebHit("B", "https://b.gov.in/2")), r.sources)   // cited, https, once
    }

    @Test fun withoutCitationsTheSearchResultsAreTheSources() {
        val r = search(client(reply("$searchCall,${searchResult("[${result("https://a.gov.in/1")},${result("http://plain.example/2")}]")},${text("{}")}")))
        assertEquals(listOf("https://a.gov.in/1"), r.sources.map { it.url })
    }

    @Test fun urlsTypedByTheModelAreNeverSources() {
        assertTrue(search(client(reply(text("""{"answer":"see https://evil.example.com"}""")))).sources.isEmpty())
    }

    @Test fun failedSearchHasNoSourcesButKeepsTheAnswer() {
        val error = searchResult("""{"type":"web_search_tool_result_error","error_code":"too_many_requests"}""")
        val r = search(client(reply("$searchCall,$error,${text("""{"answer":"ok"}""")}")))
        assertEquals("""{"answer":"ok"}""", r.text)
        assertTrue(r.sources.isEmpty())
    }

    @Test fun pausedTurnIsContinuedWithItsContentUnchanged() {
        val paused = "$thinking,$searchCall"
        val r = search(client(reply(paused, "pause_turn"),
            reply("${searchResult("[${result("https://a.gov.in/1")}]")},${text("{}")}")))
        assertEquals("{}", r.text)
        assertEquals(listOf("https://a.gov.in/1"), r.sources.map { it.url })
        val messages = bodies[1].getAsJsonArray("messages")
        assertEquals(listOf("user", "assistant"), messages.map { it.asJsonObject.get("role").asString })
        assertEquals(JsonParser.parseString("[$paused]"), messages[1].asJsonObject.get("content"))
        assertEquals(bodies[0].get("tools"), bodies[1].get("tools"))
    }

    @Test fun endlessPausesStop() {
        val paused = reply(searchCall, "pause_turn")
        assertEquals(ErrorReason.BAD_OUTPUT, failure { search(client(paused, paused, paused, paused)) }.reason)
        assertEquals(3, requests.size)
    }

    // ---- errors ----

    @Test fun httpErrorsKeepTheirReasonAndCode() {
        for ((code, reason) in listOf(429 to ErrorReason.BUSY, 529 to ErrorReason.SERVER, 500 to ErrorReason.SERVER, 400 to ErrorReason.OTHER, 401 to ErrorReason.OTHER)) {
            requests.clear()
            val e = failure { json(client(code to """{"type":"error","error":{"type":"x","message":"secret detail"}}""")) }
            assertEquals(reason, e.reason)
            assertEquals(code, e.httpCode)
            assertFalse(e.message!!.contains("secret detail"))
        }
    }

    @Test fun missingKeyMakesNoCall() {
        assertEquals(ErrorReason.NOT_CONFIGURED, failure { json(client(key = "")) }.reason)
        assertTrue(requests.isEmpty())
    }

    /** OkHttp quotes a header value it cannot send: that text must not travel with our error. */
    @Test fun aMalformedKeyNeverAppearsInTheError() {
        val e = failure { json(client(key = "test-key-ह")) }
        assertFalse(e.stackTraceToString().contains("test-key"))
    }

    private companion object { const val KEY = "test-key-not-real" }
}
