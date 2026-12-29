/** Interprets TextToSpeech.setLanguage result codes. */
package com.example.kalyansarathi.utils

/** What a TextToSpeech.setLanguage result means. */
enum class LanguageOutcome { OK, VOICE_MISSING, ENGINE_ERROR }

/**
 * Maps a setLanguage result code. Android uses -1 for both LANG_MISSING_DATA and a plain ERROR (for example
 * "not bound to TTS engine" after the engine process was killed), so the code alone cannot tell them apart:
 * [engineAlive] says whether the engine still answers (it lists voices). -2 (LANG_NOT_SUPPORTED) is always a missing voice.
 */
fun classifyLanguageResult(code: Int, engineAlive: Boolean): LanguageOutcome = when {
    code >= 0 -> LanguageOutcome.OK
    code == -2 -> LanguageOutcome.VOICE_MISSING
    engineAlive -> LanguageOutcome.VOICE_MISSING
    else -> LanguageOutcome.ENGINE_ERROR
}
