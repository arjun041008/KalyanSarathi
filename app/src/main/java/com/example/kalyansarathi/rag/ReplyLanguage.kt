/** Reply-language instructions and money/duration wording rules shared by every model prompt. */
package com.example.kalyansarathi.rag

import com.example.kalyansarathi.network.AiException

/** The ONE place that tells the model which language to reply in. Every model call goes through [systemPrompt]. */
object ReplyLanguage {
    fun instruction(language: AnswerLanguage): String = when (language) {
        AnswerLanguage.ENGLISH ->
            "Write the whole reply in simple English, whatever language the question or the entries are in. " +
                "Call each scheme by its English \"name\" from the entry; never write a scheme name in Devanagari script. " +
                "Keep URLs, numbers, rupee amounts and ids unchanged. " +
                "Text values inside any JSON follow this language; JSON keys stay English.\n" + SPOKEN_RULE
        AnswerLanguage.HINDI ->
            "Write the whole reply in simple, natural Hindi (Devanagari script), whatever language the question or the entries are in. " +
                "The person may type Hindi in English letters (\"mujhe kitna paisa milega\") or mix in English: still reply only in Devanagari. " +
                "Never mix in English words or sentences: translate them, and write everyday English words in Devanagari (फ़ॉर्म, पोर्टल, बैंक). " +
                "Only short official abbreviations such as SC, OBC, CSC or OTP may stay in English letters. " +
                "Call each scheme by its \"name_hi\" from the entry, written exactly as given (the official Hindi title or its Hindi spelling); " +
                "only if an entry has no \"name_hi\", use its \"name\". " +
                "Keep URLs, numbers, rupee amounts and ids unchanged. " +
                "Text values inside any JSON follow this language; JSON keys stay English.\n" + SPOKEN_RULE
    }

    /**
     * Every reply may be read on screen OR read aloud by the phone's voice (the Listen buttons), and many users ask
     * by voice. So the text must work both ways.
     */
    const val SPOKEN_RULE = "The person may read your reply on screen or listen to it read aloud by the phone's voice, " +
        "and their question may have been spoken and turned into text (so a word may be mis-heard: answer the likely meaning). " +
        "Write so it works both ways: short, complete sentences in the order someone would act; " +
        "no brackets, slashes, bullet symbols, asterisks or \"&\"; write \"and\" and \"or\" as words; " +
        "do not use an abbreviation unless the entry uses it."

    /** Put after a Hindi question (often typed in English letters), because a model tends to copy the script it read last. */
    const val HINDI_REMINDER = "Reminder: write every text value of the reply in Hindi, in Devanagari script only " +
        "(पूरा जवाब सरल हिंदी में, देवनागरी लिपि में)."

    // Common Hindi words as people type them in Latin letters. "main", "to" and "par" are left out: they are English words too.
    private val ROMAN_HINDI = setOf(
        "kya", "hai", "hain", "hoga", "hogi", "honge", "kaise", "kaisa", "kaisi", "kitna", "kitni", "kitne", "kab", "kaha", "kahan",
        "kaun", "kaunsa", "kaunsi", "kaunse", "kon", "konsa", "konsi", "kyu", "kyun", "kyon", "mujhe", "mera", "meri", "mere", "mai",
        "hum", "hume", "hame", "hamara", "aap", "apna", "apne", "apni", "ke", "ki", "ka", "ko", "se", "liye", "mein", "bhi", "aur",
        "chahiye", "chaiye", "chahie", "milega", "milegi", "milenge", "milta", "milti", "karna", "karni", "kare", "karen", "karein",
        "karu", "karun", "karoon", "sakta", "sakti", "sakte", "nahi", "nahin", "yeh", "ye", "iska", "iske", "iski", "isme", "ismein",
        "uska", "uske", "uski", "batao", "bataiye", "dena", "lena", "aayega", "aayegi", "ayega", "ayegi", "paisa", "paise", "agar", "agli"
    )
    private val ENGLISH_WORDS = setOf(
        "what", "which", "how", "when", "where", "who", "why", "is", "are", "am", "do", "does", "can", "could", "will", "should", "the",
        "a", "an", "i", "my", "me", "for", "of", "to", "and", "or", "in", "on", "with", "get", "need", "tell", "about", "much", "many",
        "this", "that", "it", "if", "have"
    )

    /**
     * The language to answer a chat question in: the app's language, except that a question clearly asked in Hindi is
     * answered in Hindi even when the app is in English. Hindi is Devanagari words (an English question that only names
     * a scheme in Devanagari stays English), or at least two common Hindi words in Latin letters that outnumber the
     * common English ones ("kitna loan milega"). When unsure, the app's language is used.
     */
    fun forQuestion(question: String, appLanguage: AnswerLanguage): AnswerLanguage {
        if (appLanguage == AnswerLanguage.HINDI) return AnswerLanguage.HINDI
        val words = question.lowercase().split(Regex("[^\\p{L}\\p{M}]+")).filter { it.isNotEmpty() }
        val devanagari = words.count { word -> word.any { it in 'ऀ'..'ॿ' } }
        val romanHindi = words.filter { it in ROMAN_HINDI }.distinct().size
        val english = words.count { it in ENGLISH_WORDS }
        val hindi = (devanagari > 0 && (english < 2 || devanagari > 2 * english)) || (romanHindi >= 2 && romanHindi > english)
        return if (hindi) AnswerLanguage.HINDI else AnswerLanguage.ENGLISH
    }

    /** Language instruction first, then the call-specific [rules]. */
    fun systemPrompt(language: AnswerLanguage, rules: String): String = instruction(language) + "\n\n" + rules.trim()

    /** How to write money, with an example in the reply language (an example in the other script leaks into replies). */
    fun moneyRule(language: AnswerLanguage): String = when (language) {
        AnswerLanguage.ENGLISH -> "Write money with the ₹ sign and digits, e.g. \"₹6,000 a year\" or \"₹2 lakh\" (lakh and crore in English letters). Never write \"Rs\" or \"INR\"."
        AnswerLanguage.HINDI -> "Write money with the ₹ sign and digits, e.g. \"₹6,000 हर साल\" or \"₹2 लाख\". Never write \"Rs\", \"INR\", \"रुपये\" or \"रु.\" next to an amount."
    }

    /** Durations and coverage must come from the entry (a model likes "year-round" for a 125-day scheme). */
    const val DURATION_RULE = "Never state a duration, period, number of days, coverage or limit that the entry does not give: no \"year-round\", \"all year\", \"lifetime\", \"unlimited\" or \"permanent\" unless the entry says so; if the entry says 125 days, say 125 days."

    /** Messages the app composes itself (refusals, errors) in the selected language. */
    fun pick(language: AnswerLanguage, en: String, hi: String) = if (language == AnswerLanguage.HINDI) hi else en

    /** The exception's user-safe message in [language], or the given fallback. */
    fun message(e: AiException, language: AnswerLanguage, fallbackEn: String, fallbackHi: String) =
        if (language == AnswerLanguage.HINDI) e.messageHi ?: fallbackHi else e.message ?: fallbackEn
}
