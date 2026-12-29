/** "Listen" / "Stop" button for whole-screen text (Home, privacy policy). */
package com.example.kalyansarathi.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.utils.TextToSpeechManager

/**
 * A "speaker + Listen" button that reads [text] aloud and turns into "Stop" while it speaks. For screens whose
 * main text must be listenable (home, privacy policy) by someone who cannot read it.
 */
@Composable
fun ReadAloudButton(tts: TextToSpeechManager, id: String, text: String, language: Language, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val speakingId by tts.speakingId.collectAsState()
    val speaking = speakingId == id
    val fallback = stringResource(R.string.tts_fallback)
    val failed = stringResource(R.string.tts_unavailable)
    OutlinedButton(
        onClick = { speakFeedback(context, tts.toggle(id, text, language), fallback, failed) },
        modifier = modifier.heightIn(min = 52.dp)
    ) {
        // The icon is decorative (hidden from TalkBack); the accessible name is just "Listen" / "Stop".
        IconLabel(if (speaking) "⏹️" else "🔊", stringResource(if (speaking) R.string.stop_reading else R.string.listen))
    }
}
