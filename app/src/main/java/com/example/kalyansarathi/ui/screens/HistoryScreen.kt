/** Saved searches: reopen or delete a previous search. */
package com.example.kalyansarathi.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.ChatSession
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.data.UserProfile
import com.example.kalyansarathi.data.decodeIds
import com.example.kalyansarathi.ui.components.CenteredContent
import com.example.kalyansarathi.ui.components.KalyanTopBar
import com.example.kalyansarathi.ui.labelRes
import com.example.kalyansarathi.ui.stateLabelRes
import com.example.kalyansarathi.viewmodel.HistoryViewModel
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * List of saved searches: open one again or delete it. Each row shows state, occupation, age, language, date and the
 * number of schemes, so two searches can be told apart. [profiles] maps ChatSession.userProfileId to its saved profile
 * (a row without one shows the rest).
 */
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    profiles: Map<Long, UserProfile>,
    language: Language,
    onToggleLanguage: () -> Unit,
    onBack: () -> Unit,
    onOpen: (ChatSession) -> Unit
) {
    val sessions by viewModel.chatSessions.collectAsState()
    var toDelete by remember { mutableStateOf<ChatSession?>(null) }
    val locale = if (language == Language.HINDI) Locale("hi", "IN") else Locale.ENGLISH
    val dateFormat = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale) }
    val deleteDescription = stringResource(R.string.cd_delete_search)
    // Dialog text resolved outside the dialog window so the in-app language is used.
    val deleteTitle = stringResource(R.string.delete_title)
    val deleteBody = stringResource(R.string.delete_confirmation)
    val deleteLabel = stringResource(R.string.delete)
    val cancelLabel = stringResource(R.string.cancel)

    Scaffold(
        topBar = { KalyanTopBar(stringResource(R.string.history_title), language, onToggleLanguage, onBack) }
    ) { padding ->
        if (sessions.isEmpty()) {
            Column(Modifier.padding(padding).fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.history_empty_hint), style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            CenteredContent(Modifier.padding(padding).fillMaxSize()) { LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(sessions, key = { it.id }) { session ->
                    Card(Modifier.fillMaxWidth().clickable { onOpen(session) }) {
                        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                // Old (v1) rows have a free-text title; show it unchanged if it is not a state name.
                                val title = stateLabelRes(session.title)?.let { stringResource(it) } ?: session.title
                                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                profiles[session.userProfileId]?.let { p ->
                                    Text(
                                        stringResource(R.string.history_profile, stringResource(p.occupation.labelRes()), p.age),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                }
                                Text(dateFormat.format(Date(session.timestamp)), style = MaterialTheme.typography.bodyMedium)
                                val count = decodeIds(session.schemeIds).size
                                val languageName = stringResource(
                                    if (session.language == Language.HINDI) R.string.language_name_hindi else R.string.language_name_english
                                )
                                Text(
                                    listOfNotNull(
                                        stringResource(R.string.history_language, languageName),
                                        if (count > 0) stringResource(R.string.history_schemes, count) else null
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            // The label sits on the icon itself so TalkBack reads it in the app language.
                            IconButton(
                                onClick = { toDelete = session },
                                modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                            ) { Text("🗑", style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics { contentDescription = deleteDescription }) }
                        }
                    }
                }
            } }
        }
    }

    toDelete?.let { session ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(deleteTitle) },
            text = { Text(deleteBody) },
            confirmButton = {
                TextButton(onClick = { viewModel.deleteChatSession(session); toDelete = null }) {
                    Text(deleteLabel)
                }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text(cancelLabel) } }
        )
    }
}
