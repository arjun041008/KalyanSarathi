/** Shared screen scaffolding: top bar, footer note, loading and error boxes, width cap and bottom-bar insets. */
package com.example.kalyansarathi.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.ui.messageRes
import com.example.kalyansarathi.viewmodel.FailureKind

/**
 * Padding for bottom bars: clears the gesture navigation bar. The keyboard is handled once, by `imePadding()` on the
 * screen's Scaffold (manifest uses adjustNothing), never here, or the inset would be applied twice.
 */
@Composable
fun Modifier.bottomBarInsets(): Modifier =
    windowInsetsPadding(WindowInsets.navigationBars)

/** Widest a column of text and buttons gets; beyond this (tablets, foldables, landscape) lines get too long to read. */
val MAX_CONTENT_WIDTH = 640.dp

/**
 * Centres [content] and caps its width at [MAX_CONTENT_WIDTH]. On a phone in portrait it changes nothing.
 * Pass `Modifier.fillMaxSize()` (plus the Scaffold padding) for a screen body; a child that fills its parent then
 * fills the capped width.
 */
@Composable
fun CenteredContent(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = MAX_CONTENT_WIDTH), content = content)
    }
}

/** Height below which a screen counts as "compact" (a phone in landscape): bars shrink, action buttons scroll. */
private const val COMPACT_HEIGHT_DP = 480

/** True on a short screen (phone in landscape), where fixed top and bottom bars would take about half the height. */
@Composable
fun isCompactHeight(): Boolean = LocalConfiguration.current.screenHeightDp < COMPACT_HEIGHT_DP

/** Top bar with optional back arrow and the English/Hindi toggle (present on every screen). Slimmer on a short screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KalyanTopBar(
    title: String,
    language: Language,
    onToggleLanguage: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    if (isCompactHeight()) {
        // Same controls as the normal bar in a 48dp row (TopAppBar is a fixed 64dp in this Material version).
        Surface(color = MaterialTheme.colorScheme.primary) {
            Row(
                Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).height(48.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) BackButton(onBack)
                Text(title, color = onPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                LanguageToggle(language, onToggleLanguage)
            }
        }
        return
    }
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold) },
        navigationIcon = { if (onBack != null) BackButton(onBack) },
        actions = { LanguageToggle(language, onToggleLanguage) },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = onPrimary
        )
    )
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    val backDescription = stringResource(R.string.cd_back)
    IconButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = backDescription }) {
        Text("←", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.clearAndSetSemantics { })
    }
}

/** Shows the language you will switch TO, written in that language. */
@Composable
private fun LanguageToggle(language: Language, onToggleLanguage: () -> Unit) {
    val languageDescription = stringResource(R.string.cd_switch_language)
    TextButton(
        onClick = onToggleLanguage,
        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = languageDescription },
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onPrimary)
    ) { Text(if (language == Language.ENGLISH) "हिन्दी" else "English", fontWeight = FontWeight.Bold) }
}

/** The one small, muted line at the bottom of Home and the chat (the chat passes its own [text]). */
@Composable
fun FooterNote(modifier: Modifier = Modifier, text: String = stringResource(R.string.footer_note)) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth()
    )
}

/** Full-screen spinner with a message. */
@Composable
fun LoadingBox(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(message, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

/** Full-screen error message for [kind] with a "Try again" button. */
@Composable
fun ErrorBox(kind: FailureKind, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            stringResource(kind.messageRes()),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.retry))
        }
    }
}
