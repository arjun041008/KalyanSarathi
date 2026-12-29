/** The conditional yes / no / not-sure question shown between the form and the results. */
package com.example.kalyansarathi.ui.screens

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.ui.components.VoiceButtons
import com.example.kalyansarathi.ui.components.rememberSpeechInput
import com.example.kalyansarathi.ui.components.speakFeedback
import com.example.kalyansarathi.utils.TextToSpeechManager
import com.example.kalyansarathi.viewmodel.FlowState
import com.example.kalyansarathi.viewmodel.SpeechMatch
import com.example.kalyansarathi.viewmodel.conditionsProgress

/**
 * One Yes / No / Not sure question at a time (can be read aloud or answered by voice). "Not sure" leaves the answer
 * unknown, which hides the schemes that need it (a skipped screening question asks its members one by one). The
 * progress bar counts only these questions ("question 2 of at most 4": the list shrinks as answers make questions
 * unnecessary), not the form.
 */
@Composable
fun ConditionsContent(state: FlowState.Conditions, language: Language, tts: TextToSpeechManager, onAnswer: (Boolean?) -> Unit) {
    val question = state.questions[state.index]
    val questionText = if (language == Language.HINDI) question.question_hi else question.question_en
    val progress = conditionsProgress(state.index, state.questions.size)
    val context = LocalContext.current
    val speakingId by tts.speakingId.collectAsState()
    val voiceFallback = stringResource(R.string.tts_fallback)
    val voiceFailed = stringResource(R.string.tts_unavailable)
    val noMatch = stringResource(R.string.mic_no_match)
    val startListening = rememberSpeechInput(language, stringResource(R.string.speak_prompt_answer)) { spoken ->
        val answer = SpeechMatch.yesNo(spoken)
        if (answer == null) Toast.makeText(context, noMatch, Toast.LENGTH_SHORT).show() else onAnswer(answer)
    }
    val id = "condition-${question.id}"
    // This search's answer (after Back), else the earlier search's answer (after "Change my answers").
    val previous = state.answers[question.id] ?: state.previous[question.id]

    Column(
        // Scrolls so a long question and its buttons still fit in landscape.
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Column {
            Text(stringResource(R.string.condition_progress, progress.done, progress.total), style = MaterialTheme.typography.bodyMedium)
            LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        Text(stringResource(R.string.condition_intro), style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.Top) {
            Text(
                questionText,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            VoiceButtons(
                question = questionText,
                isSpeaking = speakingId == id,
                onSpeak = { speakFeedback(context, tts.toggle(id, questionText, language), voiceFallback, voiceFailed) },
                onMic = startListening
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AnswerButton(R.string.yes, chosen = previous == true, Modifier.weight(1f)) { onAnswer(true) }
            AnswerButton(R.string.no, chosen = previous == false, Modifier.weight(1f)) { onAnswer(false) }
        }
        TextButton(onClick = { onAnswer(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(R.string.skip), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Yes or No. The earlier answer (after Back) is the filled button; with no answer both look the same. */
@Composable
private fun AnswerButton(@StringRes label: Int, chosen: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tall = modifier.heightIn(min = 56.dp)
    val text = @Composable { Text(stringResource(label), style = MaterialTheme.typography.titleMedium) }
    if (chosen) Button(onClick, tall) { text() } else OutlinedButton(onClick, tall) { text() }
}
