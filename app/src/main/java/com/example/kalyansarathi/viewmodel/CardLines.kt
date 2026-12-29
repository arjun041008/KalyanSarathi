/** Display clean-up of stored scheme text: dedupe lines and benefits, hide developer notes, ₹ sign, lead benefit. */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.rag.AdviceValidator
import com.example.kalyansarathi.rag.Fact
import com.example.kalyansarathi.rag.Scheme

/** Lower-case letters and digits only, so "Age 18+." and "age 18" style variants compare on words. */
private fun words(s: String): Set<String> =
    s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()

private val NOTE_IN_PARENS = Regex("""\s*\([^()]*not encoded[^()]*\)""", RegexOption.IGNORE_CASE)

/**
 * Developer notes in the corpus ("... (not encoded because ...)") must never reach the user. The parenthetical note is
 * cut off and the useful rest is kept; a line that still mentions "not encoded" is dropped (returns null).
 */
fun userFacingLine(line: String): String? {
    val cleaned = NOTE_IN_PARENS.replace(line, "").trim()
    return if (cleaned.isEmpty() || cleaned.contains("not encoded", ignoreCase = true)) null else cleaned
}

/**
 * Removes repeated lines: identical after normalising, or saying nearly the same thing (80% shared words,
 * counted against the shorter line). The first occurrence stays, order is kept.
 * [shown] is the text to return for each line (its Hindi): the English is compared, so both languages show the same facts.
 */
fun dedupeLines(lines: List<String>, shown: List<String> = lines): List<String> {
    val kept = mutableListOf<String>()
    val keptWords = mutableListOf<Set<String>>()
    for ((raw, shownLine) in lines.zip(shown)) {
        val line = userFacingLine(raw) ?: continue
        val w = words(line)
        if (w.isEmpty()) continue
        val repeated = keptWords.any { k ->
            val shared = (w intersect k).size
            shared.toDouble() / minOf(w.size, k.size) >= 0.8
        }
        if (!repeated) { kept.add(userFacingLine(shownLine) ?: line);keptWords.add(w) }
    }
    return kept
}

/** One benefit as drawn: its text and the short "amount · kind · frequency" chip (either may be empty). */
data class BenefitRow(val text: String, val chip: String)

/**
 * Drops benefit rows that repeat the same text, blanks a chip that was already shown on an earlier row or that only
 * repeats the text, and drops rows with nothing left to show.
 */
fun dedupeBenefitRows(rows: List<BenefitRow>): List<BenefitRow> {
    val seenText = mutableSetOf<String>()
    val seenChips = mutableSetOf<String>()
    val out = mutableListOf<BenefitRow>()
    for (r in rows) {
        val text = r.text.trim()
        var chip = r.chip.trim()
        if (text.isNotEmpty() && !seenText.add(text.lowercase())) continue
        if (chip.isNotEmpty() && (chip.equals(text, ignoreCase = true) || !seenChips.add(chip))) chip = ""
        if (text.isEmpty() && chip.isEmpty()) continue
        out.add(BenefitRow(text, chip))
    }
    return out
}

/**
 * The scheme with every money amount in its stored text written with the ₹ sign ("Rs 6,000" -> "₹6,000"),
 * for display and read-aloud only. The corpus itself is not changed.
 */
fun Scheme.withRupeeSign(): Scheme {
    fun t(s: String) = AdviceValidator.normalizeRupees(s)
    fun f(x: Fact) = x.copy(text = t(x.text))
    return copy(
        description = description?.let(::f), summary = summary?.let(::f),
        benefits = benefits.map { it.copy(text = t(it.text)) },
        eligibility_text = eligibility_text.map(::f), exclusions = exclusions.map(::f), documents = documents.map(::f),
        apply_steps = apply_steps.map { it.copy(text = t(it.text)) }, deadlines = deadlines.map(::f),
        eligibility = eligibility.copy(
            unclear_rules = eligibility.unclear_rules.map(::f),
            notes = eligibility.notes.map(::f)
        )
    )
}

private val FEMALE_WORDS = Regex("""\b(?:female|females|girl|girls|woman|women|daughter|daughters|widow|widows|mother|mothers)\b""", RegexOption.IGNORE_CASE)
private val MALE_WORDS = Regex("""\b(?:male|males|boy|boys|man|men|son|sons)\b""", RegexOption.IGNORE_CASE)

/**
 * Which benefit line leads the card. When benefits are gender-specific ("Male students: 50% ...", "Female students: 75% ..."),
 * the first one written for [gender] (else the first line not written for the other gender); otherwise the first line.
 */
fun headlineBenefitIndex(benefits: List<String>, gender: Gender?): Int {
    if (gender == null || benefits.size < 2) return 0
    fun isFemale(s: String) = FEMALE_WORDS.containsMatchIn(s) && !MALE_WORDS.containsMatchIn(s)
    fun isMale(s: String) = MALE_WORDS.containsMatchIn(s) && !FEMALE_WORDS.containsMatchIn(s)
    val mine: (String) -> Boolean = when (gender) {
        Gender.FEMALE -> ::isFemale
        Gender.MALE -> ::isMale
        Gender.OTHER -> return 0
    }
    val other: (String) -> Boolean = if (gender == Gender.FEMALE) ::isMale else ::isFemale
    // Only switch when the first line is written for the other gender.
    if (!other(benefits[0])) return 0
    return benefits.indexOfFirst(mine).takeIf { it >= 0 } ?: benefits.indexOfFirst { !other(it) }.takeIf { it >= 0 } ?: 0
}
