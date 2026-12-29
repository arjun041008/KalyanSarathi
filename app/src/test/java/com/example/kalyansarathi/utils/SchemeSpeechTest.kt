/** Tests the spoken text built for a scheme card in English and Hindi. */
package com.example.kalyansarathi.utils

import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.rag.ApplyStep
import com.example.kalyansarathi.rag.Benefit
import com.example.kalyansarathi.rag.Fact
import com.example.kalyansarathi.rag.Helpline
import com.example.kalyansarathi.rag.Scheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchemeSpeechTest {
    private val en = SpeechLabels(
        SpeechPhrases("link on screen", "rupees"), "What you get", "Who can apply", "Who cannot apply", "Documents",
        "How to apply", "Deadlines", "Helplines", { if (it == "cash") "Cash" else null }, { if (it == "yearly") "Every year" else null }
    )
    private val hi = SpeechLabels(
        SpeechPhrases("लिंक स्क्रीन पर है", "रुपये"), "आपको क्या मिलेगा", "कौन आवेदन कर सकता है", "कौन आवेदन नहीं कर सकता",
        "दस्तावेज़", "आवेदन कैसे करें", "अंतिम तिथि", "हेल्पलाइन", { null }, { null }
    )
    private val phrases = SpeechPhrases("link on screen", "rupees")

    private fun fact(t: String) = Fact(t, "q")
    private val scheme = Scheme(
        id = "s", name = "PM Kisan", name_hi = "पीएम किसान", level = "central",
        description = fact("Income support to **farmers**."),
        benefits = listOf(Benefit("Rs 6,000 a year in three instalments", "q", 6000, "cash", "yearly")),
        eligibility_text = listOf(fact("Owns land (see https://pmkisan.gov.in/rules)")),
        exclusions = listOf(fact("Government employees")),
        documents = listOf(fact("Aadhaar card"), fact("Bank passbook")),
        apply_steps = listOf(
            ApplyStep("Register at the portal", "q", "https://pmkisan.gov.in/"),
            ApplyStep("Visit pmkisan.gov.in and fill the form", "q"),
            ApplyStep("Submit documents at the CSC", "q")
        ),
        deadlines = listOf(fact("Open all year")),
        helplines = listOf(Helpline("PM-Kisan helpline", "155261"), Helpline("Portal", null, "https://pmkisan.gov.in")),
        source_url = "https://pmkisan.gov.in", fetched_at = "", last_verified = ""
    )

    @Test fun readsEverySectionInOrder() {
        val t = schemeSpeech(scheme, listOf("Fits your work"), Language.ENGLISH, en)
        val order = listOf("PM Kisan.", "Income support to farmers.", "What you get.", "Who can apply.", "Fits your work.",
            "Who cannot apply.", "Documents.", "Aadhaar card.", "How to apply.", "Deadlines.", "Helplines.")
        var from = 0
        for (piece in order) {
            val i = t.indexOf(piece, from)
            assertTrue("missing or out of order: $piece in $t", i >= 0)
            from = i
        }
    }

    @Test fun noUrlsNoMarkupAndAmountsInWords() {
        val t = schemeSpeech(scheme, emptyList(), Language.ENGLISH, en)
        assertFalse(t, t.contains("http") || t.contains("gov.in") || t.contains("**") || t.contains("("))
        assertTrue(t, t.contains("rupees 6000"))
        assertTrue(t, t.contains("Cash, Every year"))
        // the structured amount is also read
        assertTrue(t, t.contains("rupees 6000, Cash"))
    }

    @Test fun linkOnScreenOncePerLinkedStep() {
        val t = schemeSpeech(scheme, emptyList(), Language.ENGLISH, en)
        assertTrue(t, t.contains("1. Register at the portal. link on screen."))
        assertTrue(t, t.contains("2. Visit and fill the form. link on screen."))
        assertTrue(t, t.contains("3. Submit documents at the CSC."))
        assertFalse(t, t.contains("CSC. link"))
    }

    @Test fun helplineNumberIsReadDigitByDigit() {
        val t = schemeSpeech(scheme, emptyList(), Language.ENGLISH, en)
        assertTrue(t, t.contains("PM-Kisan helpline. 1 5 5 2 6 1."))
        assertTrue(t, t.contains("Portal. link on screen."))
    }

    @Test fun hindiUsesHindiNameHeadingsAndRupees() {
        val t = schemeSpeech(scheme, emptyList(), Language.HINDI, hi)
        assertTrue(t, t.startsWith("पीएम किसान."))
        assertTrue(t, t.contains("आपको क्या मिलेगा."))
        assertTrue(t, t.contains("6000 रुपये"))
        assertTrue(t, t.contains("लिंक स्क्रीन पर है"))
    }

    @Test fun amountsAreSpokenAsLakhAndCrore() {
        assertEquals("rupees 3 lakh", amountWords(300_000, Language.ENGLISH, "rupees"))
        assertEquals("rupees 1.5 lakh", amountWords(150_000, Language.ENGLISH, "rupees"))
        assertEquals("rupees 2 crore", amountWords(20_000_000, Language.ENGLISH, "rupees"))
        assertEquals("5 लाख रुपये", amountWords(500_000, Language.HINDI, "रुपये"))
        assertEquals("rupees 4000", amountWords(4000, Language.ENGLISH, "rupees"))
    }

    @Test fun speakableCleansFreeText() {
        val t = SpeechText.speakable("**Apply** at https://a.gov.in/x or www.b.org. Pay Rs. 1,500 [now] 😀 ✓", Language.ENGLISH, phrases)
        assertEquals("Apply at link on screen or link on screen. Pay rupees 1500 now", t)
        assertEquals("1500 रुपये मिलेंगे", SpeechText.speakable("₹1,500 मिलेंगे", Language.HINDI, SpeechPhrases("x", "रुपये")))
        assertEquals("[see](http://x.in) page".let { SpeechText.speakable(it, Language.ENGLISH, phrases) }, "see page")
    }

    @Test fun longTextIsChunkedAtSentenceEndsBelowTheLimit() {
        val sentence = "This is one sentence of moderate length that keeps going for a while. "
        val text = sentence.repeat(300).trim()
        val chunks = SpeechText.split(text)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= SpeechText.CHUNK_SIZE && it.length <= SpeechText.MAX_UTTERANCE })
        assertTrue(chunks.all { it.endsWith(".") })
        assertEquals(text, chunks.joinToString(" "))
        // a single huge sentence is cut at spaces, never above the engine limit, nothing lost
        val huge = "word ".repeat(2000).trim()
        val parts = SpeechText.split(huge, maxLen = 10_000)
        assertTrue(parts.all { it.length <= SpeechText.MAX_UTTERANCE })
        assertEquals(huge, parts.joinToString(" "))
    }

    @Test fun adviceCardReadsAdviceKeyDocumentsAndStepsOnly() {
        val t = schemeSpeech(scheme, emptyList(), Language.ENGLISH, en,
            fit = "Suits a farmer like you", advice = "Register first, then keep your papers ready.", keyDocuments = listOf(2))
        assertTrue(t, t.startsWith("PM Kisan. Suits a farmer like you. Register first, then keep your papers ready."))
        assertTrue(t, t.contains("Documents. Bank passbook."))
        assertFalse("only the key document", t.contains("Aadhaar card"))
        assertTrue(t, t.contains("How to apply."))
        assertFalse("stored description and benefits are replaced by the advice", t.contains("Income support") || t.contains("What you get"))
    }

    @Test fun hindiAdviceCardAlsoReadsKeyDocumentsAndSteps() {
        val inHindi = scheme.copy(documents = scheme.documents.map { it.copy(text = "आधार कार्ड") },
            apply_steps = scheme.apply_steps.map { it.copy(text = "पोर्टल पर पंजीकरण करें", url = null) })
        val t = schemeSpeech(inHindi, emptyList(), Language.HINDI, hi,
            fit = "आपके लिए उपयुक्त", advice = "₹2 लाख तक मिल सकते हैं।", keyDocuments = listOf(1))
        assertTrue(t, t.contains("आपके लिए उपयुक्त.") && t.contains("2 लाख रुपये तक मिल सकते हैं।"))
        assertTrue(t, t.contains("आधार कार्ड") && t.contains("1. पोर्टल पर पंजीकरण करें"))
    }

    @Test fun stepsAloneAreReadForTheStepsButton() {
        val text = applyStepsSpeech(scheme, Language.ENGLISH, en)
        assertTrue(text.startsWith("How to apply. 1. Register at the portal. link on screen."))
        assertTrue(text.contains("3. Submit documents at the CSC."))
        assertFalse(text.contains("https"))
        assertFalse(text.contains("Aadhaar"))   // only the steps, not the documents
        assertEquals("", applyStepsSpeech(scheme.copy(apply_steps = emptyList(), apply_url = null), Language.ENGLISH, en))
    }
}
