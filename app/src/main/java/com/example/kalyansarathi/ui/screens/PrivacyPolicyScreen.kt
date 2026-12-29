package com.example.kalyansarathi.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.ui.components.CenteredContent
import com.example.kalyansarathi.ui.components.KalyanTopBar
import com.example.kalyansarathi.ui.components.ReadAloudButton
import com.example.kalyansarathi.ui.components.bottomBarInsets
import com.example.kalyansarathi.utils.TextToSpeechManager

private val POLICY_SECTIONS = listOf(
    R.string.pp_1_title to R.string.pp_1_body,
    R.string.pp_2_title to R.string.pp_2_body,
    R.string.pp_3_title to R.string.pp_3_body,
    R.string.pp_4_title to R.string.pp_4_body,
    R.string.pp_5_title to R.string.pp_5_body,
    R.string.pp_6_title to R.string.pp_6_body,
    R.string.pp_7_title to R.string.pp_7_body,
    R.string.pp_8_title to R.string.pp_8_body,
    R.string.pp_9_title to R.string.pp_9_body,
    R.string.pp_10_title to R.string.pp_10_body
)

/**
 * First launch: Accept / Decline (shown before anything else). From Home it is read-only with a Close button
 * ([requireAccept] = false), in which case [onAccept] is the close action.
 */
@Composable
fun PrivacyPolicyScreen(
    language: Language,
    tts: TextToSpeechManager,
    onToggleLanguage: () -> Unit,
    requireAccept: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val listState = rememberLazyListState()
    Scaffold(
        topBar = {
            KalyanTopBar(
                stringResource(R.string.privacy_policy), language, onToggleLanguage,
                onBack = if (requireAccept) null else onAccept
            )
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp) {
                Column {
                    HorizontalDivider()
                    CenteredContent { Row(Modifier.fillMaxWidth().bottomBarInsets().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (requireAccept) {
                            OutlinedButton(onClick = onDecline, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                                Text(stringResource(R.string.policy_decline))
                            }
                            Button(onClick = onAccept, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                                Text(stringResource(R.string.policy_accept))
                            }
                        } else {
                            Button(onClick = onAccept, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                                Text(stringResource(R.string.close))
                            }
                        }
                    } }
                }
            }
        }
    ) { padding ->
        CenteredContent(Modifier.padding(padding).fillMaxSize()) { Column(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { Text(stringResource(R.string.pp_updated), style = MaterialTheme.typography.bodySmall) }
                item { Text(stringResource(R.string.pp_intro), style = MaterialTheme.typography.bodyLarge) }
                item {
                    // The whole policy is read, so consent can be given by someone who cannot read it.
                    val parts = POLICY_SECTIONS.map { (t, b) -> stringResource(t) + ". " + stringResource(b) }
                    val full = stringResource(R.string.pp_intro) + " " + parts.joinToString(" ")
                    ReadAloudButton(tts, "privacy", full, language)
                }
                POLICY_SECTIONS.forEach { (title, body) ->
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                stringResource(title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(stringResource(body), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        } }
    }
}
