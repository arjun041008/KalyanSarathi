# KalyanSarathi Android app: a guided tour

> `docs/...` and `tools/...` are the owner's data tools and design notes, kept outside this repository. Run `./gradlew` from the folder above.

KalyanSarathi helps someone in India find central and state government schemes they may be able to apply for, in
English or Hindi, with read-aloud and spoken answers. This page explains how the app is built, where each piece lives
and how to change it. Kotlin paths below are relative to `app/src/main/java/com/example/kalyansarathi/` unless they
start with `res/`, `assets/` or `test/`.

Mental model: **rules decide, AI chooses and writes, code checks.**

- Eligibility is decided by plain Kotlin rules over a hand-curated corpus (`assets/schemes.json`). The model never decides it.
- One model call picks the 8 to 10 schemes that fit best (only among schemes the rules already allowed) and writes
  short advice for each, using the scheme entries as its only facts.
- Code checks that advice before it is shown. Steps, documents, links, phone numbers and the source line on every card
  always come from the corpus, never from model text.

## 1. Architecture

```
 +------------------------------ UI (Compose, ui/) ---------------------------------+
 | HomeScreen  FormScreen  ResultsScreen(+ConditionsContent, SchemeCard)  FollowUp  |
 | HistoryScreen  PrivacyPolicyScreen            KalyanSarathiApp = navigation      |
 +-----------+----------------------+-----------------------------+-----------------+
             |                      |                             |
     FormViewModel          SchemeFlowViewModel             HistoryViewModel
     (FormState)            (FlowState machine)                   |
             |                      |                             |
             |      KalyanRag facade (rag/Contract.kt)      KalyanSarathiRepository
             |      DefaultKalyanRag wires:                       |
             |        RuleFilter  Ranker  SchemeSelector     Room DB (data/)
             |        AdviceValidator  SchemeAssistant       profiles, sessions,
             |        LinkSanitizer  CorpusLoader            chat messages
             |                      |
             |              AiClient (network/)  ---> Anthropic Messages API
             |                      |
             +---------> assets/schemes.json + questions.json (read-only corpus, built by tools/)
```

Screens never call the network: they read `StateFlow`s from the ViewModels, and `SchemeFlowViewModel` talks only to
the `KalyanRag` interface. That interface is the seam that unit tests fake.

## 2. Data flow, from form to chat

```
 FormScreen --FormViewModel.submit()--> UserProfile                     viewmodel/FormViewModel.kt
      |
      v  profile.toApplicant(conditionAnswers)                          data/SessionCodec.kt
 SchemeFlowViewModel.startSearch
      |  rag.pendingConditions(): yes / no / not-sure questions that   rag/RuleFilter.kt
      |  could still change the result; recomputed after every answer  ui/screens/ConditionsContent.kt
      v
 RuleFilter.filter   strict: every stated rule must pass; a needed     rag/RuleFilter.kt
      |              condition answered No or "not sure" excludes
      v
 Ranker.initialOrder personal rules first, then other rules, keywords  rag/Ranker.kt
      |
      v  (more than 10 matches and online; otherwise Ranker.fallback)
 SchemeSelector      ONE Claude call on the top 20: picks 8-10 and     rag/SchemeSelector.kt
      |              writes fit + advice + key documents per card.
      |              30 s; one 20 s retry with 12 candidates.
      v
 AdviceValidator     per card: ids, links, numbers, documents,         rag/AdviceValidator.kt
      |              eligibility claims, language, length. A failing
      |              card keeps its stored text; the others keep advice.
      v
 FlowState.Results --> ResultsScreen --> SchemeCard list               ui/screens/ResultsScreen.kt
      |                (saved to history with the advice, Room)        ui/components/SchemeCard.kt
      |-- language toggle: the SAME cards; only the advice is translated (SchemeSelector.translate)
      |-- Listen: TextToSpeechManager reads the advice, key documents and steps
      |-- "How to apply": card expands, application steps first
      '-- "Ask a question" --> FollowUpScreen --> SchemeAssistant      rag/SchemeAssistant.kt
               grounded in: profile + answers, the cards shown, and the rule-filter matches
               most relevant to the question; ungrounded replies are refused.
               It may also use web search for what those do not cover; that part stays
               a separate field and is shown as one more paragraph, with its sources under it.
```

When the AI step does not run (offline, 10 or fewer matches, a failure, or unusable output), `Ranker.fallback` shows
up to 10 matches with at least one personal rule, with stored text, and the results screen says they were matched by
rules only.

## 3. Reading order

1. `ui/KalyanSarathiApp.kt`: the privacy gate, the ViewModels and the back stack.
2. `viewmodel/FormViewModel.kt`, then `data/UserProfile.kt` and `data/SessionCodec.kt` (`toApplicant`).
3. `rag/Contract.kt`: every model and the `KalyanRag` interface.
4. `rag/RuleFilter.kt`, then `rag/Ranker.kt`.
5. `viewmodel/FlowState.kt` and `viewmodel/SchemeFlowViewModel.kt`: the state machine after the form.
6. `rag/SchemeSelector.kt`, `rag/AdviceValidator.kt`, `rag/SchemeAssistant.kt`: prompts and checks on model text.
7. `ui/components/SchemeCard.kt`: how one scheme is drawn.

## 4. File map

Every Kotlin file starts with a one-line comment saying its role; this is the overview.

**Root.** `MainActivity.kt` hosts the Compose root. `KalyanSarathiApplication.kt` creates the database, repository and
`KalyanRag` once.

**data/** (Room, no UI). `UserProfile.kt` (form answers and option enums), `ChatMessage.kt` (`ChatMessage`,
`ChatSession` entities), `Dao.kt`, `KalyanSarathiDatabase.kt` (version 4), `Migrations.kt` (v1 to v4; read before
changing a column), `SessionCodec.kt` (`toApplicant`, small encoded columns, saved advice JSON, id aliases).

**rag/** (retrieval and AI; pure Kotlin except the model calls).
- `Contract.kt`: models and the `KalyanRag` facade. `DefaultKalyanRag.kt`: the implementation that wires the rest.
- `CorpusLoader.kt`: parses `schemes.json` (schemes) and `questions.json` (follow-up questions), and adds the Hindi texts of `schemes_hi.json`.
- `RuleFilter.kt`: strict rules (state, age, income, gender, category, school class, any-of, yes/no conditions) and pending questions.
- `Ranker.kt`: deterministic order, `fallback`, re-ranking for a chat question.
- `SchemeSelector.kt`: the selection + advice call, its prompt, retry, translation and in-memory cache.
- `AdviceValidator.kt`: parses and checks the selector reply.
- `SchemeAssistant.kt`: grounded chat answers and "explain"; `LinkSanitizer.kt`: removes invented links.
- `ReplyLanguage.kt`: the one place that sets the reply language (also from the question, see `forQuestion`) and money/duration wording rules.

**network/**. `AiClient.kt`: `AiClient`, its HTTP implementation `AnthropicHttpClient`, `ErrorReason`, and the model name.
`NetworkModule.kt`: OkHttp clients and the shared client (key from `BuildConfig`).

**repository/**. `KalyanSarathiRepository.kt`: thin wrapper over the DAOs.

**viewmodel/** (JVM-testable logic).
- `FormViewModel.kt` (`FormState`, `parseAge`), `FormOptions.kt` (options and order), `Progress.kt`, `SpeechMatch.kt` (spoken word to answer).
- `SchemeFlowViewModel.kt` (search, questions, results, language switch, chat, history reopen, web) and `FlowState.kt` (its UI state types).
- `ConditionFlow.kt` (adaptive question helpers), `CardLines.kt` (display clean-up of stored text), `HistoryViewModel.kt`.

**ui/**.
- `KalyanSarathiApp.kt` (navigation), `Labels.kt` (enum and error to string resource), `LocalizedContext.kt` (in-app language).
- `screens/`: `HomeScreen`, `FormScreen`, `ResultsScreen` (named `SearchScreen` inside), `ConditionsContent`, `FollowUpScreen`, `HistoryScreen`, `PrivacyPolicyScreen`.
- `components/`: `SchemeCard`, `MessageBubble` (with the small source links), `Common` (top bar, footer note, loading/error boxes), `OptionGroup`, `Markdown`, `SpeechControls`, `ReadAloudButton`, `VoiceButtons`, `SpeechInput`.
- `theme/`: colours, theme, typography.

**utils/**. `TextToSpeechManager.kt` + `TtsOutcome.kt` (read-aloud), `SpeechText.kt` + `SchemeSpeech.kt` (what is
spoken), `SpeechInput.kt` (speech-dialog intent), `OpenLink.kt` (https and dialer), `PhoneLink.kt`, `NetworkStatus.kt`.

**Resources and assets.** `res/values/strings.xml` and `res/values-hi/strings.xml` hold all user-facing text (same keys
in both). `assets/schemes.json` (schemes) and `assets/questions.json` (follow-up questions) are the corpus, generated by `tools/` (do not hand-edit).

**Tests.** `app/src/test/java/...` mirrors the packages (data, rag, ui, utils, viewmodel). `rag/Fixtures.kt` builds
fictitious schemes; `test/resources/schemes_fixture.json` is a fake corpus. `StrictRulesCorpusTest` and
`RealCorpusPersonaTest` run the real corpus. `data/MigrationTest.kt` opens an old database
through every Room migration, using Robolectric instead of a device.

## 5. What each screen shows

- **Home**: intro (with Listen), Start, History, privacy policy link, and one small muted footer line: not a government
  app, advice written with AI, check the official page. The footer is not read aloud.
- **Form**: eight questions on one page; each has a speaker and a microphone.
- **Conditions**: one yes / no / not-sure question at a time.
- **Results**: notes (rules-only, translating, minors), then the cards. A card shows the place tag,
  name, advice (or the stored one-line benefit), match chips, documents to keep ready, Listen, and a full-width
  **How to apply ▼** button. Tapping it (or anywhere on the card) opens, in order: how-to-apply steps with their links,
  the official application page, documents needed, important dates, helplines; then why it matches, who can apply
  (with notes), who cannot apply; then ministry, description and benefits; then the source line and "Verify on the
  official page". The open state is saved per scheme (`rememberSaveable`).
- **Follow-up chat**: messages, the input bar, and a small footer line at the end of the list, which also says that some responses may
  include information from the internet.

## 6. How to change things

- **Add a scheme or change its rules.** Edit or add `tools/curated/<group>/<id>.json` (each fact with a verbatim quote
  from the official page), then rebuild with `tools/run_all.sh` (or `python tools/assemble.py`) and run
  `tools/selfcheck.py`; see `tools/README.md` and `docs/DATA_PIPELINE.md`. The eligibility fields are described in
  `docs/ARCHITECTURE.md`. A new yes/no condition goes in `tools/common.py` (`CONDITIONS`, `CONDITION_GROUPS`,
  `CONDITION_META`). Re-run the unit tests afterwards: `StrictRulesCorpusTest` checks the shipped corpus.
- **Add a new kind of rule.** Add the field to `Eligibility` in `rag/Contract.kt` (with a default), null-fill it in
  `rag/CorpusLoader.kt` if it is a list, check it in `RuleFilter.rulesOk`, add a test in `RuleFilterTest`, and teach
  `tools/validate.py` to require its quote.
- **Add a scheme field to the card.** Model in `rag/Contract.kt` (with a default), show it in
  `ui/components/SchemeCard.kt`, and add it to `SchemeAssistant.entryJson` only if the model may use it.
- **Add a form question.** Enum + field in `data/UserProfile.kt` (a new column needs a migration in
  `data/Migrations.kt` and a version bump); `FormState`/`FormField` in `viewmodel/FormViewModel.kt` (reducer,
  `errors()`, `toProfile`, `fromProfile`, `FORM_FIELD_COUNT`); options in `FormOptions.kt`; labels in `ui/Labels.kt`
  and both strings files; the widget in `FormScreen.kt`; keywords in `SpeechMatch.kt`; and if a rule uses it,
  `Applicant`, `toApplicant()` and `RuleFilter`.
- **Change the model.** `AI_MODEL` in `network/AiClient.kt`, used for every call. Effort (`low`), token limits, the web
  search version and the number of searches are in the same file.
- **Change counts and timeouts.**
  - Selector: `SELECTOR_CANDIDATES` (20), `SELECT_MIN`/`SELECT_MAX` (8/10), `SELECTOR_TIMEOUT_MS` (30 s), one retry
    with `RETRY_CANDIDATES` (12) and `RETRY_TIMEOUT_MS` (20 s), `TRANSLATE_TIMEOUT_MS` (30 s), all at the top of
    `rag/SchemeSelector.kt`. The selector's OkHttp client uses the same 30 s (`network/NetworkModule.kt`).
  - Chat and explain: `ASSIST_TIMEOUT_MS` (25 s) plus one `ASSIST_RETRY_TIMEOUT_MS` (20 s) in `rag/SchemeAssistant.kt`;
    the ViewModel's hard limit `CHAT_TIMEOUT_MS` (50 s) and the "still working" hint `CHAT_SLOW_HINT_MS` (15 s) in
    `viewmodel/SchemeFlowViewModel.kt`. Other HTTP calls: 15 s connect, 45 s read, 60 s total in `NetworkModule.kt`.
- **Change advice wording or checks.** Prompt: `SchemeSelector.systemPrompt` and `adviceRules`; checks:
  `AdviceValidator.check`.
- **Add a string.** Same key in `res/values/strings.xml` and `res/values-hi/strings.xml`; `FormStringsParityTest`
  fails if one is missing or a placeholder differs.
- **Change income bands.** `IncomeRange` in `data/UserProfile.kt` (annual rupees = monthly x 12), `ui/Labels.kt`, both
  strings files, `SpeechMatch.kt`. Profiles store the enum name, so renaming a value needs a migration.

## 7. Build, test, run

- API key: put `ANTHROPIC_API_KEY=...` in a gitignored `.env` in the project folder (copy `.env.example`); `anthropicApiKey=...`
  in `local.properties` also works. `app/build.gradle.kts` bakes it into `BuildConfig`. Without a key the app builds,
  AI features report "not set up", and results fall back to rules only.
- Commands:
  - Build: `./gradlew :app:assembleDebug`
  - Unit tests: `./gradlew :app:testDebugUnitTest` (reports in `app/build/reports/tests`)
  - Lint: `./gradlew :app:lintDebug`
- Install on an emulator: `adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk`.
- Live model checks (opt-in, use the real key, never print it): `rag/LiveAdviceEvalTest.kt` runs when
  `app/build/live-eval/run` exists; `rag/LiveChatProbeTest.kt` when `app/build/live-eval/chat-run` exists.
- Manual check list: `docs/SMOKE_CHECKLIST.md`.

## 8. Known limits

- Eligibility is only as good as the corpus rules. The filter is deliberately over-strict (owner decision): it may
  hide a scheme someone qualifies for (a skipped question, a stricter proxy rule) but should not show one they do not.
  Criteria the app cannot check (`unclear_rules`) are shown on the card and need a personal match.
- Income bands are monthly x 12 against annual caps; a cap inside the band keeps the scheme.
- Chat retrieval is keyword-only.
- Selection, advice, chat and explain need internet and a working key. Offline gives `Ranker.fallback` with stored text.
- Hindi card text comes from `schemes_hi.json` (English text -> Hindi, an AI translation not yet reviewed by a person). When an English text
  changes, add its Hindi there; until then that line shows in English and `HindiTextTest` fails.
- The advice checks cover links, numbers, a short list of common documents and offices, eligibility promises, language
  and length. They cannot prove every sentence is faithful, so the card still shows the stored facts and the official link.
- Web answers are unverified and may name schemes outside the corpus.
- The Claude calls have not been tried with a real key yet: speed against the time limits, advice quality in Hindi and
  whether web answers carry citations are unmeasured.
- A re-run of a saved search that falls back to rules (offline, busy) shows the saved AI cards instead and keeps them
  in history.
- `SchemeFlowViewModel` itself has no unit tests (no coroutine test dependency); its helpers are tested.
