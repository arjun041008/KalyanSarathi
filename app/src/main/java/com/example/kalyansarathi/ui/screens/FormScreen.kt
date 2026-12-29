/** The eligibility form screen: all questions on one page, with read-aloud and spoken answers. */
package com.example.kalyansarathi.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.data.UserProfile
import com.example.kalyansarathi.ui.components.CenteredContent
import com.example.kalyansarathi.ui.components.KalyanTopBar
import com.example.kalyansarathi.ui.components.OptionGroup
import com.example.kalyansarathi.ui.components.VoiceButtons
import com.example.kalyansarathi.ui.components.bottomBarInsets
import com.example.kalyansarathi.ui.components.isCompactHeight
import com.example.kalyansarathi.ui.components.rememberSpeechInput
import com.example.kalyansarathi.ui.components.speakFeedback
import com.example.kalyansarathi.ui.errorRes
import com.example.kalyansarathi.ui.labelRes
import com.example.kalyansarathi.ui.stateLabelRes
import com.example.kalyansarathi.ui.withLanguage
import com.example.kalyansarathi.utils.TextToSpeechManager
import com.example.kalyansarathi.viewmodel.FormField
import com.example.kalyansarathi.viewmodel.FormOptions
import com.example.kalyansarathi.viewmodel.FormViewModel
import com.example.kalyansarathi.viewmodel.SpeechMatch
import com.example.kalyansarathi.viewmodel.formProgress
import com.example.kalyansarathi.viewmodel.spokenKeywords
import java.text.Collator

/**
 * The whole short form on one scrollable page, with a progress bar. All options come from [FormOptions].
 * Every question has a speaker (reads the question and its options) and a microphone (the spoken answer is matched to
 * an option by [SpeechMatch]; if nothing matches the user is asked to tap).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FormScreen(
    viewModel: FormViewModel,
    tts: TextToSpeechManager,
    language: Language,
    onToggleLanguage: () -> Unit,
    onBack: () -> Unit,
    onSubmit: (UserProfile) -> Unit
) {
    val form by viewModel.form.collectAsState()
    // After a failed submit, scroll to the first invalid question (and focus the age field if that is it).
    val requesters = remember { FormField.values().associateWith { BringIntoViewRequester() } }
    val ageFocus = remember { FocusRequester() }
    var failedSubmits by remember { mutableStateOf(0) }
    LaunchedEffect(failedSubmits) {
        if (failedSubmits == 0) return@LaunchedEffect
        val first = viewModel.form.value.errors().minByOrNull { it.ordinal } ?: return@LaunchedEffect
        requesters.getValue(first).bringIntoView()
        if (first == FormField.AGE) runCatching { ageFocus.requestFocus() }
    }
    val errors = form.visibleErrors()
    @Composable fun errorFor(field: FormField): String? =
        if (field in errors) stringResource(field.errorRes()) else null

    // Going back from a half-filled form asks first, so answers are not lost by accident.
    var confirmDiscard by remember { mutableStateOf(false) }
    // Dialog text is resolved here (outside the dialog window) so it always uses the in-app language.
    val discardTitle = stringResource(R.string.discard_title)
    val discardBody = stringResource(R.string.discard_body)
    val discardConfirm = stringResource(R.string.discard_confirm)
    val discardKeep = stringResource(R.string.discard_keep)
    // No question once these answers were searched (and saved to history): nothing would be lost.
    val requestBack = { if (form.needsDiscardConfirm()) confirmDiscard = true else onBack() }
    BackHandler(enabled = form.needsDiscardConfirm()) { confirmDiscard = true }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(discardTitle) },
            text = { Text(discardBody) },
            // Two full-width, tall buttons stacked: "Stay" (safe, filled) above "Go back" (loses answers), so a mis-tap is less likely.
            confirmButton = {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { confirmDiscard = false }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Text(discardKeep, style = MaterialTheme.typography.titleMedium)
                    }
                    OutlinedButton(
                        onClick = { confirmDiscard = false; viewModel.reset(); onBack() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                    ) { Text(discardConfirm, style = MaterialTheme.typography.titleMedium) }
                }
            }
        )
    }

    // ---- voice: read-aloud and spoken answers ----
    val context = LocalContext.current
    val speakingId by tts.speakingId.collectAsState()
    val voiceFallback = stringResource(R.string.tts_fallback)
    val voiceFailed = stringResource(R.string.tts_unavailable)
    val noMatch = stringResource(R.string.mic_no_match)
    fun speak(id: String, text: String) = speakFeedback(context, tts.toggle(id, text, language), voiceFallback, voiceFailed)

    // On-screen labels in BOTH languages, so a spoken answer matches whichever language the user speaks.
    val english = remember(context) { context.withLanguage(Language.ENGLISH) }
    val hindi = remember(context) { context.withLanguage(Language.HINDI) }
    fun labels(@StringRes res: Int): List<String> =
        listOf(english.getString(res), hindi.getString(res)).flatMap { listOf(it, it.substringBefore(" (")) }

    var micField by remember { mutableStateOf<FormField?>(null) }
    val startListening = rememberSpeechInput(language, stringResource(R.string.speak_prompt_answer)) { spoken ->
        var understood = true
        when (micField) {
            FormField.STATE -> SpeechMatch.pick(spoken, FormOptions.STATES.map { s ->
                s to (stateLabelRes(s)?.let { labels(it) + s } ?: listOf(s))
            })?.let(viewModel::setState) ?: run { understood = false }
            FormField.AGE -> SpeechMatch.spokenAge(spoken)?.let { viewModel.setAge(it.toString()) } ?: run { understood = false }
            FormField.GENDER -> SpeechMatch.pick(spoken, FormOptions.GENDERS.map { it to labels(it.labelRes()) + it.spokenKeywords() })
                ?.let(viewModel::setGender) ?: run { understood = false }
            FormField.CATEGORY -> SpeechMatch.pick(spoken, FormOptions.CATEGORIES.map { it to labels(it.labelRes()) + it.spokenKeywords() })
                ?.let(viewModel::setCategory) ?: run { understood = false }
            FormField.INCOME -> SpeechMatch.pick(spoken, FormOptions.INCOME_RANGES.map { it to labels(it.labelRes()) + it.spokenKeywords() })
                ?.let(viewModel::setIncome) ?: run { understood = false }
            FormField.OCCUPATION -> SpeechMatch.pick(spoken, FormOptions.OCCUPATIONS.map { it to labels(it.labelRes()) + it.spokenKeywords() })
                ?.let(viewModel::setOccupation) ?: run { understood = false }
            FormField.LIVING_AREA -> SpeechMatch.pick(spoken, FormOptions.LIVING_AREAS.map { it to labels(it.labelRes()) + it.spokenKeywords() })
                ?.let(viewModel::setLivingArea) ?: run { understood = false }
            FormField.MINORITY -> SpeechMatch.yesNo(spoken)?.let(viewModel::setMinority) ?: run { understood = false }
            null -> {}
        }
        if (!understood) Toast.makeText(context, noMatch, Toast.LENGTH_SHORT).show()
    }
    fun mic(field: FormField): () -> Unit = { micField = field; startListening() }

    val compactHeight = isCompactHeight()
    val submitButton: @Composable () -> Unit = {
        Button(
            onClick = {
                val profile = viewModel.submit(language)
                if (profile == null) failedSubmits++ else onSubmit(profile)
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        ) { Text(stringResource(R.string.form_submit), style = MaterialTheme.typography.titleMedium) }
    }
    Scaffold(
        modifier = Modifier.imePadding(),   // the one place the keyboard inset is applied
        topBar = { KalyanTopBar(stringResource(R.string.form_title), language, onToggleLanguage, requestBack) },
        bottomBar = {
            // On a short screen (phone in landscape) the button scrolls at the end of the form instead.
            if (!compactHeight) Surface(shadowElevation = 8.dp) {
                CenteredContent { Column(Modifier.fillMaxWidth().bottomBarInsets().padding(16.dp)) { submitButton() } }
            }
        }
    ) { padding ->
        CenteredContent(Modifier.padding(padding).fillMaxSize()) { Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            val progress = formProgress(form)
            Column {
                Text(stringResource(R.string.form_progress, progress.done, progress.total), style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(
                    progress = { progress.fraction },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                )
            }
            Text(stringResource(R.string.form_privacy_note), style = MaterialTheme.typography.bodyMedium)

            @Composable
            fun Question(
                field: FormField, @StringRes title: Int, hint: Int? = null,
                optionLabels: List<String> = emptyList(), content: @Composable () -> Unit
            ) {
                val titleText = stringResource(title)
                val hintText = hint?.let { stringResource(it) }
                val id = "form-${field.name}"
                // Read the question, its hint and (for short lists) the options.
                val spoken = listOfNotNull(titleText, hintText).plus(optionLabels).joinToString(". ")
                Box(
                    Modifier.bringIntoViewRequester(requesters.getValue(field))
                ) {
                    FormSection(
                        title = titleText, error = errorFor(field), hint = hintText,
                        isSpeaking = speakingId == id, onSpeak = { speak(id, spoken) }, onMic = mic(field), content = content
                    )
                }
            }

            Question(FormField.STATE, R.string.q_state) {
                StatePicker(selected = form.state, onSelect = viewModel::setState)
            }
            Question(FormField.AGE, R.string.q_age) {
                OutlinedTextField(
                    value = form.ageText,
                    onValueChange = viewModel::setAge,
                    modifier = Modifier.fillMaxWidth().focusRequester(ageFocus),
                    textStyle = MaterialTheme.typography.titleMedium,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = errorFor(FormField.AGE) != null,
                    label = { Text(stringResource(R.string.age_hint)) }
                )
            }
            Question(FormField.GENDER, R.string.q_gender, optionLabels = FormOptions.GENDERS.map { stringResource(it.labelRes()) }) {
                OptionGroup(FormOptions.GENDERS, form.gender, { stringResource(it.labelRes()) }, viewModel::setGender)
            }
            Question(FormField.CATEGORY, R.string.q_category, R.string.q_category_hint, FormOptions.CATEGORIES.map { stringResource(it.labelRes()) }) {
                OptionGroup(FormOptions.CATEGORIES, form.category, { stringResource(it.labelRes()) }, viewModel::setCategory)
            }
            Question(FormField.INCOME, R.string.q_income, R.string.q_income_hint, FormOptions.INCOME_RANGES.map { stringResource(it.labelRes()) }) {
                OptionGroup(FormOptions.INCOME_RANGES, form.income, { stringResource(it.labelRes()) }, viewModel::setIncome)
            }
            Question(FormField.OCCUPATION, R.string.q_occupation, optionLabels = FormOptions.OCCUPATIONS.map { stringResource(it.labelRes()) }) {
                OptionGroup(FormOptions.OCCUPATIONS, form.occupation, { stringResource(it.labelRes()) }, viewModel::setOccupation)
            }
            Question(FormField.LIVING_AREA, R.string.q_area, optionLabels = FormOptions.LIVING_AREAS.map { stringResource(it.labelRes()) }) {
                OptionGroup(FormOptions.LIVING_AREAS, form.livingArea, { stringResource(it.labelRes()) }, viewModel::setLivingArea)
            }
            Question(FormField.MINORITY, R.string.q_minority, R.string.q_minority_hint) {
                OptionGroup(
                    listOf(true, false), form.minority,
                    { stringResource(if (it) R.string.yes else R.string.no) }, viewModel::setMinority
                )
            }
            if (compactHeight) Box(Modifier.bottomBarInsets()) { submitButton() }
        } }
    }
}

@Composable
private fun FormSection(
    title: String, error: String?, hint: String?,
    isSpeaking: Boolean, onSpeak: () -> Unit, onMic: () -> Unit, content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            VoiceButtons(title, isSpeaking, onSpeak, onMic)
        }
        if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (error != null) Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        content()
    }
}

/** A big button that opens a full list of the 36 states/UTs (easier than a tiny dropdown). */
@Composable
private fun StatePicker(selected: String?, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    // Resolved outside the dialog window so the Hindi labels are used.
    val dialogTitle = stringResource(R.string.state_choose)
    val cancelLabel = stringResource(R.string.cancel)
    // Sorted by the label the user sees (app language); the stored value stays the English name.
    val locale = LocalConfiguration.current.locales[0]
    val stateNames = FormOptions.STATES.map { s -> s to (stateLabelRes(s)?.let { stringResource(it) } ?: s) }
        .let { list -> val c = Collator.getInstance(locale); list.sortedWith { a, b -> c.compare(a.second, b.second) } }
    OutlinedButton(
        onClick = { open = true },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    ) {
        val label = selected?.let { s -> stateLabelRes(s)?.let { stringResource(it) } ?: s }
        Text(label ?: stringResource(R.string.state_choose), style = MaterialTheme.typography.bodyLarge)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(dialogTitle) },
            text = {
                LazyColumn {
                    items(stateNames) { (state, label) ->
                        Text(
                            label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (state == selected) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable { onSelect(state); open = false }
                                .padding(vertical = 14.dp)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text(cancelLabel) } }
        )
    }
}
