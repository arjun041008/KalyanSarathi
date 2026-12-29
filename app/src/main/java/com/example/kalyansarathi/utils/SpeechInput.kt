/** Builds the system speech-recognition intent. */
package com.example.kalyansarathi.utils

import android.content.Intent
import android.speech.RecognizerIntent
import com.example.kalyansarathi.data.Language

/** Intent for the system speech dialog (no microphone permission needed in our app). */
fun speechRecognizerIntent(language: Language, prompt: String): Intent =
    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (language == Language.HINDI) "hi-IN" else "en-IN")
        putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
    }
