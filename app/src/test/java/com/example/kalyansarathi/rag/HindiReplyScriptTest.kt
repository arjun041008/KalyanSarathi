/** Tests that a question typed in English letters or in English gets its answer in Hindi script (Devanagari). */
package com.example.kalyansarathi.rag

import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.network.AiClient
import com.example.kalyansarathi.utils.SpeechText
import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HindiReplyScriptTest {
    private val scheme = realCorpus().schemes.first { it.id == "pm-kisan" }
    private val hindiAnswer = "इस योजना में हर साल ₹6,000 मिलते हैं।"

    private val hindiInEnglishLetters = listOf(
        "mujhe kitna paisa milega", "iske liye kaun se documents chahiye", "PM Kisan ki agli kist kab aayegi",
        "main apply kaise karu aur kahan jana hoga", "kya mera beta bhi apply kar sakta hai"
    )
    private val english = listOf("How much money will I get?", "Which documents do I need?", "How do I apply?")

    /** Stands in for a model that first answers in the script of the question, and in Hindi when it is asked again. */
    private inner class CopiesTheQuestionsScript : AiClient {
        val prompts = mutableListOf<String>()
        override suspend fun generateJson(systemInstruction: String, prompt: String, schema: JsonObject): String {
            assertTrue(systemInstruction.startsWith(ReplyLanguage.instruction(AnswerLanguage.HINDI)))
            prompts += prompt
            val answer = if (prompts.size == 1) "Is yojana mein har saal ₹6,000 milte hain." else hindiAnswer
            return """{"answer":"$answer","cited_ids":["pm-kisan"],"unknown":false}"""
        }
    }

    /** The same steps as the chat: choose the language from the question, then ask. */
    private fun answerTo(question: String, app: AnswerLanguage, client: AiClient) = runBlocking {
        val language = ReplyLanguage.forQuestion(question, app)
        SchemeAssistant(client).ask(testApplicant(), listOf(scheme), emptyList(), question, emptyList(), language)
    }

    private fun assertAnsweredInHindiScript(question: String, app: AnswerLanguage) {
        val client = CopiesTheQuestionsScript()
        val answer = answerTo(question, app, client) as AnswerResult.Answer
        assertEquals(question, hindiAnswer, answer.text)
        assertEquals(question, Language.HINDI, SpeechText.languageOf(answer.text, Language.ENGLISH))
        assertEquals("the English-letter reply must be asked for again: $question", 2, client.prompts.size)
        client.prompts.forEach { assertTrue(question, it.contains(ReplyLanguage.HINDI_REMINDER)) }
    }

    @Test fun hindiTypedInEnglishLettersIsAnsweredInHindiScriptInBothAppLanguages() =
        hindiInEnglishLetters.forEach { q -> AnswerLanguage.values().forEach { app -> assertAnsweredInHindiScript(q, app) } }

    @Test fun anEnglishQuestionIsAnsweredInHindiScriptWhenTheAppIsInHindi() =
        english.forEach { assertAnsweredInHindiScript(it, AnswerLanguage.HINDI) }

    @Test fun anEnglishQuestionInTheEnglishAppStaysEnglish() =
        english.forEach { assertEquals(it, AnswerLanguage.ENGLISH, ReplyLanguage.forQuestion(it, AnswerLanguage.ENGLISH)) }
}
