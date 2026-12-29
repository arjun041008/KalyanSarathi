/** The screen after the form: loading, conditional questions, result cards with notes and actions, errors. */
package com.example.kalyansarathi.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.example.kalyansarathi.network.ErrorReason
import com.example.kalyansarathi.ui.components.CenteredContent
import com.example.kalyansarathi.ui.components.ErrorBox
import com.example.kalyansarathi.ui.components.KalyanTopBar
import com.example.kalyansarathi.ui.components.LoadingBox
import com.example.kalyansarathi.ui.components.SchemeCard
import com.example.kalyansarathi.ui.components.bottomBarInsets
import com.example.kalyansarathi.ui.components.isCompactHeight
import com.example.kalyansarathi.ui.components.speakFeedback
import com.example.kalyansarathi.ui.errorMessageRes
import com.example.kalyansarathi.ui.skippedRes
import com.example.kalyansarathi.utils.TextToSpeechManager
import com.example.kalyansarathi.utils.openDialer
import com.example.kalyansarathi.utils.openLink
import com.example.kalyansarathi.viewmodel.AiStatus
import com.example.kalyansarathi.viewmodel.Explanation
import com.example.kalyansarathi.viewmodel.FailureKind
import com.example.kalyansarathi.viewmodel.FlowState
import com.example.kalyansarathi.viewmodel.SchemeFlowViewModel

/**
 * Everything after the form: loading, conditional questions, ranked cards, error with retry.
 * The state machine lives in [SchemeFlowViewModel]; this just draws the current [FlowState].
 */
@Composable
fun SearchScreen(
    viewModel: SchemeFlowViewModel,
    tts: TextToSpeechManager,
    onBack: () -> Unit,
    onEditAnswers: () -> Unit,
    onAsk: () -> Unit
) {
    val flow by viewModel.flow.collectAsState()
    val language by viewModel.language.collectAsState()
    val explanations by viewModel.explanations.collectAsState()
    val writingAdvice by viewModel.writingAdvice.collectAsState()
    val rewriteFailed by viewModel.adviceRewriteFailed.collectAsState()
    // Phone in landscape: little height, so the action buttons scroll with the cards instead of a fixed bottom bar.
    val compactHeight = isCompactHeight()
    val profile by viewModel.profile.collectAsState()
    val speakingId by tts.speakingId.collectAsState()
    val speechPaused by tts.paused.collectAsState()
    val context = LocalContext.current
    val ttsMissing = stringResource(R.string.tts_unavailable)
    val ttsFallback = stringResource(R.string.tts_fallback)
    val linkFailed = stringResource(R.string.link_failed)
    val openUrl: (String) -> Unit = { url -> if (!openLink(context, url)) Toast.makeText(context, linkFailed, Toast.LENGTH_SHORT).show() }
    // Hoisted here (and saved per screen by KalyanSarathiApp's SaveableStateHolder) so the position survives the loader,
    // a visit to the chat and rotation.
    val listState = rememberLazyListState()

    // While the advice is being rewritten, or when that failed, the cards still show it in the previous language.
    val adviceLanguage = if (rewriteFailed == null && !writingAdvice) language else language.other()

    val results = flow as? FlowState.Results
    val inLaterQuestion = (flow as? FlowState.Conditions)?.let { it.index > 0 } == true
    // Back inside the conditional questions steps to the previous question; from the first one it leaves.
    BackHandler(enabled = inLaterQuestion) { viewModel.previousCondition() }
    Scaffold(
        topBar = {
            KalyanTopBar(stringResource(R.string.results_title), language, viewModel::toggleLanguage) {
                if (!viewModel.previousCondition()) onBack()
            }
        },
        bottomBar = {
            if (results != null && !compactHeight) {
                Surface(shadowElevation = 8.dp) {
                    CenteredContent { ResultActions(results, onEditAnswers, onAsk, Modifier.bottomBarInsets().padding(12.dp)) }
                }
            }
        }
    ) { padding ->
        CenteredContent(Modifier.padding(padding).fillMaxSize()) { when (val state = flow) {
            FlowState.Idle, FlowState.Loading -> LoadingBox(stringResource(R.string.loading_schemes))
            FlowState.Selecting -> LoadingBox(stringResource(R.string.selecting_schemes))
            is FlowState.Failure -> ErrorBox(state.kind, viewModel::retry)
            is FlowState.Conditions -> ConditionsContent(state, language, tts, viewModel::answerCondition)
            // A language change keeps these cards (and the scroll position) and only rewrites their advice in place.
            is FlowState.Results -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val skipped = state.ai as? AiStatus.Skipped
                        Text(
                            stringResource(
                                when {
                                    state.matches.isEmpty() -> R.string.results_empty_title
                                    // Without the AI step these are rule matches, not a "best fit" choice.
                                    skipped != null -> R.string.results_rule_title
                                    else -> R.string.results_top_title
                                }
                            ),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(if (state.matches.isEmpty()) R.string.results_empty_body else R.string.results_note),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (skipped != null && state.matches.isNotEmpty()) AiSkippedNote(skipped)
                        rewriteFailed?.let { reason -> RewriteFailedNote(reason, language, viewModel::retryAdviceRewrite) }
                        if (writingAdvice) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text(stringResource(R.string.results_translating), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if ((profile?.age ?: 18) < 18) {
                            Text(stringResource(R.string.results_minor_note), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                items(state.picks, key = { it.match.scheme.id }) { pick ->
                    val match = pick.match
                    val id = match.scheme.id
                    val explanation = explanations[id]
                    SchemeCard(
                        match = match,
                        fit = pick.fit,
                        advice = pick.advice,
                        keyDocuments = pick.keyDocuments,
                        language = language,
                        adviceLanguage = adviceLanguage,
                        attribution = state.attribution,
                        explanation = explanation,
                        speech = tts.statusOf(id, speakingId, speechPaused),
                        onExplain = { viewModel.explain(match) },
                        onStopSpeech = tts::stop,
                        onPlayPause = { text ->
                            // Everything is in the chosen language, except advice that is not rewritten yet.
                            val voice = if (explanation !is Explanation.Text && pick.advice != null) adviceLanguage else language
                            speakFeedback(context, tts.playOrPause(id, text, voice), ttsFallback, ttsMissing)
                        },
                        stepsSpeech = tts.statusOf("$id-steps", speakingId, speechPaused),
                        onPlayPauseSteps = { text ->
                            speakFeedback(context, tts.playOrPause("$id-steps", text, language), ttsFallback, ttsMissing)
                        },
                        onDial = { tel ->
                            if (!openDialer(context, tel)) Toast.makeText(context, linkFailed, Toast.LENGTH_SHORT).show()
                        },
                        onOpenLink = openUrl,
                        applicantGender = profile?.gender
                    )
                }
                if (compactHeight) item { ResultActions(state, onEditAnswers, onAsk, Modifier.bottomBarInsets()) }
            }
        } }
    }
}

/** "Change answers" and "Ask a question": a fixed bottom bar normally, the last list item in compact-height landscape. */
@Composable
private fun ResultActions(results: FlowState.Results, onEditAnswers: () -> Unit, onAsk: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onEditAnswers, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
            Text(stringResource(R.string.edit_answers))
        }
        if (results.matches.isNotEmpty()) {
            Button(onClick = onAsk, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                Text(stringResource(R.string.ask_question))
            }
        }
    }
}

/**
 * The advice could not be written in the newly chosen language: the cards keep it in the previous language. Says so,
 * with the cause, and offers "Try again".
 */
@Composable
private fun RewriteFailedNote(reason: ErrorReason, language: Language, onRetry: () -> Unit) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.errorContainer) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(if (language == Language.HINDI) R.string.rewrite_failed_hi else R.string.rewrite_failed_en),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                stringResource(errorMessageRes(FailureKind.SERVICE, reason)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.retry)) }
        }
    }
}

private fun Language.other() = if (this == Language.HINDI) Language.ENGLISH else Language.HINDI

/** Calm, non-error note that the cards are rule-based matches because the AI step was skipped, with the cause if known. */
@Composable
private fun AiSkippedNote(skipped: AiStatus.Skipped) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.ai_skipped_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            val reason = skipped.reason.skippedRes()?.let { stringResource(it) + " " } ?: ""
            Text(
                reason + stringResource(R.string.ai_skipped_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}
