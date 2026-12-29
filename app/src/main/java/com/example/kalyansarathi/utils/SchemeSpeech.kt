/** Builds the full text read aloud for one scheme card. */
package com.example.kalyansarathi.utils

import com.example.kalyansarathi.data.Language
import com.example.kalyansarathi.rag.Scheme
import com.example.kalyansarathi.viewmodel.userFacingLine

/** Section headings and small words for the spoken scheme text, in the language the voice will speak. */
data class SpeechLabels(
    val phrases: SpeechPhrases,
    val benefit: String,
    val whoQualifies: String,
    val whoCannotApply: String,
    val documents: String,
    val howToApply: String,
    val deadlines: String,
    val helplines: String,
    val kind: (String?) -> String?,
    val frequency: (String?) -> String?
)

/**
 * The full advice for one scheme as text to read aloud: name, description, benefits (amount, kind, frequency), who
 * qualifies (the lines that matched the user, then the eligibility criteria), who cannot apply, documents, how to apply
 * (a step with a link says "link on screen" once, the address itself is never read), deadlines and helplines (numbers
 * digit by digit). [qualifyLines] are the localised "why it matches you" lines. Pure, so it is unit-tested.
 *
 * When the card has model-written [advice] (already checked), that is read instead of the description, benefits and
 * rules: name, [fit], advice, then the key documents and the apply steps, both from the stored scheme.
 * The texts of [scheme] must be in [language] (see Scheme.inLanguage).
 */
fun schemeSpeech(
    scheme: Scheme, qualifyLines: List<String>, language: Language, labels: SpeechLabels,
    fit: String? = null, advice: String? = null, keyDocuments: List<Int> = emptyList()
): String {
    val p = labels.phrases
    fun fact(text: String): String {
        val noUrl = SpeechText.withoutUrls(text)
        return SpeechText.speakable(noUrl, language, p)
    }
    val out = mutableListOf<String>()
    fun section(heading: String, lines: List<String>) {
        val body = lines.map(::sentence).filter { it.isNotEmpty() }
        if (body.isNotEmpty()) { out.add(sentence(heading)); out.addAll(body) }
    }

    fun applySteps() { applyStepsSpeech(scheme, language, labels).takeIf { it.isNotEmpty() }?.let(out::add) }

    val title = if (language == Language.HINDI) scheme.name_hi ?: scheme.name else scheme.name
    out.add(sentence(fact(title)))
    if (advice != null) {
        fit?.let { out.add(sentence(fact(it))) }
        out.add(sentence(fact(advice)))
        section(labels.documents, keyDocuments.mapNotNull { scheme.documents.getOrNull(it - 1)?.text?.let(::fact) })
        applySteps()
        return out.joinToString(" ")
    }
    (scheme.description?.text ?: scheme.summary?.text)?.let { out.add(sentence(fact(it))) }

    section(labels.benefit, scheme.benefits.map { b ->
        val parts = mutableListOf(fact(b.text))
        val details = listOfNotNull(
            b.amount_inr?.let { amountWords(it, language, p.rupees) },
            labels.kind(b.kind),
            labels.frequency(b.frequency)
        )
        if (details.isNotEmpty()) parts.add(details.joinToString(", "))
        parts.filter { it.isNotBlank() }.joinToString(". ")
    })
    section(labels.whoQualifies, qualifyLines.map(::fact) + scheme.eligibility_text.mapNotNull { userFacingLine(it.text)?.let(::fact) } +
        (scheme.eligibility.unclear_rules + scheme.eligibility.notes).mapNotNull { userFacingLine(it.text)?.let(::fact) })
    section(labels.whoCannotApply, scheme.exclusions.mapNotNull { userFacingLine(it.text)?.let(::fact) })
    section(labels.documents, scheme.documents.map { fact(it.text) })
    applySteps()
    section(labels.deadlines, scheme.deadlines.map { fact(it.text) })
    section(labels.helplines, scheme.helplines.map { h ->
        val tel = telUri(h.number)
        val number = when {
            tel != null -> tel.removePrefix("tel:").filter { it.isDigit() }.toList().joinToString(" ")
            h.number != null -> fact(h.number)
            else -> ""
        }
        listOf(fact(h.label), number).filter { it.isNotBlank() }.joinToString(". ") +
            if (h.url != null && number.isEmpty()) ". ${p.linkOnScreen}" else ""
    })
    return out.joinToString(" ")
}

/**
 * Only the "How to apply" part, for the Listen button inside the expanded card: the heading, then each step
 * ("1. ... link on screen" when the step has a link) and "link on screen" once for the official page. Empty when the
 * scheme has no steps. [scheme] and [labels] must be in [language].
 */
fun applyStepsSpeech(scheme: Scheme, language: Language, labels: SpeechLabels): String {
    val p = labels.phrases
    val steps = scheme.apply_steps.mapIndexed { i, step ->
        val linked = step.url != null || SpeechText.hasUrl(step.text)
        val text = SpeechText.speakable(SpeechText.withoutUrls(step.text), language, p)
        "${i + 1}. " + text.trimEnd('.', ' ') + if (linked) ". ${p.linkOnScreen}" else ""
    } + if (scheme.apply_url != null) listOf(p.linkOnScreen) else emptyList()
    val body = steps.map(::sentence).filter { it.isNotEmpty() }
    if (body.isEmpty()) return ""
    return (listOf(sentence(labels.howToApply)) + body).joinToString(" ")
}

/** "3,00,000" is read as "3 lakh" / "10 crore", smaller amounts as plain digits. Hindi puts the unit after. */
fun amountWords(amount: Long, language: Language, rupees: String): String {
    val (value, unit) = when {
        amount >= 10_000_000 && amount % 100_000 == 0L -> trim(amount / 10_000_000.0) to if (language == Language.HINDI) "करोड़" else "crore"
        amount >= 100_000 && amount % 1_000 == 0L -> trim(amount / 100_000.0) to if (language == Language.HINDI) "लाख" else "lakh"
        else -> amount.toString() to ""
    }
    val number = if (unit.isEmpty()) value else "$value $unit"
    return if (language == Language.HINDI) "$number $rupees" else "$rupees $number"
}

/** [s] as one spoken sentence: trailing commas/colons dropped, a full stop added if it has no end mark. */
private fun sentence(s: String): String {
    val t = s.trim().trimEnd(',', ';', ':')
    return if (t.isEmpty()) "" else if (t.last() in ".!?।") t else "$t."
}

private fun trim(d: Double): String = if (d == Math.floor(d)) d.toLong().toString() else d.toString()
