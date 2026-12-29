/** Pure helpers that make text speakable (no markdown or URLs, amounts in words) and split it into chunks. */
package com.example.kalyansarathi.utils

import com.example.kalyansarathi.data.Language

/** Words the speech text needs from string resources (so they come out in the voice's language). */
data class SpeechPhrases(
    val linkOnScreen: String,
    val rupees: String,
    /** Said for "<" before a number: English puts it before the number, Hindi ("से कम") after it. */
    val lessThan: String = "less than",
    /** Said for ">" before a number, like [lessThan]. */
    val moreThan: String = "more than"
)

/**
 * Pure text helpers for read-aloud (no Android), so they are unit-testable.
 * [clean] strips markdown; [speakable] also removes URLs and says amounts in words; [split] makes the chunks that are
 * queued in order (at sentence ends, so nothing is cut off).
 */
object SpeechText {

    /** Longest chunk sent to the engine. TextToSpeech.getMaxSpeechInputLength() is 4000, so this stays safely below it. */
    const val MAX_UTTERANCE = 3500

    /** Chunk size used for queueing: small enough that pause/resume restarts close to where it stopped. */
    const val CHUNK_SIZE = 600

    private val URL = Regex("""(?i)\b(?:https?://|www\.)[^\s]*[^\s.,;:!?)\]]|\b[a-z0-9-]+(?:\.[a-z0-9-]+)*\.(?:gov|nic|org|com|edu|net)(?:\.in)?\b(?:/[^\s]*[^\s.,;:!?)\]])?|\b[a-z0-9-]+(?:\.[a-z0-9-]+)*\.in\b(?:/[^\s]*[^\s.,;:!?)\]])?""")
    private val RUPEE = Regex("""(?i)(?:₹|\bINR\b|\bRs\b\.?)\s*(\d[\d,]*(?:\.\d+)?)(\s*(?:लाख|करोड़|हज़ार))?""")
    private val COMPARED = Regex("""([<>])\s*((?:₹|\bINR\b|\bRs\b\.?)?\s*\d[\d,]*(?:\.\d+)?)""")
    private val EMOJI = Regex("[\\p{So}\\p{Sk}\\u200d\\ufe0f\\ud800-\\udfff]")

    /** Removes markdown, links (keeps the link text), bullets and emoji marks so the voice does not read symbols. */
    fun clean(text: String): String = text
        .replace(Regex("\\*\\*(.*?)\\*\\*"), "$1")
        .replace(Regex("__(.*?)__"), "$1")
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("(?m)^\\s*(?:[*•-]|#{1,6}|>)\\s+"), "")
        .replace(Regex("[*_`✓•]"), "")
        .replace(Regex("[ \\t]{2,}"), " ")
        .trim()

    /**
     * The voice for [text]: Hindi if most of its letters are Devanagari, English if most are Latin, else [fallback].
     * Web addresses are ignored (they are Latin even inside a Hindi answer). Used for chat answers, whose language
     * can differ from the app language (e.g. an English answer restored from history while the app is in Hindi).
     */
    fun languageOf(text: String, fallback: Language): Language {
        var devanagari = 0
        var latin = 0
        for (c in withoutUrls(text)) when (c) {
            in '\u0900'..'\u097F' -> devanagari++
            in 'a'..'z', in 'A'..'Z' -> latin++
        }
        return when {
            devanagari > latin -> Language.HINDI
            latin > devanagari -> Language.ENGLISH
            else -> fallback
        }
    }

    /** True if [text] contains something that looks like a web address. */
    fun hasUrl(text: String): Boolean = URL.containsMatchIn(text)

    /** Replaces every web address by nothing (the caller says "link on screen" once where it wants it). */
    fun withoutUrls(text: String): String = URL.replace(text, " ").replace(Regex("\\s{2,}"), " ").trim()

    /** "Rs 6,000" / "₹6,000" become "rupees 6000" (Hindi: "6000 रुपये", "2 लाख रुपये"); commas inside numbers are dropped. */
    fun sayAmounts(text: String, language: Language, rupees: String): String =
        RUPEE.replace(text) { m ->
            val n = m.groupValues[1].replace(",", "").trimEnd('.') + m.groupValues[2]
            if (language == Language.HINDI) "$n $rupees" else "$rupees $n"
        }.replace(Regex("(?<=\\d),(?=\\d{2,3}\\b)"), "")

    /** "<5000" / ">₹50,000" become "less than 5000" / "more than ₹50,000" (Hindi: "5000 से कम"), so the sign is not lost. */
    fun sayComparisons(text: String, language: Language, phrases: SpeechPhrases): String =
        COMPARED.replace(text) { m ->
            val word = if (m.groupValues[1] == "<") phrases.lessThan else phrases.moreThan
            val number = m.groupValues[2].trim()
            if (language == Language.HINDI) "$number $word" else "$word $number"
        }

    /**
     * Everything the voice should be given for free text (chat answers, explanations, questions): markdown, brackets
     * and emoji gone, each web address replaced by [SpeechPhrases.linkOnScreen] (the phrase is said once per run of
     * addresses), "<"/">" before a number as words, amounts in words.
     */
    fun speakable(text: String, language: Language, phrases: SpeechPhrases): String {
        var t = text
            .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")   // keep link text, drop the address
        t = URL.replace(t, "\u0001")
        t = clean(t)
        t = sayComparisons(t, language, phrases)
        t = sayAmounts(t, language, phrases.rupees)
        t = t.replace(Regex("\\u0001(?:[\\s,;]*\\u0001)*"), " ${phrases.linkOnScreen} ")
        t = EMOJI.replace(t, " ")
            .replace(Regex("[\\[\\]{}()<>]"), " ")
            .replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\s+([.,;:!?।])"), "$1")
            .trim()
        return t
    }

    /**
     * Splits at sentence ends (Latin and Devanagari danda) into pieces of at most [maxLen] characters (never above
     * [MAX_UTTERANCE]). A sentence longer than that is cut at the last space before the limit.
     */
    fun split(text: String, maxLen: Int = CHUNK_SIZE): List<String> {
        val limit = maxLen.coerceAtMost(MAX_UTTERANCE)
        val chunks = mutableListOf<String>()
        var current = ""
        for (sentence in text.split(Regex("(?<=[.!?।])\\s+")).filter { it.isNotBlank() }) {
            if (current.isNotEmpty() && current.length + sentence.length + 1 > limit) {
                chunks.add(current)
                current = ""
            }
            current = if (current.isEmpty()) sentence else "$current $sentence"
            while (current.length > limit) {   // one very long sentence
                val cut = current.lastIndexOf(' ', limit).takeIf { it > limit / 2 } ?: limit
                chunks.add(current.take(cut).trim())
                current = current.drop(cut).trim()
            }
        }
        if (current.isNotBlank()) chunks.add(current)
        return chunks
    }
}
