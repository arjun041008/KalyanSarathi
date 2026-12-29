/** Parses the selector reply and checks each card's model-written advice against its scheme entry. */
package com.example.kalyansarathi.rag

import com.example.kalyansarathi.utils.SpeechText
import com.google.gson.JsonParser
import java.math.BigDecimal

/** What the model wrote for one scheme, before any check. [documents] are 1-based positions in the entry's documents list. */
data class AdviceDraft(val id: String, val fit: String?, val advice: String?, val documents: List<Int>)

/**
 * A draft after checking. A null [fit] or [advice] means "use the stored text for this card"; [problems] says why
 * (for logs, the live evaluation and tests). It never contains the text itself.
 */
data class CheckedAdvice(val fit: String?, val advice: String?, val documents: List<Int>, val problems: List<String>)

/**
 * Plain, tested checks on model-written advice. The idea: the model may phrase things, but it may not add facts.
 * So every link must be one of the entry's links, every number must already appear in the entry (or be the user's
 * own age/income), the text must be in the selected language, and anything that fails is dropped for THAT card only.
 */
object AdviceValidator {
    const val MAX_FIT_CHARS = 200
    const val MAX_ADVICE_CHARS = 800
    private const val MAX_DOCUMENTS = 4
    /** Share of Devanagari among letters (names, numbers and URLs excluded) that Hindi advice must reach / English must stay under. */
    const val HINDI_MIN_SHARE = 0.6
    private const val ENGLISH_MAX_SHARE = 0.2

    /** Reads the raw model output: only ids in [candidateIds], no duplicates, at most [SELECT_MAX], in the model's order. */
    fun parse(raw: String, candidateIds: Set<String>): List<AdviceDraft> {
        val items = try {
            JsonParser.parseString(raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim())
                .asJsonObject.getAsJsonArray("selected")
        } catch (e: Exception) {
            return emptyList()
        } ?: return emptyList()
        val out = LinkedHashMap<String, AdviceDraft>()
        for (item in items) {
            if (out.size >= SELECT_MAX) break
            val draft = try {
                val o = item.asJsonObject
                fun text(key: String) = o.get(key)?.takeIf { it.isJsonPrimitive }?.asString
                val docs = o.get("key_documents")?.takeIf { it.isJsonArray }?.asJsonArray
                    ?.mapNotNull { it.takeIf { e -> e.isJsonPrimitive }?.asString?.trim()?.toIntOrNull() }.orEmpty()
                AdviceDraft(o.get("id").asString, text("fit"), text("advice"), docs)
            } catch (e: Exception) {
                continue
            }
            if (draft.id in candidateIds && draft.id !in out) out[draft.id] = draft
        }
        return out.values.toList()
    }

    /** [shownFacts] is the exact text the model was given for this scheme: numbers may only come from it or from [applicant]. */
    fun check(draft: AdviceDraft, scheme: Scheme, shownFacts: String, applicant: Applicant, language: AnswerLanguage): CheckedAdvice {
        val problems = ArrayList<String>()
        val allowedNumbers = numbersIn(shownFacts) + applicantNumbers(applicant)
        val urls = SchemeAssistant.allowedUrls(listOf(scheme))

        fun clean(label: String, text: String?, maxChars: Int): String? {
            val stripped = text?.let { LinkSanitizer.strip(it, urls) }?.replace(Regex("\\s+"), " ")?.trim()
            if (stripped.isNullOrEmpty()) { problems += "$label: empty"; return null }
            val t = softenEligibility(normalizeUnits(normalizeRupees(localizeNames(stripped, listOf(scheme), language)), language))
            if (t == null) { problems += "$label: claims eligibility"; return null }
            if (t.length > maxChars) { problems += "$label: too long"; return null }
            val extra = numbersIn(t) - allowedNumbers
            if (extra.isNotEmpty()) { problems += "$label: number not in entry"; return null }
            languageProblem(t, scheme, language)?.let { problems += "$label: $it"; return null }
            if (mentionsUnsupported(DOCUMENTS, t, shownFacts)) { problems += "$label: document or office not in entry"; return null }
            if (mentionsUnsupported(DURATIONS, t, shownFacts)) { problems += "$label: duration not in entry"; return null }
            return t
        }

        val fit = clean("fit", draft.fit, MAX_FIT_CHARS)
        val advice = clean("advice", draft.advice, MAX_ADVICE_CHARS)
        // Only positions that exist in the entry's own list; the card shows the stored document text, not model text.
        val docs = draft.documents.filter { it in 1..scheme.documents.size }.distinct().take(MAX_DOCUMENTS)
        return CheckedAdvice(fit, advice, docs, problems)
    }

    // ---- eligibility claims ----

    // Claims that cannot be softened into "may": the card falls back to its stored text.
    private val HARD_CLAIMS = listOf(
        Regex("""\b(?:definitely|certainly|surely|fully|100%)\s+(?:be\s+)?(?:eligible|qualif\w*|entitled)""", RegexOption.IGNORE_CASE),
        // Only about the person ("you / your application will be approved"): "applications will be approved by the
        // district officer" is a fact from the entry. "Guarantee" is not checked: MGNREGA really is an employment guarantee.
        Regex("""\byou(?:r application)?\s+will\s+(?:definitely\s+|surely\s+|certainly\s+)?(?:be\s+)?(?:approved|selected|sanctioned)\b""", RegexOption.IGNORE_CASE),
        Regex("""(?:निश्चित रूप से|निश्चित ही|ज़रूर|जरूर|पक्का|पक्की)\s+(?:[^\s।,]+\s+){0,2}?(?:पात्र|योग्य|हकदार|हक़दार)"""),
        Regex("""आप(?:का|की|के)?\s+(?:[^\s।,]+\s+){0,2}?(?:मंज़ूर|मंजूर|स्वीकृत)\s+(?:हो\s+)?(?:जाएगा|जाएगी|जायेगा|जायेगी|होगा|होगी)""")
    )

    // "you are eligible / you qualify / you are entitled" (not after "if" / "whether", which is a condition, not a claim).
    private val EN_ARE = Regex("""(?<!\b(?:if|whether)\s)\b(you|You)(?:'re|\s+are|\s+will\s+be)\s+(also\s+)?(eligible|entitled|qualified)\b""")
    private val EN_QUALIFY = Regex("""(?<!\b(?:if|whether)\s)\b(you|You)\s+(also\s+)?qualify\b""")
    // "आप (इसके) पात्र हैं / योग्य हैं / हकदार हैं / पात्र होंगे" (not after "क्या" / "यदि" / "अगर",
    // nor before "या नहीं", which asks whether).
    private val HI_CLAIM = Regex("""(?<!(?:क्या|यदि|अगर)\s)(आप(?:\s+[^\s।,.?]+){0,3}?\s+(?:पात्र|योग्य|हकदार|हक़दार))\s+(?:हैं|होंगे|होंगी)(?!\s+या\s+नहीं)""")

    /**
     * The app only checks basic rules, so text must never tell the person they ARE eligible. Plain claims are softened
     * ("you are eligible" -> "you may be eligible", "आप पात्र हैं" -> "आप पात्र हो सकते हैं"); stronger ones
     * ("definitely eligible", "you will be approved") return null so the caller drops the text.
     */
    fun softenEligibility(text: String): String? {
        if (HARD_CLAIMS.any { it.containsMatchIn(text) }) return null
        return text
            .replace(EN_ARE) { m -> "${m.groupValues[1]} may ${m.groupValues[2]}be ${m.groupValues[3]}" }
            .replace(EN_QUALIFY) { m -> "${m.groupValues[1]} may ${m.groupValues[2]}qualify" }
            .replace(HI_CLAIM) { m -> "${m.groupValues[1]} हो सकते हैं" }
    }

    // ---- rupees ----

    private const val DIGIT = "[0-9०-९]"
    private val RS_BEFORE = Regex("""\b(?:Rs\.?|INR)\s*(?=$DIGIT)""", RegexOption.IGNORE_CASE)
    private val RU_BEFORE = Regex("""(?<![\u0900-\u097F])रु\.?\s*(?=$DIGIT)""")
    private val RUPEE_SPACE = Regex("""₹\s+(?=$DIGIT)""")
    // "6000 rupees", "2 lakh रुपये", "५००० रुपए", "₹6000 rupees" -> "₹6000", "₹2 lakh", "₹५०००", "₹6000"
    private val RS_AFTER = Regex("""₹?(?<![0-9०-९,.])($DIGIT[0-9०-९,.]*(?:\s*(?:lakhs?|crores?|लाख|करोड़))?)\s*(?:rupees|rupee|रुपये|रुपए|रुपया|रुपयों)(?![\u0900-\u097F])""", RegexOption.IGNORE_CASE)

    /** Writes every money amount with the ₹ sign: "Rs 6,000" / "INR 6000" / "6000 rupees" / "2 लाख रुपये" -> "₹6,000" / "₹6000" / "₹6000" / "₹2 लाख". */
    fun normalizeRupees(text: String): String = text
        .replace(RS_BEFORE, "₹")
        .replace(RU_BEFORE, "₹")
        .replace(RUPEE_SPACE, "₹")
        .replace(RS_AFTER) { m -> "₹" + m.groupValues[1] }

    // ---- scheme names in the reply's language ----

    /**
     * Writes every scheme name in the reply language: an English reply that contains a scheme's Hindi name gets its
     * English name instead (this happened when Hindi advice was translated with "keep names unchanged"), and a Hindi
     * reply that contains the full English name gets the Hindi one. Exact names only, longest first.
     */
    fun localizeNames(text: String, schemes: List<Scheme>, language: AnswerLanguage): String {
        val swaps = schemes.mapNotNull { s ->
            val hi = s.name_hi?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            if (language == AnswerLanguage.ENGLISH) hi to s.name else s.name to hi
        }.sortedByDescending { it.first.length }
        return swaps.fold(text) { t, (from, to) -> t.replace(from, to, ignoreCase = true) }
    }

    // ---- lakh / crore in the reply's script ----

    private val HI_UNITS_IN_ENGLISH = listOf(Regex("लाख") to "lakh", Regex("करोड़|करोड") to "crore")
    private val EN_UNITS_IN_HINDI = listOf(
        Regex("""\blakhs?\b""", RegexOption.IGNORE_CASE) to "लाख",
        Regex("""\bcrores?\b""", RegexOption.IGNORE_CASE) to "करोड़"
    )

    /** "₹3 लाख" in an English reply becomes "₹3 lakh"; "₹3 lakh" in a Hindi reply becomes "₹3 लाख" (same for crore). */
    fun normalizeUnits(text: String, language: AnswerLanguage): String {
        val rules = if (language == AnswerLanguage.ENGLISH) HI_UNITS_IN_ENGLISH else EN_UNITS_IN_HINDI
        return rules.fold(text) { t, (pattern, word) -> t.replace(pattern, word) }
    }

    // ---- durations and coverage ----

    // [words in the advice (English or Hindi)] and [English words the entry must contain for the advice to say it].
    // A model likes "year-round work" for a scheme that gives 125 days; the number check cannot catch a phrase like that.
    private val DURATIONS = listOf(
        Regex("""year[- ]round|all year|whole year|throughout the year|every day of the year|साल\s?भर|पूरे साल|वर्ष\s?भर|पूरे वर्ष|बारहों महीने""", RegexOption.IGNORE_CASE)
            to listOf("year-round", "year round", "throughout the year", "all year", "whole year"),
        Regex("""lifetime|lifelong|for life\b|आजीवन|जीवन\s?भर|ज़िंदगी भर|जिंदगी भर""", RegexOption.IGNORE_CASE)
            to listOf("lifetime", "lifelong", "for life", "life-long"),
        Regex("""unlimited|no limit|without (?:any )?limit|असीमित|कोई सीमा नहीं|बिना किसी सीमा""", RegexOption.IGNORE_CASE)
            to listOf("unlimited", "no limit", "no upper limit", "without limit"),
        Regex("""\bpermanent(?:ly)?\b(?! resident)|हमेशा के लिए|स्थायी रूप से""", RegexOption.IGNORE_CASE)
            to listOf("permanent")
    )

    // ---- numbers ----

    private val NUMBER = Regex("""\d+(?:[.,]\d+)*""")

    /** All numbers in [text] as plain strings: "6,00,000" -> "600000", Devanagari digits -> ASCII, "2.50" -> "2.5". */
    fun numbersIn(text: String): Set<String> {
        val ascii = text.map { if (it in '०'..'९') '0' + (it - '०') else it }.joinToString("")
        val found = NUMBER.findAll(ascii).mapNotNull { m ->
            val v = m.value.replace(",", "")
            v.toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString()
        }.toSet()
        // "6 lakh" and "2 crore" are fine when the entry says 6,00,000 or 2,00,00,000.
        val spoken = found.mapNotNull { it.toBigDecimalOrNull() }.flatMap { n ->
            listOfNotNull(
                n.takeIf { it >= LAKH && it.remainder(LAKH).signum() == 0 }?.divide(LAKH),
                n.takeIf { it >= CRORE && it.remainder(CRORE).signum() == 0 }?.divide(CRORE)
            ).map { it.stripTrailingZeros().toPlainString() }
        }
        // "Rs 50 lakh" in the entry is also 5000000 when the model writes the full amount in digits.
        val expanded = UNIT_AMOUNT.findAll(ascii).mapNotNull { m ->
            val unit = if (m.groupValues[2].lowercase().startsWith("c") || m.groupValues[2] == "करोड़") CRORE else LAKH
            m.groupValues[1].toBigDecimalOrNull()?.multiply(unit)?.stripTrailingZeros()?.toPlainString()
        }.toSet()
        return found + spoken + expanded
    }

    private val UNIT_AMOUNT = Regex("""(\d+(?:\.\d+)?)\s*(lakhs?|crores?|लाख|करोड़)""", RegexOption.IGNORE_CASE)

    private val LAKH = BigDecimal(100_000)
    private val CRORE = BigDecimal(10_000_000)

    private fun applicantNumbers(a: Applicant): Set<String> =
        numbersIn("${a.age} ${a.income.minInr} ${a.income.maxInr ?: ""}")

    // ---- documents ----

    // Common documents and offices a model likes to add from general knowledge: [pattern in the advice (English or Hindi)] and
    // [the English words the entry must contain for the advice to mention it]. Not exhaustive: numbers, links and
    // these documents and offices are what the code can check cheaply; everything else relies on the prompt and the model.
    private val DOCUMENTS = listOf(
        // "आधार पर" means "on the basis of" and "आधारित" means "based", so they are not the Aadhaar card.
        Regex("aadhaar|aadhar|आधार(?! पर)(?![\\u0900-\\u097F])", RegexOption.IGNORE_CASE) to listOf("aadhaar", "aadhar"),
        Regex("certificate|प्रमाण\\s?पत्र", RegexOption.IGNORE_CASE) to listOf("certificate"),
        Regex("passbook|पासबुक", RegexOption.IGNORE_CASE) to listOf("passbook"),
        Regex("photograph|photo|फोटो|तस्वीर", RegexOption.IGNORE_CASE) to listOf("photo"),
        Regex("ration card|राशन कार्ड", RegexOption.IGNORE_CASE) to listOf("ration"),
        Regex("pan card|पैन कार्ड", RegexOption.IGNORE_CASE) to listOf("pan"),
        Regex("voter id|वोटर आईडी|मतदाता पहचान", RegexOption.IGNORE_CASE) to listOf("voter"),
        // Offices and places to go: models often invent "visit your block office" when the entry names none.
        Regex("office|कार्यालय|दफ़्तर|दफ्तर", RegexOption.IGNORE_CASE) to listOf("office"),
        Regex("branch|शाखा", RegexOption.IGNORE_CASE) to listOf("branch"),
        Regex("panchayat|पंचायत", RegexOption.IGNORE_CASE) to listOf("panchayat"),
        Regex("common service|csc|सीएससी|कॉमन सर्विस", RegexOption.IGNORE_CASE) to listOf("common service", "csc")
    )

    /** True if [text] matches a pattern of [rules] whose entry words are all missing from [shownFacts]. */
    private fun mentionsUnsupported(rules: List<Pair<Regex, List<String>>>, text: String, shownFacts: String): Boolean {
        val facts = shownFacts.lowercase()
        return rules.any { (inAdvice, inEntry) -> inAdvice.containsMatchIn(text) && inEntry.none { it in facts } }
    }

    // ---- language ----

    /** Null when the text is in the expected script. Scheme names, digits and URLs do not count. */
    private fun languageProblem(text: String, scheme: Scheme, language: AnswerLanguage): String? {
        var t = text
        for (name in listOfNotNull(scheme.name, scheme.name_hi)) if (name.isNotBlank()) t = t.replace(name, " ", ignoreCase = true)
        val share = devanagariShare(t) ?: return null
        return when (language) {
            AnswerLanguage.HINDI -> if (share < HINDI_MIN_SHARE) "not Hindi" else null
            AnswerLanguage.ENGLISH -> if (share > ENGLISH_MAX_SHARE) "not English" else null
        }
    }

    /** Share of Devanagari among the letters of [text], web addresses left out; null when too short to judge (e.g. only a name). */
    fun devanagariShare(text: String): Double? {
        val t = SpeechText.withoutUrls(text)
        val latin = t.count { it in 'a'..'z' || it in 'A'..'Z' }
        val devanagari = t.count { it in 'ऀ'..'ॿ' }
        return if (latin + devanagari < 10) null else devanagari.toDouble() / (latin + devanagari)
    }
}
