/** Tests the mapping of TextToSpeech.setLanguage result codes. */
package com.example.kalyansarathi.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class TtsOutcomeTest {
    @Test fun availableCodesAreOk() {
        for (code in listOf(0, 1, 2)) assertEquals(LanguageOutcome.OK, classifyLanguageResult(code, engineAlive = true))
    }

    @Test fun notSupportedIsAlwaysAMissingVoice() {
        assertEquals(LanguageOutcome.VOICE_MISSING, classifyLanguageResult(-2, true))
        assertEquals(LanguageOutcome.VOICE_MISSING, classifyLanguageResult(-2, false))
    }

    @Test fun minusOneDependsOnWhetherTheEngineAnswers() {
        assertEquals(LanguageOutcome.VOICE_MISSING, classifyLanguageResult(-1, engineAlive = true))
        assertEquals(LanguageOutcome.ENGINE_ERROR, classifyLanguageResult(-1, engineAlive = false))
    }
}
