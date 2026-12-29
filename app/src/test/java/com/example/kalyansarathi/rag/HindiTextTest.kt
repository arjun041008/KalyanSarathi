/** Tests the Hindi scheme texts (assets/schemes_hi.json) and that Hindi answers are grounded in them and stay in Hindi. */
package com.example.kalyansarathi.rag

import com.example.kalyansarathi.network.AiClient
import com.google.gson.JsonObject
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class HindiTextTest {
    private val corpus = realCorpus()
    private val hi = AnswerLanguage.HINDI

    private fun texts(s: Scheme): List<String> = listOfNotNull(s.ministry, s.description?.text) +
        s.benefits.map { it.text } + s.apply_steps.map { it.text } + s.helplines.map { it.label } +
        (s.eligibility_text + s.exclusions + s.documents + s.deadlines + s.eligibility.unclear_rules + s.eligibility.notes).map { it.text }

    /** Every (English, Hindi) pair a card can show. */
    private val pairs = corpus.schemes.flatMap { texts(it).zip(texts(it.inLanguage(hi))) }.distinct()

    @Test fun everyShownTextHasHindi() {
        val missing = pairs.filter { (_, h) -> h.none { it in 'ऀ'..'ॿ' } }
        assertTrue("Add these to schemes_hi.json: ${missing.map { it.first }}", missing.isEmpty())
    }

    @Test fun amountsAndPercentagesAreTheSameInHindi() {
        val money = Regex("""(?:Rs\.? ?[\d.,]*\d(?: (?:lakh|crore))?)|\d+(?:\.\d+)?%""")
        val wrong = pairs.filter { (e, h) ->
            money.findAll(e).any { m -> !AdviceValidator.numbersIn(h).containsAll(AdviceValidator.numbersIn(m.value)) }
        }
        assertTrue("$wrong", wrong.isEmpty())
    }

    @Test fun rulesLinksAndIdsAreNotTranslated() {
        corpus.schemes.forEach { s ->
            val h = s.inLanguage(hi)
            assertEquals(s.id, h.id)
            assertEquals(s.eligibility.copy(unclear_rules = emptyList(), notes = emptyList()), h.eligibility.copy(unclear_rules = emptyList(), notes = emptyList()))
            assertEquals(SchemeAssistant.allowedUrls(listOf(s)), SchemeAssistant.allowedUrls(listOf(h)))
            assertSame(s, s.inLanguage(AnswerLanguage.ENGLISH))
        }
    }

    @Test fun aChangedEnglishTextFallsBackToEnglish() {
        val json = File("src/main/assets/schemes.json").readText()
        val old = corpus.schemes.first { it.id == "pmuy" }.eligibility_text.first().text
        val edited = CorpusLoader.load(json.replace(old, "$old (new rule)").toByteArray(), File("src/main/assets/questions.json").readBytes(), File("src/main/assets/schemes_hi.json").readBytes())
        assertEquals("$old (new rule)", edited.schemes.first { it.id == "pmuy" }.inLanguage(hi).eligibility_text.first().text)
    }

    /** A real reply (Dec 2026): the form's address is in the entry's text, and removing it left "वेबसाइट, या से मिल सकता है". */
    @Test fun addressesNamedInTheEntryTextStayInTheSentence() {
        val kcc = corpus.schemes.first { it.id == "kisan-credit-card" }.inLanguage(hi)
        val text = "यह फ़ॉर्म बैंक की वेबसाइट, agricoop.gov.in या pmkisan.gov.in से मिल सकता है।"
        val raw = """{"answer":"$text","cited_ids":["kisan-credit-card"],"unknown":false}"""
        assertEquals(text, (SchemeAssistant.validate(raw, listOf(kcc), hi) as AnswerResult.Answer).text)
    }

    /** A real reply (Dec 2026): button names and an address in English are fine, so it must not cost a second call. */
    @Test fun aHindiReplyWithAWebAddressIsNotAskedForAgain() {
        val client = Replies("पंजीकृत किसानों के लिए eKYC ज़रूरी है। ताज़ा तारीख जानने के लिए pmkisan.gov.in पर अपनी भुगतान स्थिति देखें।")
        ask(client)
        assertEquals(1, client.prompts.size)
    }

    @Test fun everydayWordsDoNotDecideWhichSchemeFits() {
        val matches = corpus.schemes.filter { it.level == "central" }.map { Match(it, emptyList()) }
        assertTrue(Ranker.byQuery(matches, "गैस कनेक्शन के लिए क्या करना होगा?").take(SchemeAssistant.MAX_ENTRIES).any { it.scheme.id == "pmuy" })
    }

    @Test fun aHindiQuestionFindsTheScheme() {
        val matches = corpus.schemes.map { Match(it, emptyList()) }
        val best = Ranker.byQuery(matches, "मिट्टी की जाँच और खाद की सलाह").first().scheme
        assertTrue(best.name, best.name.contains("Soil Health Card"))
    }

    // ---- replies ----

    private class Replies(vararg answers: String) : AiClient {
        val prompts = mutableListOf<String>()
        private val left = answers.toMutableList()
        override suspend fun generateJson(systemInstruction: String, prompt: String, schema: JsonObject): String {
            prompts += prompt
            return """{"answer":"${left.removeAt(0)}","cited_ids":["soil"],"unknown":false}"""
        }
    }

    private val soil = corpus.schemes.first { it.name.contains("Soil Health Card") }.let { it.copy(id = "soil", hindi = it.hindi!!.copy(id = "soil")) }
    private fun ask(client: AiClient, language: AnswerLanguage = hi) = runBlocking {
        SchemeAssistant(client).ask(testApplicant(), listOf(soil), emptyList(), "mitti ki jaanch kaise karaye", emptyList(), language)
    }

    @Test fun hindiAnswerIsGroundedInTheHindiEntry() {
        val client = Replies("नमूना मिट्टी जाँच प्रयोगशाला में भेजें।")
        assertTrue(ask(client) is AnswerResult.Answer)
        val prompt = client.prompts.single()
        assertTrue(prompt.contains("नमूना मिट्टी जाँच प्रयोगशाला में भेजें"))
        assertFalse(prompt.contains("Send the sample to a soil testing laboratory"))
        assertTrue(prompt.endsWith(ReplyLanguage.HINDI_REMINDER))
    }

    @Test fun romanisedReplyIsAskedForOnceMore() {
        val client = Replies("Mitti ka namuna laboratory mein bhejein.", "मिट्टी का नमूना प्रयोगशाला में भेजें।")
        assertEquals("मिट्टी का नमूना प्रयोगशाला में भेजें।", (ask(client) as AnswerResult.Answer).text)
        assertEquals(2, client.prompts.size)
    }

    @Test fun aReplyThatIsStillNotHindiIsNotShown() {
        val r = ask(Replies("Send the sample to a laboratory.", "Mitti ka namuna laboratory mein bhejein."))
        assertTrue((r as AnswerResult.Refused).message.contains("क्षमा करें"))
    }

    @Test fun englishAnswersAreNotCheckedForHindi() {
        val client = Replies("Send the sample to a soil testing laboratory.")
        assertTrue(ask(client, AnswerLanguage.ENGLISH) is AnswerResult.Answer)
        assertTrue(client.prompts.single().contains("Send the sample to a soil testing laboratory"))
    }
}
