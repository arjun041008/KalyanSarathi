/**
 * Turns what the user SAID (text from the speech recogniser) into a form answer. Pure Kotlin, JVM-testable.
 *  - normalize(text): lower case, punctuation removed, Devanagari variants unified (nukta dropped, chandrabindu ->
 *    anusvara) so "हाँ" == "हां" and "मज़दूर" == "मजदूर"; commas inside numbers removed ("10,000" -> "10000").
 *  - pick(spoken, options): each option has keywords (English, Hindi, romanised Hindi). A keyword counts when it
 *    appears as whole word(s) in the spoken text; the longest matching keyword wins; a tie between different options
 *    gives null (the UI then asks the user to tap an answer).
 *  - yesNo(spoken): true / false / null.
 *  - spokenAge(spoken): digits (Latin or Devanagari) or English number words ("thirty five") -> 0..120 or null.
 * Matching is script-insensitive in the sense that every option carries both English and Hindi keywords.
 */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.data.Category
import com.example.kalyansarathi.data.Gender
import com.example.kalyansarathi.data.IncomeRange
import com.example.kalyansarathi.data.LivingArea
import com.example.kalyansarathi.data.Occupation
import java.text.Normalizer

object SpeechMatch {

    fun normalize(text: String): String {
        var s = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
        s = s.replace("़", "")            // nukta
            .replace("ँ", "ं")       // chandrabindu -> anusvara
        s = Normalizer.normalize(s, Normalizer.Form.NFC)
        s = s.replace(Regex("(?<=[0-9]),(?=[0-9])"), "")
        s = s.replace(Regex("[^\\p{L}\\p{M}\\p{N}\\s]"), " ")
        return s.replace(Regex("\\s+"), " ").trim()
    }

    /** Option whose keywords best match [spoken], or null if nothing matches or the best match is ambiguous. */
    fun <T> pick(spoken: String, options: List<Pair<T, List<String>>>): T? {
        val heard = " ${normalize(spoken)} "
        var bestScore = 0
        var best: T? = null
        var tie = false
        for ((option, keywords) in options) {
            val score = keywords.map(::normalize).filter { it.isNotEmpty() && heard.contains(" $it ") }
                .maxOfOrNull { it.length } ?: 0
            if (score == 0) continue
            if (score > bestScore) {
                bestScore = score; best = option; tie = false
            } else if (score == bestScore && best != option) {
                tie = true
            }
        }
        return if (tie) null else best
    }

    private val YES = listOf("yes", "yeah", "yep", "yup", "ya", "haan", "han", "हां", "बिल्कुल")
    private val NO = listOf("no", "nope", "nahi", "nahin", "na", "नहीं", "नही", "ना")

    /** Yes on its own, but only politeness next to another word: "जी नहीं" is No. */
    private val POLITE = listOf("ji", "जी")

    fun yesNo(spoken: String): Boolean? {
        val heard = " ${normalize(spoken)} "
        fun said(words: List<String>) = words.any { heard.contains(" ${normalize(it)} ") }
        val no = said(NO)
        val yes = said(YES) || (said(POLITE) && !no)
        return when {
            yes && !no -> true
            no && !yes -> false
            else -> null
        }
    }

    private val WORDS = mapOf(
        "zero" to 0, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14,
        "fifteen" to 15, "sixteen" to 16, "seventeen" to 17, "eighteen" to 18, "nineteen" to 19
    )
    private val TENS = mapOf(
        "twenty" to 20, "thirty" to 30, "forty" to 40, "fifty" to 50, "sixty" to 60,
        "seventy" to 70, "eighty" to 80, "ninety" to 90
    )

    fun spokenAge(spoken: String): Int? {
        val heard = normalize(spoken)
        // First run of digits wins ("I am 35 years old").
        Regex("[\\p{Nd}]+").find(heard)?.let { return parseAge(it.value) }
        val tokens = heard.split(" ")
        var total = 0
        var found = false
        for (t in tokens) {
            val tens = TENS[t]
            val ones = WORDS[t]
            when {
                tens != null -> { total += tens; found = true }
                ones != null -> { total += ones; found = true }
                t == "hundred" && found -> total *= 100
            }
        }
        return if (found) total.takeIf { it in FormOptions.AGE_MIN..FormOptions.AGE_MAX } else null
    }
}

// Extra spoken keywords per option (English, Hindi, romanised Hindi). The UI adds the on-screen labels in both languages.
// States have no extra keywords: they are matched by their English and Hindi display names only.

fun Gender.spokenKeywords(): List<String> = when (this) {
    Gender.MALE -> listOf("male", "man", "boy", "purush", "पुरुष", "आदमी", "लड़का", "मर्द")
    Gender.FEMALE -> listOf("female", "woman", "girl", "lady", "mahila", "महिला", "औरत", "लड़की", "स्त्री")
    Gender.OTHER -> listOf("other", "third gender", "transgender", "अन्य", "दूसरा", "ट्रांसजेंडर")
}

fun Category.spokenKeywords(): List<String> = when (this) {
    Category.GENERAL -> listOf("general", "open", "unreserved", "सामान्य", "जनरल", "खुली श्रेणी")
    Category.OBC -> listOf("obc", "other backward", "backward class", "ओबीसी", "अन्य पिछड़ा", "पिछड़ा वर्ग")
    Category.SC -> listOf("sc", "scheduled caste", "dalit", "एससी", "अनुसूचित जाति", "दलित")
    Category.ST -> listOf("st", "scheduled tribe", "tribal", "adivasi", "एसटी", "अनुसूचित जनजाति", "आदिवासी")
}

fun Occupation.spokenKeywords(): List<String> = when (this) {
    Occupation.FARMER -> listOf("farmer", "farming", "agriculture", "kisan", "किसान", "खेती", "किसानी")
    Occupation.DAILY_WAGE_WORKER -> listOf("daily wage", "labour", "labor", "labourer", "worker", "mazdoor", "dihadi", "मजदूर", "दिहाड़ी", "मज़दूरी")
    Occupation.SELF_EMPLOYED -> listOf("self employed", "own business", "business", "shop", "shopkeeper", "अपना काम", "कारोबार", "व्यापार", "दुकान")
    Occupation.STUDENT -> listOf("student", "studying", "chhatra", "विद्यार्थी", "छात्र", "छात्रा", "पढ़ाई")
    Occupation.SALARIED -> listOf("salaried", "job", "employee", "service", "naukri", "नौकरी", "नौकरीपेशा", "कर्मचारी")
    Occupation.UNEMPLOYED -> listOf("unemployed", "looking for work", "no job", "no work", "berozgar", "बेरोजगार", "काम की तलाश")
    Occupation.HOMEMAKER -> listOf("homemaker", "housewife", "house wife", "grihini", "गृहिणी", "गृहस्थ", "घर का काम")
    Occupation.RETIRED -> listOf("retired", "pensioner", "pension", "retirement", "सेवानिवृत्त", "रिटायर", "पेंशन", "पेंशनभोगी")
    Occupation.OTHER -> listOf("other", "something else", "अन्य", "कुछ और")
}

fun LivingArea.spokenKeywords(): List<String> = when (this) {
    LivingArea.RURAL -> listOf("rural", "village", "gaon", "gaanv", "गांव", "ग्रामीण", "देहात")
    LivingArea.URBAN -> listOf("urban", "city", "town", "shahar", "शहर", "शहरी", "कस्बा")
}

fun IncomeRange.spokenKeywords(): List<String> = when (this) {
    IncomeRange.LESS_THAN_5000 -> listOf("less than 5000", "below 5000", "under 5000", "5000 से कम", "पांच हजार से कम")
    IncomeRange.BETWEEN_5000_10000 -> listOf("5000 to 10000", "5000 10000", "5000 से 10000", "5000 से 10 हजार")
    IncomeRange.BETWEEN_10000_25000 -> listOf("10000 to 25000", "10000 25000", "10000 से 25000")
    IncomeRange.BETWEEN_25000_50000 -> listOf("25000 to 50000", "25000 50000", "25000 से 50000")
    IncomeRange.MORE_THAN_50000 -> listOf("more than 50000", "above 50000", "over 50000", "50000 से ज्यादा", "50000 से अधिक")
}
