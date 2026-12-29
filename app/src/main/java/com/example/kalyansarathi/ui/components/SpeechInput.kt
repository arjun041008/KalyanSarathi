/** Launcher for the system speech dialog (speech to text) and short voice-result messages. */
package com.example.kalyansarathi.ui.components

import android.app.Activity
import android.content.Context
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.utils.SpeakResult
import com.example.kalyansarathi.utils.speechRecognizerIntent

/**
 * Returns a function that opens the system speech dialog and passes the recognised text to [onText].
 * Handled without crashing: no speech service on the phone (friendly message), the user cancelling (nothing
 * happens), a recogniser error or an empty result (message "could not hear you").
 */
@Composable
fun rememberSpeechInput(language: Language, prompt: String, onText: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val unavailable = stringResource(R.string.mic_unavailable)
    val nothingHeard = stringResource(R.string.mic_nothing_heard)
    val currentOnText = rememberUpdatedState(onText)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        when (result.resultCode) {
            Activity.RESULT_CANCELED -> {}   // user closed the dialog
            Activity.RESULT_OK -> {
                val text = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
                if (text.isNullOrBlank()) toast(context, nothingHeard) else currentOnText.value(text)
            }
            else -> toast(context, nothingHeard)   // recogniser error codes (audio, network, no match...)
        }
    }
    return {
        try {
            launcher.launch(speechRecognizerIntent(language, prompt))
        } catch (e: Exception) {   // ActivityNotFoundException, SecurityException on odd devices
            toast(context, unavailable)
        }
    }
}

/** Shows a short message for the voice results the user should know about (voice missing / could not speak). */
fun speakFeedback(context: Context, result: SpeakResult, fallbackMessage: String, failedMessage: String) {
    when (result) {
        SpeakResult.VOICE_FALLBACK -> toast(context, fallbackMessage)
        SpeakResult.FAILED -> toast(context, failedMessage)
        SpeakResult.ENGINE_ERROR -> toast(context, context.getString(R.string.tts_engine_error))
        else -> {}
    }
}

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
