/** Read-aloud engine wrapper: one item at a time, pause/resume, missing-voice handling, engine restarts. */
package com.example.kalyansarathi.utils

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.kalyansarathi.data.Language
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What happened when the user tapped a speaker button. The UI shows a short message for VOICE_FALLBACK, FAILED and
 * ENGINE_ERROR; VOICE_MISSING (no Hindi voice) raises [TextToSpeechManager.voiceMissing] for the install dialog.
 */
enum class SpeakResult { STARTED, STOPPED, PAUSED, RESUMED, VOICE_FALLBACK, VOICE_MISSING, FAILED, ENGINE_ERROR }

/** Where one thing being read is: not at all, speaking, or paused (it can be resumed). */
enum class SpeechStatus { IDLE, SPEAKING, PAUSED }

/**
 * Read-aloud helper. One thing speaks at a time (starting another stops the first); [speakingId] tells the UI which
 * question/card/message is active (also while paused) and [paused] whether it is paused. Text is made speakable (see
 * [SpeechText]) and queued as sentence chunks in order. Pause = stop the engine and remember the chunk that was being
 * read; Resume queues the chunks again from that chunk (so a few seconds of speech repeat, nothing is skipped).
 * A missing English voice falls back to the phone's default voice; a missing Hindi voice raises [voiceMissing].
 * If the engine process died the engine is re-created (see [recreateEngine]).
 */
class TextToSpeechManager(context: Context) {

    private val appContext = context.applicationContext
    private var ready = false
    private var tts: TextToSpeech = createEngine()

    private val _speakingId = MutableStateFlow<String?>(null)
    val speakingId: StateFlow<String?> = _speakingId.asStateFlow()

    private val _paused = MutableStateFlow(false)
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    private val _voiceMissing = MutableStateFlow(false)
    /** True when the Hindi voice is not installed: the app shows a dialog that opens the voice-data settings. */
    val voiceMissing: StateFlow<Boolean> = _voiceMissing.asStateFlow()
    fun dismissVoiceMissing() { _voiceMissing.value = false }

    /** Words spoken inside text ("link on screen", "rupees") in the voice's language; set once by the app. */
    var phrases: (Language) -> SpeechPhrases = { SpeechPhrases("link on screen", "rupees") }

    private class Session(val id: String, val chunks: List<String>, val language: Language)

    private var session: Session? = null
    private var token = 0
    @Volatile private var currentIndex = 0

    /** A tap that arrived while the engine was being re-created; replayed once when it is ready. */
    private var pending: Triple<String, String, Language>? = null

    private fun createEngine(): TextToSpeech {
        ready = false
        lateinit var engine: TextToSpeech
        engine = TextToSpeech(appContext) { status ->
            // Ignore callbacks from an engine that has already been replaced.
            if (engine !== tts) return@TextToSpeech
            ready = status == TextToSpeech.SUCCESS
            val wanted = pending
            pending = null
            if (ready && wanted != null) start(wanted.first, wanted.second, wanted.third)
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                parse(utteranceId)?.let { currentIndex = it }
            }

            override fun onDone(utteranceId: String?) {
                val s = session ?: return
                val index = parse(utteranceId) ?: return
                if (index == s.chunks.size - 1) finish()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (parse(utteranceId) != null) finish()
            }
        })
        return engine
    }

    /** Index of the chunk in an utterance id of the current run ("token#index"), or null for a stale run. */
    private fun parse(utteranceId: String?): Int? {
        val parts = utteranceId?.split("#") ?: return null
        if (parts.size != 2 || parts[0] != token.toString()) return null
        return parts[1].toIntOrNull()
    }

    private fun finish() {
        session = null
        _speakingId.value = null
        _paused.value = false
    }

    /** The engine process died or never bound: drop it and start a new one (the next tap uses it). */
    private fun recreateEngine(retry: Triple<String, String, Language>?) {
        runCatching { tts.shutdown() }
        finish()
        pending = retry
        tts = createEngine()
    }

    private fun engineAlive(): Boolean = runCatching { !tts.voices.isNullOrEmpty() }.getOrDefault(false)

    /** Status of the item with this [id]. */
    fun statusOf(id: String, speakingId: String?, paused: Boolean): SpeechStatus = when {
        speakingId != id -> SpeechStatus.IDLE
        paused -> SpeechStatus.PAUSED
        else -> SpeechStatus.SPEAKING
    }

    /** Starts reading [text] in [language], or stops if [id] is already being read (used by the small speakers). */
    fun toggle(id: String, text: String, language: Language): SpeakResult {
        if (_speakingId.value == id) {
            stop()
            return SpeakResult.STOPPED
        }
        return start(id, text, language)
    }

    /** Card / bubble control: start, or pause while speaking, or resume while paused. */
    fun playOrPause(id: String, text: String, language: Language): SpeakResult = when {
        _speakingId.value == id && !_paused.value -> pause()
        _speakingId.value == id -> resume()
        else -> start(id, text, language)
    }

    private fun start(id: String, text: String, language: Language): SpeakResult {
        val chunks = SpeechText.split(SpeechText.speakable(text, language, phrases(language)))
        if (chunks.isEmpty()) return SpeakResult.FAILED
        if (!ready) {
            // Still starting, or never bound: make sure a fresh engine exists and replay this tap when it is up.
            if (pending == null) recreateEngine(Triple(id, text, language)) else pending = Triple(id, text, language)
            return SpeakResult.ENGINE_ERROR
        }
        session = Session(id, chunks, language)
        return speakFrom(0)
    }

    private fun speakFrom(index: Int): SpeakResult {
        val s = session ?: return SpeakResult.FAILED
        val locale = if (s.language == Language.HINDI) Locale("hi", "IN") else Locale.ENGLISH
        var result = SpeakResult.STARTED
        when (classifyLanguageResult(tts.setLanguage(locale), engineAlive())) {
            LanguageOutcome.OK -> {}
            LanguageOutcome.ENGINE_ERROR -> {
                val retry = Triple(s.id, s.chunks.joinToString(" "), s.language)
                recreateEngine(retry)
                return SpeakResult.ENGINE_ERROR
            }
            LanguageOutcome.VOICE_MISSING -> {
                if (s.language == Language.HINDI) {
                    // Hindi text read by an English voice is unintelligible: ask the user to install the voice.
                    finish()
                    _voiceMissing.value = true
                    return SpeakResult.VOICE_MISSING
                }
                tts.setLanguage(Locale.getDefault())
                result = SpeakResult.VOICE_FALLBACK
            }
        }

        token++
        currentIndex = index
        _speakingId.value = s.id
        _paused.value = false
        for (i in index until s.chunks.size) {
            val mode = if (i == index) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            if (tts.speak(s.chunks[i], mode, null, "$token#$i") != TextToSpeech.SUCCESS) {
                val retry = Triple(s.id, s.chunks.joinToString(" "), s.language)
                recreateEngine(retry)
                return SpeakResult.ENGINE_ERROR
            }
        }
        return result
    }

    /** Stops the engine and remembers the chunk being read; [resume] continues from it. */
    fun pause(): SpeakResult {
        if (session == null || _speakingId.value == null) return SpeakResult.STOPPED
        runCatching { tts.stop() }
        token++   // late callbacks from the stopped run are ignored
        _paused.value = true
        return SpeakResult.PAUSED
    }

    /** Continues a paused item from the chunk it stopped in. */
    fun resume(): SpeakResult {
        if (session == null || !_paused.value) return SpeakResult.STOPPED
        val r = speakFrom(currentIndex)
        return if (r == SpeakResult.STARTED) SpeakResult.RESUMED else r
    }

    /** Stops reading and forgets the paused position. */
    fun stop() {
        runCatching { tts.stop() }
        token++
        finish()
    }

    /** Releases the engine (when the app UI is disposed). */
    fun shutdown() {
        runCatching { tts.stop() }
        runCatching { tts.shutdown() }
    }
}
