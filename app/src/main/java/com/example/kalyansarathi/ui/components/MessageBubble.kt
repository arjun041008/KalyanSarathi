/** One chat bubble: text, retry, official-page buttons, small source links, and read-aloud. */
package com.example.kalyansarathi.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.rag.WebSource
import com.example.kalyansarathi.ui.errorMessageRes
import com.example.kalyansarathi.ui.withLanguage
import com.example.kalyansarathi.utils.SpeechStatus
import com.example.kalyansarathi.viewmodel.ChatItem
import com.example.kalyansarathi.viewmodel.fullText

/** Small links to the pages the internet text came from, as reported by the API (never links the model typed). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceLinks(sources: List<WebSource>, onOpenLink: (String) -> Unit) {
    Column {
        Text(stringResource(R.string.web_sources), style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            sources.forEach { source ->
                TextButton(
                    onClick = { onOpenLink(source.url) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(source.title.ifBlank { source.url }, style = MaterialTheme.typography.bodySmall,
                        textDecoration = TextDecoration.Underline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** One chat line. Cited schemes get an official-link button taken from the corpus, not from the model text. */
@Composable
fun MessageBubble(
    item: ChatItem,
    speech: SpeechStatus,
    onPlayPause: (String) -> Unit,
    onStopSpeech: () -> Unit,
    language: Language,
    onOpenLink: (String) -> Unit,
    onRetry: (() -> Unit)? = null
) {
    // An error is told in the language of the question (it can be Hindi while the app is in English).
    val text = if (item.error == null) item.fullText()
        else LocalContext.current.withLanguage(item.language ?: language).getString(errorMessageRes(item.error, item.errorReason))
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (item.fromUser) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = when {
                item.error != null -> MaterialTheme.colorScheme.errorContainer
                item.fromUser -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            modifier = Modifier.fillMaxWidth(0.88f)
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(simpleMarkdown(text), style = MaterialTheme.typography.bodyLarge)
                if (item.error != null && item.retryQuestion != null && onRetry != null) {
                    TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.retry))
                    }
                }
                item.cited.forEach { match ->
                    TextButton(
                        onClick = { onOpenLink(match.scheme.officialUrl()) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) { Text(stringResource(R.string.official_page_for, if (language == Language.HINDI) match.scheme.name_hi ?: match.scheme.name else match.scheme.name)) }
                }
                item.web?.let { SourceLinks(it.sources, onOpenLink) }
                if (!item.fromUser && item.error == null) {
                    SpeechControls(speech, stringResource(R.string.read_aloud), { onPlayPause(text) }, onStopSpeech)
                }
            }
        }
    }
}
