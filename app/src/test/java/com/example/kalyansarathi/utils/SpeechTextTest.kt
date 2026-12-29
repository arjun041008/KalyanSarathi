/** Tests read-aloud of income signs and choosing the voice by the text's own language. */
package com.example.kalyansarathi.utils

import com.example.kalyansarathi.data.Language
import org.junit.Assert.assertEquals
import org.junit.Test

/** Income signs are read aloud; chat answers are spoken in their own language. */
class SpeechTextTest {
    private val english = SpeechPhrases("link on screen", "rupees")
    private val hindi = SpeechPhrases("लिंक स्क्रीन पर है", "रुपये", lessThan = "से कम", moreThan = "से ज़्यादा")

    @Test fun englishIncomeOptionsKeepTheirSigns() {
        // The form reads the question and then its options, joined with ". ".
        val spoken = SpeechText.speakable("Monthly income. <5000. 5000-10,000. >50,000", Language.ENGLISH, english)
        assertEquals("Monthly income. less than 5000. 5000-10000. more than 50000", spoken)
    }

    @Test fun signsBeforeRupeeAmountsAreSpokenToo() {
        assertEquals("less than rupees 5000", SpeechText.speakable("< ₹5,000", Language.ENGLISH, english))
        assertEquals("5000 रुपये से कम", SpeechText.speakable("<₹5,000", Language.HINDI, hindi))
        assertEquals("50000 से ज़्यादा", SpeechText.speakable(">50,000", Language.HINDI, hindi))
    }

    @Test fun anglesThatAreNotComparisonsAreStillDropped() {
        assertEquals("see note", SpeechText.speakable("see <note>", Language.ENGLISH, english))
    }

    @Test fun languageOfFollowsTheScriptOfTheText() {
        assertEquals(Language.ENGLISH, SpeechText.languageOf("You can apply at the CSC with Aadhaar.", Language.HINDI))
        assertEquals(Language.HINDI, SpeechText.languageOf("आप CSC पर आधार के साथ आवेदन कर सकते हैं।", Language.ENGLISH))
        // A web address inside a Hindi answer does not make it English.
        assertEquals(Language.HINDI, SpeechText.languageOf("यहाँ देखें: https://pmkisan.gov.in/registration", Language.ENGLISH))
        // No letters at all: keep the app language.
        assertEquals(Language.HINDI, SpeechText.languageOf("6000 / 12", Language.HINDI))
    }
}
