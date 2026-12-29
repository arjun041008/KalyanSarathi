/** Follow-up chat screen: message list, text and microphone input, and the small footer note. */
package com.example.kalyansarathi.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R
import com.example.kalyansarathi.ui.components.CenteredContent
import com.example.kalyansarathi.ui.components.FooterNote
import com.example.kalyansarathi.ui.components.KalyanTopBar
import com.example.kalyansarathi.ui.components.MessageBubble
import com.example.kalyansarathi.ui.components.bottomBarInsets
import com.example.kalyansarathi.ui.components.rememberSpeechInput
import com.example.kalyansarathi.ui.components.speakFeedback
import com.example.kalyansarathi.utils.SpeechText
import com.example.kalyansarathi.utils.TextToSpeechManager
import com.example.kalyansarathi.utils.openLink
import com.example.kalyansarathi.viewmodel.CHAT_SLOW_HINT_MS
import com.example.kalyansarathi.viewmodel.SchemeFlowViewModel
import kotlinx.coroutines.delay

/** Grounded follow-up chat: text or microphone input; answers come from [SchemeFlowViewModel.ask]. */
@Composable
fun FollowUpScreen(viewModel: SchemeFlowViewModel, tts: TextToSpeechManager, onBack: () -> Unit) {
    val chat by viewModel.chat.collectAsState()
    val language by viewModel.language.collectAsState()
    val isAsking by viewModel.isAsking.collectAsState()
    val speakingId by tts.speakingId.collectAsState()
    val speechPaused by tts.paused.collectAsState()
    // Saveable: the draft survives rotation and a trip back to the results.
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val ttsMissing = stringResource(R.string.tts_unavailable)
    val ttsFallback = stringResource(R.string.tts_fallback)
    val linkFailed = stringResource(R.string.link_failed)
    val micDescription = stringResource(R.string.cd_microphone)
    val sendDescription = stringResource(R.string.cd_send)

    val startListening = rememberSpeechInput(language, stringResource(R.string.speak_prompt)) { input = it }

    // "Still working" line after a while in the thinking bubble.
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(isAsking) {
        slow = false
        if (isAsking) { delay(CHAT_SLOW_HINT_MS); slow = true }
    }
    // Keep the newest message (or the thinking cue) in view when the list grows, the cue changes or the keyboard moves.
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    LaunchedEffect(chat.size, isAsking, slow, imeBottom) {
        delay(60)   // let the resized list lay out first
        val last = listState.layoutInfo.totalItemsCount - 1
        if (last >= 0 && chat.isNotEmpty()) listState.animateScrollToItem(last)
    }

    Scaffold(
        modifier = Modifier.imePadding(),   // the one place the keyboard inset is applied
        topBar = { KalyanTopBar(stringResource(R.string.followup_title), language, viewModel::toggleLanguage, onBack) },
        bottomBar = {
            Surface(shadowElevation = 8.dp) {
                CenteredContent { Row(
                    Modifier.fillMaxWidth().bottomBarInsets().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.followup_hint)) },
                        maxLines = 3
                    )
                    OutlinedButton(
                        onClick = startListening,
                        modifier = Modifier.heightIn(min = 52.dp).semantics { contentDescription = micDescription }
                    ) { Text("🎤", modifier = Modifier.clearAndSetSemantics { }) }
                    Button(
                        onClick = { viewModel.ask(input); input = "" },
                        enabled = input.isNotBlank() && !isAsking,
                        modifier = Modifier.heightIn(min = 52.dp).semantics { contentDescription = sendDescription },
                        // Clear colours in both states: the default disabled look is too faint to read.
                        colors = ButtonDefaults.buttonColors(
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) { Text("➤", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics { }) }
                } }
            }
        }
    ) { padding ->
        CenteredContent(Modifier.padding(padding).fillMaxSize()) { LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Text(stringResource(R.string.followup_intro), style = MaterialTheme.typography.bodyMedium) }
            items(chat.size) { index ->
                val item = chat[index]
                val id = "chat-$index"
                MessageBubble(
                    item = item,
                    speech = tts.statusOf(id, speakingId, speechPaused),
                    onPlayPause = { text ->
                        // The answer's own language, not the app's: a restored English answer must not get the Hindi voice.
                        val voice = SpeechText.languageOf(text, fallback = language)
                        speakFeedback(context, tts.playOrPause(id, text, voice), ttsFallback, ttsMissing)
                    },
                    onStopSpeech = tts::stop,
                    language = language,
                    onOpenLink = { url ->
                        if (!openLink(context, url)) Toast.makeText(context, linkFailed, Toast.LENGTH_SHORT).show()
                    },
                    onRetry = item.retryQuestion?.let { q -> { viewModel.retryAsk(q) } }
                )
            }
            if (isAsking) item {
                Text(
                    stringResource(if (slow) R.string.still_working else R.string.thinking),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            item { FooterNote(Modifier.padding(top = 8.dp), stringResource(R.string.chat_footer_note)) }
        } }
    }
}
