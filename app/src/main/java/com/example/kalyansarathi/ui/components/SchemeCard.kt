/** One scheme card on the results screen: advice, match chips, Listen, and the expandable how-to-apply details. */
package com.example.kalyansarathi.ui.components

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.rag.Attribution
import com.example.kalyansarathi.rag.Benefit
import com.example.kalyansarathi.rag.Match
import com.example.kalyansarathi.rag.Scheme
import com.example.kalyansarathi.rag.inLanguage
import com.example.kalyansarathi.ui.benefitFrequencyRes
import com.example.kalyansarathi.ui.benefitKindRes
import com.example.kalyansarathi.ui.errorMessageRes
import com.example.kalyansarathi.ui.qualifyRes
import com.example.kalyansarathi.ui.speechLabels
import com.example.kalyansarathi.ui.stateLabelRes
import com.example.kalyansarathi.ui.withLanguage
import com.example.kalyansarathi.utils.SpeechStatus
import com.example.kalyansarathi.utils.applyStepsSpeech
import com.example.kalyansarathi.utils.schemeSpeech
import com.example.kalyansarathi.utils.telUri
import com.example.kalyansarathi.viewmodel.BenefitRow
import com.example.kalyansarathi.viewmodel.Explanation
import com.example.kalyansarathi.viewmodel.dedupeBenefitRows
import com.example.kalyansarathi.viewmodel.dedupeLines
import com.example.kalyansarathi.viewmodel.headlineBenefitIndex
import com.example.kalyansarathi.viewmodel.toAnswerLanguage
import com.example.kalyansarathi.viewmodel.userFacingLine
import com.example.kalyansarathi.viewmodel.withRupeeSign
import java.text.NumberFormat
import java.util.Locale

/** Official page for a scheme: the apply link if the corpus has one, else the source page. */
fun Scheme.officialUrl(): String = apply_url?.url ?: source_url

/**
 * One scheme, in a readable order. When the model wrote advice for it ([fit] + [advice], both checked in code) the card
 * leads with that, then the "why you match" ticks and the key documents; otherwise it leads with the stored one-line
 * benefit. The "How to apply" button (or a tap anywhere on the card) opens the details, application first: steps,
 * official page, documents, dates, helplines; then eligibility and exclusions; then description and benefits; then the
 * source line. All of that is stored scheme text in the chosen language. Every link comes from the validated
 * corpus: https links open in the browser (checked again in openLink), phone numbers open the dialer.
 * [explanation] is the grounded plain-language text.
 */
@Composable
fun SchemeCard(
    match: Match,
    /** The model's one-sentence reason this scheme suits the user (not an eligibility guarantee); null if none. */
    fit: String?,
    /** The model's short personalised advice in [adviceLanguage]; null means the stored scheme text is shown. */
    advice: String?,
    /** 1-based positions in scheme.documents of the documents to keep ready (shown from the stored text). */
    keyDocuments: List<Int>,
    language: Language,
    /** The language [fit] and [advice] are written in right now (differs from [language] during a language switch). */
    adviceLanguage: Language,
    attribution: Attribution?,
    explanation: Explanation?,
    speech: SpeechStatus,
    onExplain: () -> Unit,
    onPlayPause: (readAloudText: String) -> Unit,
    onStopSpeech: () -> Unit,
    /** Read-aloud state of the "Listen to the steps" button inside How to apply (its own speech id). */
    stepsSpeech: SpeechStatus,
    /** Reads just the application steps, in [language]. */
    onPlayPauseSteps: (readAloudText: String) -> Unit,
    onOpenLink: (String) -> Unit,
    onDial: (String) -> Unit,
    /** The user's gender, to lead with the matching benefit line when the benefits differ by gender. */
    applicantGender: Gender? = null
) {
    // Stored text says "Rs 6,000"; shown and read aloud as "₹6,000" (the corpus is not changed).
    val scheme = remember(match.scheme, language) { match.scheme.shownIn(language) }
    // Saveable and keyed by scheme: survives scrolling the card off screen, visiting the chat and rotation.
    var expanded by rememberSaveable(scheme.id) { mutableStateOf(false) }
    val title = if (language == Language.HINDI) scheme.name_hi ?: scheme.name else scheme.name
    val description = scheme.description?.text ?: scheme.summary?.text
    val qualifyLines = match.reasons.map { r -> stringResource(r.kind.qualifyRes()) }
    val criteria = dedupeLines(match.scheme.criteriaTexts(), scheme.criteriaTexts())
    val context = LocalContext.current

    val benefitRows = dedupeBenefitRows(scheme.benefits.map { BenefitRow(it.text, benefitChip(it)) })
    // Chosen from the English texts (the gender words it looks for are English), shown in the chosen language.
    val headline = scheme.benefits.getOrNull(headlineBenefitIndex(match.scheme.benefits.map { it.text }, applicantGender))
    val firstBenefit = benefitRows.firstOrNull { it.text == headline?.text?.trim() } ?: benefitRows.firstOrNull()
    val oneLiner = firstBenefit?.text?.takeIf { it.isNotBlank() } ?: description
    // With advice the card leads with it; the stored one-liner is only the fallback lead.
    val lead = if (advice == null) oneLiner else null
    val keepReady = keyDocuments.mapNotNull { scheme.documents.getOrNull(it - 1)?.text }

    // The card opens collapsed (name, advice or one-line benefit, match chips, Listen, "How to apply"); tapping the card
    // or the button shows the rest, application instructions first.
    val toggleLabel = stringResource(if (expanded) R.string.cd_collapse_card else R.string.cd_expand_card)
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = toggleLabel) { expanded = !expanded },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val where = if (scheme.level == "state" && scheme.state != null) {
                stateLabelRes(scheme.state)?.let { stringResource(it) } ?: scheme.state
            } else stringResource(R.string.level_central)
            Tag(where)

            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (advice != null) {
                if (fit != null) Text(fit, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                Text(advice, style = MaterialTheme.typography.bodyLarge)
            } else if (lead != null) {
                Text(lead, style = MaterialTheme.typography.bodyLarge, maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
            }
            if (!expanded && firstBenefit != null && firstBenefit.chip.isNotEmpty()) {
                Text(firstBenefit.chip, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            if (qualifyLines.isNotEmpty()) {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    qualifyLines.forEach { MatchChip(it) }
                }
            }

            if (fit != null && advice == null) {
                Text(stringResource(R.string.why_fits, fit), style = MaterialTheme.typography.bodyMedium)
            }
            if (keepReady.isNotEmpty()) {
                Heading(stringResource(R.string.keep_ready))
                keepReady.forEach { Bullet("• $it") }
            }

            // Listen sits near the top so it is reachable without scrolling.
            SpeechControls(
                status = speech,
                idleLabel = stringResource(R.string.listen),
                onPlayPause = {
                    // The explanation (in the chosen language) if there is one, else the advice (in its own language), else the
                    // full card text.
                    val text = (explanation as? Explanation.Text)?.text
                        ?: if (advice != null) cardSpeechText(match, context, adviceLanguage, fit, advice, keyDocuments)
                        else cardSpeechText(match, context, language)
                    onPlayPause(text)
                },
                onStop = onStopSpeech
            )

            ExpandButton(expanded) { expanded = !expanded }

            if (expanded) {
                ApplyDetails(scheme, onOpenLink, onDial) {
                    SpeechControls(
                        status = stepsSpeech,
                        idleLabel = stringResource(R.string.listen_steps),
                        onPlayPause = { onPlayPauseSteps(applyStepsSpeech(scheme, language, context.withLanguage(language).speechLabels())) },
                        onStop = onStopSpeech
                    )
                }
                EligibilityDetails(qualifyLines, criteria, scheme.exclusions.mapNotNull { userFacingLine(it.text) })

                // About the scheme: who runs it, what it is, everything it gives.
                scheme.ministry?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (description != null && description != lead) Text(description, style = MaterialTheme.typography.bodyLarge)
                if (benefitRows.isNotEmpty()) {
                    Heading(stringResource(R.string.label_benefit))
                    benefitRows.forEach { BenefitLine(it) }
                }
            }

            ExplanationBlock(explanation, onExplain)

            // A simpler explanation, only for Hindi cards that have no advice.
            // Not after a failure: the error above already offers "Try again", one button is enough.
            if (language == Language.HINDI && advice == null && explanation !is Explanation.Failed) ExplainButton(explanation, onExplain)

            if (expanded) {
                // The one source line: source name + a link to verify on the official page.
                val sourceName = if (language == Language.HINDI) attribution?.source_name_hi else attribution?.source_name
                Text(
                    stringResource(R.string.card_source, sourceName ?: stringResource(R.string.source_fallback)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LinkText(stringResource(R.string.verify_official_page)) { onOpenLink(scheme.source_url) }
            }
        }
    }
}

/** "How to apply ▼" when collapsed, "Hide details ▲" when open. The chevron is decorative (hidden from TalkBack). */
@Composable
private fun ExpandButton(expanded: Boolean, onToggle: () -> Unit) {
    OutlinedButton(onClick = onToggle, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(
            stringResource(if (expanded) R.string.hide_details else R.string.label_how_to_apply),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Text(if (expanded) "  ▲" else "  ▼", modifier = Modifier.clearAndSetSemantics { })
    }
}

/**
 * Everything needed to apply, in the order someone acts on it: the steps (with their links), the official application
 * page, the documents to keep ready, important dates and helplines.
 */
@Composable
private fun ApplyDetails(scheme: Scheme, onOpenLink: (String) -> Unit, onDial: (String) -> Unit, listenToSteps: @Composable () -> Unit) {
    if (scheme.apply_steps.isNotEmpty() || scheme.apply_url != null) {
        Heading(stringResource(R.string.label_how_to_apply))
        // A "Listen to the steps" button, only when there are steps to read.
        if (scheme.apply_steps.isNotEmpty()) listenToSteps()
        scheme.apply_steps.forEachIndexed { i, step ->
            val url = step.url
            if (url != null) LinkText("${i + 1}. ${step.text}") { onOpenLink(url) } else Bullet("${i + 1}. ${step.text}")
        }
        scheme.apply_url?.let { LinkText(stringResource(R.string.open_official_page)) { onOpenLink(it.url) } }
    }
    if (scheme.documents.isNotEmpty()) {
        Heading(stringResource(R.string.label_documents))
        scheme.documents.forEach { Bullet("• ${it.text}") }
    }
    if (scheme.deadlines.isNotEmpty()) {
        Heading(stringResource(R.string.label_deadlines))
        scheme.deadlines.forEach { Bullet("• ${it.text}") }
    }
    if (scheme.helplines.isNotEmpty()) {
        Heading(stringResource(R.string.label_helplines))
        scheme.helplines.forEach { h ->
            val tel = telUri(h.number)
            when {
                tel != null -> LinkText("${h.label}: ${h.number}") { onDial(tel) }
                h.url != null -> LinkText(h.label) { onOpenLink(h.url) }
                else -> Bullet("• ${h.label}${h.number?.let { ": $it" } ?: ""}")
            }
        }
    }
    if (scheme.documents.isEmpty() && scheme.apply_steps.isEmpty() && scheme.apply_url == null && scheme.helplines.isEmpty()) {
        Text(stringResource(R.string.no_details), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Why the user matches, the stated rules (with notes) and who cannot apply. */
@Composable
private fun EligibilityDetails(qualifyLines: List<String>, criteria: List<String>, exclusions: List<String>) {
    if (qualifyLines.isNotEmpty()) {
        Heading(stringResource(R.string.label_why_qualify))
        qualifyLines.forEach { Bullet("✓ $it") }
    }
    if (criteria.isNotEmpty()) {
        Heading(stringResource(R.string.label_eligibility))
        criteria.forEach { Bullet("• $it") }
    }
    if (exclusions.isNotEmpty()) {
        Heading(stringResource(R.string.label_exclusions))
        exclusions.forEach { Bullet("• $it") }
    }
}

/** "Explain in Hindi": asks for a plain-language explanation of the stored scheme text. */
@Composable
private fun ExplainButton(explanation: Explanation?, onExplain: () -> Unit) {
    OutlinedButton(
        onClick = onExplain,
        enabled = explanation !is Explanation.Loading,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    ) { Text(stringResource(R.string.explain_in_hindi)) }
}

@Composable
private fun MatchChip(text: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
        Text(
            "✓ $text",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp).clearAndSetSemantics { contentDescription = text },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

/** The scheme's texts as the card shows and reads them: in [language], amounts with the ₹ sign. */
private fun Scheme.shownIn(language: Language): Scheme = inLanguage(language.toAnswerLanguage()).withRupeeSign()

private fun Scheme.criteriaTexts(): List<String> =
    (eligibility_text + eligibility.unclear_rules + eligibility.notes).map { it.text }

/** The text read aloud for the card, in [language] (see [schemeSpeech]). */
private fun cardSpeechText(
    match: Match, context: Context, language: Language,
    fit: String? = null, advice: String? = null, keyDocuments: List<Int> = emptyList()
): String {
    val localized = context.withLanguage(language)
    return schemeSpeech(
        match.scheme.shownIn(language),
        match.reasons.map { localized.getString(it.kind.qualifyRes()) },
        language,
        localized.speechLabels(),
        fit, advice, keyDocuments
    )
}

@Composable
private fun benefitChip(b: Benefit): String = listOfNotNull(
    b.amount_inr?.let { "₹" + NumberFormat.getInstance(Locale("en", "IN")).format(it) },
    benefitKindRes(b.kind)?.let { stringResource(it) },
    benefitFrequencyRes(b.frequency)?.let { stringResource(it) }
).joinToString(" · ")

@Composable
private fun BenefitLine(row: BenefitRow) {
    Column {
        if (row.text.isNotEmpty()) Text(row.text, style = MaterialTheme.typography.bodyLarge)
        if (row.chip.isNotEmpty()) {
            Text(row.chip, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        }
    }
}

/** A tappable hyperlink: underlined, link-coloured, at least 48dp tall. */
@Composable
private fun LinkText(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.copy(textDecoration = TextDecoration.Underline),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp)
    )
}

@Composable
private fun ExplanationBlock(explanation: Explanation?, onRetry: () -> Unit) {
    when (explanation) {
        null -> {}
        Explanation.Loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Text(stringResource(R.string.explaining), style = MaterialTheme.typography.bodyMedium)
        }
        is Explanation.Text -> Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.primaryContainer) {
            Text(
                simpleMarkdown(explanation.text),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth().padding(12.dp)
            )
        }
        is Explanation.Failed -> Column {
            Text(
                stringResource(errorMessageRes(explanation.kind, explanation.reason)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error
            )
            TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.retry)) }
        }
    }
}

@Composable
private fun Tag(text: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Bullet(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 4.dp))
}
