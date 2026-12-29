/** Root composable: privacy-policy gate, ViewModel creation, saved language, and a small back-stack navigator. */
package com.example.kalyansarathi.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.speech.tts.TextToSpeech
import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.kalyansarathi.KalyanSarathiApplication
import com.example.kalyansarathi.R
import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.ui.screens.FollowUpScreen
import com.example.kalyansarathi.ui.screens.FormScreen
import com.example.kalyansarathi.ui.screens.HistoryScreen
import com.example.kalyansarathi.ui.screens.HomeScreen
import com.example.kalyansarathi.ui.screens.PrivacyPolicyScreen
import com.example.kalyansarathi.ui.screens.SearchScreen
import com.example.kalyansarathi.utils.TextToSpeechManager
import com.example.kalyansarathi.utils.isNetworkAvailable
import com.example.kalyansarathi.viewmodel.FormViewModel
import com.example.kalyansarathi.viewmodel.HistoryViewModel
import com.example.kalyansarathi.viewmodel.SchemeFlowViewModel

/** Destinations. Search covers loading, conditional questions, result cards and errors (see SchemeFlowViewModel). */
enum class Screen { Home, Form, Search, FollowUp, History, Privacy }

private const val PREFS = "kalyan_prefs"
private const val KEY_POLICY_ACCEPTED = "privacy_accepted"
private const val KEY_LANGUAGE = "language"

/** Navigation host: a small back stack, the three ViewModels and the localised context. No business logic. */
@Composable
fun KalyanSarathiApp(onExit: () -> Unit) {
    val activityContext = LocalContext.current
    val app = activityContext.applicationContext as KalyanSarathiApplication

    val flowViewModel: SchemeFlowViewModel = viewModel(factory = viewModelFactory {
        initializer { SchemeFlowViewModel(app.repository, app.rag) { isNetworkAvailable(app) } }
    })
    val formViewModel: FormViewModel = viewModel()
    val historyViewModel: HistoryViewModel = viewModel(factory = viewModelFactory {
        initializer { HistoryViewModel(app.repository) }
    })

    // The chosen language is remembered across launches (kept in preferences, not in the history database).
    val prefs = remember { activityContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    remember {
        flowViewModel.setLanguage(if (prefs.getString(KEY_LANGUAGE, null) == "hi") Language.HINDI else Language.ENGLISH)
    }
    val language by flowViewModel.language.collectAsState()
    LaunchedEffect(language) {
        prefs.edit().putString(KEY_LANGUAGE, if (language == Language.HINDI) "hi" else "en").apply()
    }
    // Keyed on the activity configuration too: font size / dark mode changes arrive without recreating the activity.
    val baseConfiguration = LocalConfiguration.current
    val localized = remember(language, baseConfiguration) { activityContext.withLanguage(language) }

    CompositionLocalProvider(
        LocalContext provides localized,
        LocalConfiguration provides localized.resources.configuration
    ) {
        var policyAccepted by remember { mutableStateOf(prefs.getBoolean(KEY_POLICY_ACCEPTED, false)) }

        // Created before the first-launch policy screen too, so the policy can be read aloud.
        val tts = remember { TextToSpeechManager(app) }
        // Spoken words inside text ("link on screen", "rupees") come from resources in the voice's language.
        tts.phrases = { lang -> activityContext.withLanguage(lang).speechPhrases() }
        VoiceMissingDialog(tts)
        DisposableEffect(Unit) { onDispose { tts.shutdown() } }

        LaunchedEffect(language) { tts.stop() }
        // Also stop when the app goes to the background.
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) tts.stop()
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        if (!policyAccepted) {
            PrivacyPolicyScreen(
                language = language,
                tts = tts,
                onToggleLanguage = flowViewModel::toggleLanguage,
                requireAccept = true,
                onAccept = {
                    prefs.edit().putBoolean(KEY_POLICY_ACCEPTED, true).apply()
                    tts.stop()
                    policyAccepted = true
                },
                onDecline = onExit
            )
            return@CompositionLocalProvider
        }

        // Rotation, resizing and folding are handled in place (manifest configChanges), so the stack, the ViewModels and
        // the speech engine survive them without being saved.
        val stack = remember { mutableStateListOf(Screen.Home) }
        val current = stack.last()
        // Keeps each screen's saveable UI state (results scroll position, expanded cards, chat draft) while the screen
        // is in the back stack but not shown, e.g. results while the chat is open. Dropped once the screen leaves the stack.
        val screenStates = rememberSaveableStateHolder()
        // Never keep reading after leaving a screen.
        LaunchedEffect(current) { tts.stop() }

        /** Forgets the saved UI state of screens that are no longer anywhere in the stack (call after removing). */
        fun forgetRemoved(before: List<Screen>) {
            before.filter { it !in stack }.toSet().forEach { screenStates.removeState(it.name) }
        }
        fun push(screen: Screen) { stack.add(screen) }
        fun pop() {
            if (stack.size <= 1) return
            val before = stack.toList()
            stack.removeAt(stack.lastIndex)
            forgetRemoved(before)
        }
        BackHandler(enabled = stack.size > 1) { pop() }

        screenStates.SaveableStateProvider(current.name) { when (current) {
            Screen.Home -> HomeScreen(
                language = language,
                tts = tts,
                onToggleLanguage = flowViewModel::toggleLanguage,
                onStart = {
                    formViewModel.reset()
                    flowViewModel.reset()
                    push(Screen.Form)
                },
                onHistory = { push(Screen.History) },
                onPrivacy = { push(Screen.Privacy) }
            )

            Screen.Form -> FormScreen(
                viewModel = formViewModel,
                tts = tts,
                language = language,
                onToggleLanguage = flowViewModel::toggleLanguage,
                onBack = ::pop,
                onSubmit = { profile ->
                    flowViewModel.startSearch(profile)
                    val before = stack.toList()
                    stack.removeAll { it == Screen.Search || it == Screen.FollowUp }
                    forgetRemoved(before)
                    push(Screen.Search)
                }
            )

            Screen.Search -> SearchScreen(
                viewModel = flowViewModel,
                tts = tts,
                onBack = ::pop,
                onEditAnswers = {
                    flowViewModel.profile.value?.let(formViewModel::load)
                    // Go back to the existing form entry if there is one, else open it on top (history path).
                    val formIndex = stack.indexOf(Screen.Form)
                    if (formIndex >= 0) {
                        val before = stack.toList()
                        while (stack.size > formIndex + 1) stack.removeAt(stack.lastIndex)
                        forgetRemoved(before)
                    } else push(Screen.Form)
                },
                onAsk = { push(Screen.FollowUp) }
            )

            Screen.FollowUp -> FollowUpScreen(flowViewModel, tts, onBack = ::pop)

            Screen.History -> {
                val historyProfiles by historyViewModel.profiles.collectAsState()
                HistoryScreen(
                    viewModel = historyViewModel,
                    profiles = historyProfiles,
                    language = language,
                    onToggleLanguage = flowViewModel::toggleLanguage,
                    onBack = ::pop,
                    onOpen = { session ->
                        flowViewModel.openSession(session.id)
                        push(Screen.Search)
                    }
                )
            }

            Screen.Privacy -> PrivacyPolicyScreen(
                language = language,
                tts = tts,
                onToggleLanguage = flowViewModel::toggleLanguage,
                requireAccept = false,
                onAccept = ::pop,
                onDecline = ::pop
            )
        } }
    }
}

/** Shown when the Hindi voice is not installed: explains where to install it and opens the settings. */
@Composable
private fun VoiceMissingDialog(tts: TextToSpeechManager) {
    val missing by tts.voiceMissing.collectAsState()
    if (!missing) return
    val context = LocalContext.current
    // Resolved outside the dialog window so the in-app language is used.
    val title = stringResource(R.string.voice_missing_title)
    val body = stringResource(R.string.voice_missing_body)
    val open = stringResource(R.string.voice_missing_open)
    val close = stringResource(R.string.close)
    AlertDialog(
        onDismissRequest = tts::dismissVoiceMissing,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = {
                tts.dismissVoiceMissing()
                openVoiceSettings(context)
            }) { Text(open) }
        },
        dismissButton = { TextButton(onClick = tts::dismissVoiceMissing) { Text(close) } }
    )
}

/** Tries the voice-data installer, then the text-to-speech settings, then general settings; never throws. */
private fun openVoiceSettings(context: Context) {
    val intents = listOf(
        Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA),
        Intent("com.android.settings.TTS_SETTINGS"),
        Intent(Settings.ACTION_SETTINGS)
    )
    for (intent in intents) {
        val started = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
        if (started) return
    }
}
