/** Per-question speaker and microphone buttons on the form and condition screens. */
package com.example.kalyansarathi.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R

/**
 * Speaker (read the question aloud / stop) and microphone (answer by speaking), 48dp touch targets.
 * [question] goes into the speaker's TalkBack label ("Read aloud: Which state...?") so each button is distinguishable.
 */
@Composable
fun VoiceButtons(question: String, isSpeaking: Boolean, onSpeak: () -> Unit, onMic: () -> Unit) {
    val speakDescription = if (isSpeaking) stringResource(R.string.stop_reading) else stringResource(R.string.cd_read_question, question)
    val micDescription = stringResource(R.string.cd_answer_by_voice)
    Row {
        IconButton(
            onClick = onSpeak,
            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).semantics { contentDescription = speakDescription }
        ) {
            Text(if (isSpeaking) "⏹️" else "🔊", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics { })
        }
        IconButton(
            onClick = onMic,
            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp).semantics { contentDescription = micDescription }
        ) {
            Text("🎤", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics { })
        }
    }
}
