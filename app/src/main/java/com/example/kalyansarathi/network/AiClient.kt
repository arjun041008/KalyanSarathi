/** Claude access: the [AiClient] interface, its HTTP implementation, error reasons and the model name. */
package com.example.kalyansarathi.network

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import java.io.IOException
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/**
 * Why an AI call failed, kept all the way to the UI state so the screen can say what happened.
 * BUSY = HTTP 429 (rate limit), TIMEOUT = no reply in time, SERVER = HTTP 5xx (529 = overloaded), OFFLINE = no connection,
 * BAD_OUTPUT = a reply we could not use, REFUSED = the model declined to answer, NOT_CONFIGURED = no API key in this
 * build, OTHER = any other HTTP error.
 */
enum class ErrorReason { BUSY, TIMEOUT, SERVER, OFFLINE, BAD_OUTPUT, REFUSED, NOT_CONFIGURED, OTHER }

/** Thrown for any AI failure. [message] is safe to show to the user (never contains the key). [httpCode] is set for HTTP errors. */
class AiException(
    message: String,
    cause: Throwable? = null,
    val messageHi: String? = null,
    val reason: ErrorReason = ErrorReason.OTHER,
    val httpCode: Int? = null
) : Exception(message, cause)

/** One web page the API reports the answer used (from citations or search results, never model-typed). */
data class WebHit(val title: String, val url: String)

/** Model text plus the web pages the API reports for it (never URLs the model wrote). */
data class GroundedReply(val text: String, val sources: List<WebHit>)

/** The AI calls the app needs. An interface so tests can fake it. */
interface AiClient {
    /** Returns the raw JSON text the model produced, in the shape of [schema] (a JSON Schema). */
    suspend fun generateJson(systemInstruction: String, prompt: String, schema: JsonObject): String

    /**
     * Same as [generateJson] but with room for a longer reply and its own time limit, for the "pick the schemes and
     * write the advice" call. Default falls back to [generateJson] so simple fakes in tests keep working.
     */
    suspend fun selectJson(systemInstruction: String, prompt: String, schema: JsonObject): String =
        generateJson(systemInstruction, prompt, schema)

    /**
     * Asks with web search available as a tool (the model decides whether to search). The JSON is asked for in the
     * prompt, not with a schema: a schema-bound reply carries no citations, and the app needs them to show its sources.
     * Default: no search, so simple test fakes keep working.
     */
    suspend fun generateJsonWithSearch(systemInstruction: String, prompt: String): GroundedReply =
        GroundedReply(generateJson(systemInstruction, prompt, JsonObject()), emptyList())
}

/** The one place that names the model, used for every call. Any other Claude model id can be tried here. */
const val AI_MODEL = "claude-haiku-5-5"

/** [AiClient] over the Anthropic Messages API (OkHttp). The key is sent in a header and never appears in errors. */
class AnthropicHttpClient(
    private val apiKey: String,
    private val http: OkHttpClient,
    private val selectorHttp: OkHttpClient = http,
    private val model: String = AI_MODEL
) : AiClient {

    override suspend fun generateJson(systemInstruction: String, prompt: String, schema: JsonObject): String =
        jsonReply(systemInstruction, prompt, schema, ANSWER_MAX_TOKENS, http)

    override suspend fun selectJson(systemInstruction: String, prompt: String, schema: JsonObject): String =
        jsonReply(systemInstruction, prompt, schema, SELECT_MAX_TOKENS, selectorHttp)

    private suspend fun jsonReply(system: String, prompt: String, schema: JsonObject, maxTokens: Int, client: OkHttpClient): String {
        val body = request(system, prompt, maxTokens).apply {
            getAsJsonObject("output_config").add("format", JsonObject().apply {
                addProperty("type", "json_schema")
                add("schema", schema)
            })
        }
        val reply = post(body, client)
        checkFinished(reply)
        return textOf(blocks(reply)).ifBlank { throw noAnswer() }
    }

    override suspend fun generateJsonWithSearch(systemInstruction: String, prompt: String): GroundedReply {
        val body = request(systemInstruction, prompt, ANSWER_MAX_TOKENS).apply {
            add("tools", JsonArray().apply { add(webSearchTool()) })
        }
        val content = ArrayList<JsonObject>()
        var reply = post(body, http)
        content += blocks(reply)
        // "pause_turn": the server paused a long search turn. Sending its content back unchanged continues it.
        var continuations = 0
        while (stopReason(reply) == "pause_turn" && continuations++ < MAX_CONTINUATIONS) {
            body.getAsJsonArray("messages").add(message("assistant", reply.getAsJsonArray("content")))
            reply = post(body, http)
            content += blocks(reply)
        }
        checkFinished(reply)
        return parseGrounded(content)
    }

    /** Request body with the system instruction and one user turn; callers add the reply format or tools. */
    private fun request(system: String, prompt: String, maxTokens: Int) = JsonObject().apply {
        addProperty("model", model)
        addProperty("max_tokens", maxTokens)
        addProperty("system", system)
        add("messages", JsonArray().apply { add(message("user", JsonPrimitive(prompt))) })
        // Low effort: short answers someone is waiting for. The model may still think briefly when a question needs it.
        add("output_config", JsonObject().apply { addProperty("effort", "low") })
    }

    private fun message(role: String, content: JsonElement) = JsonObject().apply {
        addProperty("role", role)
        add("content", content)
    }

    /**
     * The basic search version on purpose: the newer ones filter results by running code first, which adds steps while
     * someone waits on a phone and more block types to parse, and helps mostly with search-heavy research.
     */
    private fun webSearchTool() = JsonObject().apply {
        addProperty("type", "web_search_20250305")
        addProperty("name", "web_search")
        addProperty("max_uses", MAX_SEARCHES)
        add("user_location", JsonObject().apply { addProperty("type", "approximate"); addProperty("country", "IN") })
    }

    companion object {
        private const val URL = "https://api.anthropic.com/v1/messages"
        private const val API_VERSION = "2026-10-21"
        // Upper limits, not targets; the model's (hidden) thinking counts too, and Hindi needs more tokens than English.
        private const val ANSWER_MAX_TOKENS = 4_000
        private const val SELECT_MAX_TOKENS = 12_000
        private const val MAX_SEARCHES = 2
        private const val MAX_CONTINUATIONS = 2
        /** Most pages listed when the reply cites none and the search results are shown instead. */
        private const val MAX_UNCITED_SOURCES = 5

        private fun stopReason(reply: JsonObject) = reply.get("stop_reason")?.takeIf { it.isJsonPrimitive }?.asString

        private fun blocks(reply: JsonObject): List<JsonObject> = reply.getAsJsonArray("content")?.map { it.asJsonObject }.orEmpty()

        private fun type(block: JsonObject) = block.get("type")?.asString

        /** The visible text; thinking and tool blocks are skipped. */
        private fun textOf(blocks: List<JsonObject>) =
            blocks.filter { type(it) == "text" }.joinToString("") { it.get("text").asString }.trim()

        /** Only a reply the model finished is used: a refused or cut-off one is an error, never a half-read answer. */
        private fun checkFinished(reply: JsonObject) {
            when (stopReason(reply)) {
                "end_turn", "stop_sequence" -> return
                "refusal" -> throw AiException("The assistant could not answer this. Please ask in another way.",
                    messageHi = "सहायक इसका उत्तर नहीं दे सका। कृपया दूसरे शब्दों में पूछें।", reason = ErrorReason.REFUSED)
                "max_tokens", "model_context_window_exceeded" -> throw AiException("The assistant's answer was cut off. Please try again.",
                    messageHi = "सहायक का उत्तर अधूरा रह गया। कृपया फिर कोशिश करें।", reason = ErrorReason.BAD_OUTPUT)
                else -> throw noAnswer()   // e.g. still "pause_turn" after MAX_CONTINUATIONS
            }
        }

        /** Reads the answer text and its https sources from the content blocks of a reply that could search. */
        fun parseGrounded(content: List<JsonObject>): GroundedReply {
            // The answer follows the last search; text before it ("Let me look that up") is only used if nothing else has the JSON.
            val afterSearch = content.drop(content.indexOfLast { type(it) == "web_search_tool_result" } + 1)
            val text = textOf(afterSearch).takeIf { '{' in it } ?: textOf(content)
            if (text.isEmpty()) throw noAnswer()

            val cited = content.filter { type(it) == "text" }.flatMap { hits(it.get("citations")) }.distinctBy { it.url }
            // A failed search has an error object here instead of a list, so it adds no pages.
            val found = content.filter { type(it) == "web_search_tool_result" }.flatMap { hits(it.get("content")) }.distinctBy { it.url }
            return GroundedReply(text, cited.ifEmpty { found.take(MAX_UNCITED_SOURCES) })
        }

        /** The https pages in a list of citations or search results; anything else (null, an error object) gives none. */
        private fun hits(list: JsonElement?): List<WebHit> {
            if (list == null || !list.isJsonArray) return emptyList()
            return list.asJsonArray.mapNotNull { item ->
                val page = item.asJsonObject
                val url = page.get("url")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.startsWith("https://") }
                    ?: return@mapNotNull null
                WebHit(page.get("title")?.takeIf { it.isJsonPrimitive }?.asString ?: url, url)
            }
        }

        private fun noAnswer() = AiException("The assistant did not return an answer. Please try again.",
            messageHi = "सहायक से उत्तर नहीं मिला। कृपया फिर कोशिश करें।", reason = ErrorReason.BAD_OUTPUT)
    }

    private suspend fun post(body: JsonObject, client: OkHttpClient): JsonObject = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) throw AiException("The assistant is not set up on this build (missing API key).", messageHi = "इस ऐप में सहायक सेट अप नहीं है।", reason = ErrorReason.NOT_CONFIGURED)
        try {
            // Key goes in a header, not the URL, so it never shows up in logs or error messages.
            val request = Request.Builder()
                .url(URL)
                .header("x-api-key", apiKey)
                .header("anthropic-version", API_VERSION)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            executeCancellable(client.newCall(request)).use { response ->
                if (!response.isSuccessful) throw friendlyHttpError(response.code)
                JsonParser.parseString(response.body?.string().orEmpty()).asJsonObject
            }
        } catch (e: AiException) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e   // a caller's time limit (withTimeoutOrNull) must stay a timeout, not become "bad output"
        } catch (e: java.io.InterruptedIOException) { // OkHttp read / call timeout
            throw AiException("The assistant took too long to answer. Please try again.", e, "सहायक ने उत्तर देने में बहुत समय लिया। कृपया फिर कोशिश करें।", ErrorReason.TIMEOUT)
        } catch (e: IOException) {
            throw AiException("Could not reach the assistant. Please check your internet connection and try again.", e, "सहायक से जुड़ नहीं सका। कृपया इंटरनेट जाँचकर फिर कोशिश करें।", ErrorReason.OFFLINE)
        } catch (e: RuntimeException) {
            // Malformed JSON, or a key with characters a header cannot hold. The cause is left out: OkHttp's message quotes the key.
            throw AiException("The assistant returned an unexpected response. Please try again.", null, "सहायक से अप्रत्याशित उत्तर मिला। कृपया फिर कोशिश करें।", ErrorReason.BAD_OUTPUT)
        }
    }

    /**
     * Runs the call so that cancelling the coroutine (e.g. withTimeoutOrNull in the selector) also cancels the HTTP
     * request. A plain execute() blocks until OkHttp's own timeout, so the app-level time limit would not take effect.
     */
    @OptIn(ExperimentalCoroutinesApi::class)   // resume(value) { onCancellation }
    private suspend fun executeCancellable(call: Call): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) { cont.resume(response) { response.close() } }
            override fun onFailure(call: Call, e: IOException) { if (cont.isActive) cont.resumeWithException(e) }
        })
    }

    private fun friendlyHttpError(code: Int) = when (code) {
        429 -> AiException("The assistant is busy right now. Please try again in a minute.",
            messageHi = "सहायक अभी व्यस्त है। कृपया एक मिनट बाद फिर कोशिश करें।", reason = ErrorReason.BUSY, httpCode = code)
        in 500..599 -> AiException("The assistant is temporarily unavailable. Please try again later.",
            messageHi = "सहायक अभी उपलब्ध नहीं है। कृपया बाद में कोशिश करें।", reason = ErrorReason.SERVER, httpCode = code)
        else -> AiException("The assistant could not process this request (error $code).",
            messageHi = "सहायक इस अनुरोध को संसाधित नहीं कर सका (त्रुटि $code)।", reason = ErrorReason.OTHER, httpCode = code)
    }
}
