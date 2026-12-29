/** Tests what the phone's voice is given for Hindi text, through the real TextToSpeechManager and a stand-in speech engine. */
package com.example.kalyansarathi.utils

import android.app.Application
import android.speech.tts.TextToSpeech
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.rag.AnswerLanguage
import com.example.kalyansarathi.rag.inLanguage
import com.example.kalyansarathi.rag.realCorpus
import com.example.kalyansarathi.ui.speechPhrases
import com.example.kalyansarathi.ui.withLanguage
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class HindiReadAloudTest {
    private val app = RuntimeEnvironment.getApplication()
    private val phrases = app.withLanguage(Language.HINDI).speechPhrases()
    private lateinit var manager: TextToSpeechManager
    private lateinit var engine: ShadowTextToSpeech

    private val hindiVoice = Locale("hi", "IN")

    @Before fun startEngine() {
        ShadowTextToSpeech.addLanguageAvailability(Locale.ENGLISH)
        manager = TextToSpeechManager(app)
        manager.phrases = { app.withLanguage(it).speechPhrases() }
        engine = shadowOf(ShadowTextToSpeech.getLastTextToSpeechInstance())
        engine.onInitListener.onInit(TextToSpeech.SUCCESS)
    }

    /** Reads [text] aloud the way the chat does (the voice follows the text's own script) and returns what the engine got. */
    private fun read(text: String, appLanguage: Language = Language.ENGLISH): List<String> {
        ShadowTextToSpeech.addLanguageAvailability(hindiVoice)
        val result = manager.playOrPause("chat-1", text, SpeechText.languageOf(text, fallback = appLanguage))
        assertEquals(SpeakResult.STARTED, result)
        return engine.spokenTextList
    }

    @Test fun aHindiAnswerIsReadByTheHindiVoiceEvenWhenTheAppIsInEnglish() {
        val spoken = read("आपको हर साल ₹6,000 मिल सकते हैं। फ़ॉर्म pmkisan.gov.in पर भरें।").joinToString(" ")
        assertEquals(hindiVoice, engine.currentLanguage)
        assertEquals("chat-1", manager.speakingId.value)
        assertTrue(spoken, spoken.contains("6000 ${phrases.rupees}"))
        assertTrue(spoken, spoken.contains(phrases.linkOnScreen))
        assertFalse(spoken, spoken.contains("₹") || spoken.contains("gov.in"))
    }

    @Test fun anEnglishAnswerIsNotReadByTheHindiVoice() {
        read("You may get ₹6,000 a year.", appLanguage = Language.HINDI)
        assertEquals(Locale.ENGLISH, engine.currentLanguage)
    }

    /** Hindi read by an English voice is unintelligible: say nothing and offer to install the Hindi voice. */
    @Test fun withoutAHindiVoiceNothingIsReadAndTheInstallMessageShows() {
        assertEquals(SpeakResult.VOICE_MISSING, manager.playOrPause("chat-1", "आप आवेदन कर सकते हैं।", Language.HINDI))
        assertTrue(engine.spokenTextList.isEmpty())
        assertTrue(manager.voiceMissing.value)
    }

    @Test fun aLongHindiAnswerIsReadCompletelyAndInOrder() {
        val sentences = (1..40).map { "यह वाक्य संख्या $it है और इसमें योजना की जानकारी दी गई है।" }
        val spoken = read(sentences.joinToString(" "))
        assertTrue(spoken.size > 1)
        assertTrue(spoken.all { it.length <= SpeechText.CHUNK_SIZE })
        assertEquals(sentences.joinToString(" "), spoken.joinToString(" "))
    }

    /** Every Hindi scheme text the app can show, so no symbol or address reaches the voice. */
    @Test fun everyHindiSchemeTextCanBeSpoken() {
        realCorpus().schemes.map { it.inLanguage(AnswerLanguage.HINDI) }.forEach { s ->
            val texts = listOfNotNull(s.name_hi, s.description?.text) +
                (s.eligibility_text + s.exclusions + s.documents + s.deadlines).map { it.text } +
                s.benefits.map { it.text } + s.apply_steps.map { it.text } + s.helplines.map { it.label }
            texts.forEach { text ->
                val spoken = SpeechText.speakable(text, Language.HINDI, phrases)
                assertTrue("${s.id}: $text", spoken.any { it in 'ऀ'..'ॿ' })
                assertFalse("${s.id}: $spoken", SpeechText.hasUrl(spoken) || spoken.any { it in "₹<>*_`[]{}" })
            }
        }
    }
}
