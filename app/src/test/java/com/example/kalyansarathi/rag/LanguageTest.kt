/** Tests that every model call carries the right reply-language instruction, and Hindi grounding and error text. */
package com.example.kalyansarathi.rag

import com.example.kalyansarathi.network.AiClient
import com.example.kalyansarathi.network.AiException
import com.example.kalyansarathi.network.GroundedReply
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LanguageTest {
    /** Captures the system prompt of every generation-type call. */
    private class Capture : AiClient {
        val systems = mutableListOf<String>()
        override suspend fun generateJson(systemInstruction: String, prompt: String, schema: JsonObject): String {
            systems += systemInstruction
            return """{"answer":"ok","cited_ids":["test-a"]}"""
        }
        override suspend fun generateJsonWithSearch(systemInstruction: String, prompt: String): GroundedReply {
            systems += systemInstruction
            return GroundedReply("""{"answer":"ok","cited_ids":["test-a"],"from_web":""}""", emptyList())
        }
    }

    private val scheme = testScheme("test-a")
    private val en = ReplyLanguage.instruction(AnswerLanguage.ENGLISH)
    private val hi = ReplyLanguage.instruction(AnswerLanguage.HINDI)

    private fun systemsFor(language: AnswerLanguage): List<String> = runBlocking {
        val c = Capture()
        SchemeAssistant(c).ask(testApplicant(), listOf(scheme), emptyList(), "q", emptyList(), language)
        SchemeAssistant(c).explain(scheme, language)
        c.systems
    }

    @Test fun everyCallTypeCarriesTheRightInstructionOnly() {
        val english = systemsFor(AnswerLanguage.ENGLISH)
        val hindi = systemsFor(AnswerLanguage.HINDI)
        assertEquals(2, english.size)
        assertEquals(2, hindi.size)
        english.forEach { assertTrue(it.startsWith(en)); assertFalse(it.contains(hi)); assertFalse(it.contains("Hindi")) }
        hindi.forEach { assertTrue(it.startsWith(hi)); assertFalse(it.contains(en)) }
    }

    @Test fun instructionsAreDistinctAndMentionUnchangedTokens() {
        assertNotEquals(en, hi)
        assertTrue(hi.contains("Devanagari"))
        listOf(en, hi).forEach { assertTrue(it.contains("URLs") && it.contains("rupee") && it.contains("JSON keys stay English")) }
    }

    @Test fun promptBuildersUseTheSharedHelper() {
        for (l in AnswerLanguage.values()) {
            assertTrue(SchemeAssistant.systemPrompt(l).startsWith(ReplyLanguage.instruction(l)))
            assertTrue(SchemeAssistant.systemPrompt(l, web = true).startsWith(ReplyLanguage.instruction(l)))
        }
    }

    @Test fun hindiAnswerWithDandaAndDevanagariDigitsKeepsAllowedUrl() {
        val s = testScheme("test-a", apply = "https://apply.example.gov.in/a")
        val raw = """{"answer":"आवेदन यहाँ करें https://apply.example.gov.in/a। राशि ₹६००० है। evil.com। और www.evil.in/x।","cited_ids":["test-a"]}"""
        val r = SchemeAssistant.validate(raw, listOf(s), AnswerLanguage.HINDI) as AnswerResult.Answer
        assertTrue(r.text.contains("https://apply.example.gov.in/a।"))
        assertTrue(r.text.contains("₹६००० है"))
        assertFalse(r.text.contains("evil"))
    }

    @Test fun unknownDetectionIsLanguageIndependent() {
        val r = SchemeAssistant.validate("""{"answer":"मुझे नहीं पता।","cited_ids":[],"unknown":true}""", listOf(scheme), AnswerLanguage.HINDI)
        assertEquals(AnswerResult.Refused("मुझे नहीं पता।"), r)
    }

    @Test fun aHindiQuestionIsAnsweredInHindiInBothAppLanguages() {
        val hindi = listOf(
            "पीएम किसान के लिए आवेदन कैसे करूँ?", "इसके लिए कौन से कागज़ चाहिए?", "PM Kisan registration के लिए documents?",
            "Fasal bima ke liye mujhe kitna premium dena hoga?", "Iske liye documents kya chahiye?", "PM Kisan ki agli kist kab aayegi?",
            "Kisan credit card se kitna loan milega aur byaj kitna hai?", "is yojana ke liye kaun apply kar sakta hai"
        )
        hindi.forEach { q -> AnswerLanguage.values().forEach { app -> assertEquals(q, AnswerLanguage.HINDI, ReplyLanguage.forQuestion(q, app)) } }
    }

    @Test fun anEnglishQuestionFollowsTheAppLanguage() {
        val english = listOf(
            "Which documents do I need for PM-Kisan?", "documents?", "", "6000", "When is the next instalment?",
            "What is किसान सम्मान निधि?", "Tell me about प्रधानमंत्री किसान सम्मान निधि", "How do I get a loan from KCC?"
        )
        english.forEach { q ->
            assertEquals(q, AnswerLanguage.ENGLISH, ReplyLanguage.forQuestion(q, AnswerLanguage.ENGLISH))
            assertEquals(q, AnswerLanguage.HINDI, ReplyLanguage.forQuestion(q, AnswerLanguage.HINDI))
        }
        // Scheme names are full of Hindi words in Latin letters; naming one must not switch the language.
        realCorpus().schemes.forEach { s ->
            val q = "How do I apply for ${s.name}?"
            assertEquals(q, AnswerLanguage.ENGLISH, ReplyLanguage.forQuestion(q, AnswerLanguage.ENGLISH))
        }
    }

    @Test fun errorsAreLocalised() = runBlocking {
        val failing = object : AiClient {
            override suspend fun generateJson(systemInstruction: String, prompt: String, schema: JsonObject): String =
                throw AiException("busy", messageHi = "व्यस्त")
        }
        assertEquals(AnswerResult.Error("व्यस्त"), SchemeAssistant(failing).explain(scheme, AnswerLanguage.HINDI))
        assertEquals(AnswerResult.Error("busy"), SchemeAssistant(failing).explain(scheme, AnswerLanguage.ENGLISH))
    }
}
