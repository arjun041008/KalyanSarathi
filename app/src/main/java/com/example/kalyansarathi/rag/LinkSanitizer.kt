/** Strips any link from model text that the retrieved scheme entries do not contain. */
package com.example.kalyansarathi.rag

/** Removes links the model could have invented. Only URLs from the retrieved entries survive. */
object LinkSanitizer {
    private val MARKDOWN_LINK = Regex("""!?\[([^\]]*)]\([^)]*\)""")
    // Optional scheme, dotted host, optional ASCII path. Stops at Devanagari/spaces.
    private val HOST = Regex("""(?:https?://)?[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,}(?:/[A-Za-z0-9._~:/?#@!$&*+,;=%()-]*)?""", RegexOption.IGNORE_CASE)
    private val COMMON_TLDS = setOf("com", "in", "org", "net", "gov", "edu", "co", "io", "info", "nic", "me", "app", "xyz", "ly")

    /** [text] with markdown links reduced to their label and every URL not in [allowedUrls] removed, or replaced by [replacement]. */
    fun strip(text: String, allowedUrls: Set<String>, replacement: String = ""): String {
        val allowed = allowedUrls.map(::norm).toSet()
        // "[click](https://x)" -> "click": the visible text stays, the target is dropped.
        val noMarkdown = text.replace(MARKDOWN_LINK) { it.groupValues[1] }
        val marked = noMarkdown.replace(HOST) { m ->
            val v = m.value
            val hasScheme = v.startsWith("http", ignoreCase = true)
            val hasPath = v.substringAfter("//", v).contains('/')
            val tld = v.substringAfter("//", v).substringBefore('/').substringAfterLast('.').lowercase()
            when {
                norm(v) in allowed -> v
                hasScheme || hasPath || tld in COMMON_TLDS -> {
                    // The path pattern also takes the sentence's own punctuation (a comma, a closing bracket): put it back.
                    val sentenceMarks = if ('(' in v) ".,;:!?" else ".,;:!?)"
                    GAP.toString() + v.takeLastWhile { it in sentenceMarks }
                }
                else -> v // e.g. "end.Then" is just prose
            }
        }
        return tidyGaps(marked, replacement).replace(Regex("[ \\t]{2,}"), " ").trim()
    }

    /** Stands for a removed link until [tidyGaps] (Unicode's "object replacement character"). */
    private const val GAP = '￼'
    private val EMPTY_BRACKETS = Regex("""\s*(?:\([\s,;]*$GAP[\s,;$GAP]*\)|\[[\s,;]*$GAP[\s,;$GAP]*])""")
    private val GAP_AT_START = Regex("""^\s*$GAP\s*[,;:]\s*""")
    private val DOUBLED_PUNCTUATION = Regex("""\s*[,;:]\s*$GAP\s*(?=[,;:.।!?])""")
    private val GAP_BEFORE_PUNCTUATION = Regex("""\s*$GAP\s*(?=[,;:.।!?)])""")

    /** Tidies only around removed links (", ,", "()", " ."); text without one is not touched. */
    private fun tidyGaps(text: String, replacement: String): String = text
        .replace(EMPTY_BRACKETS, "")
        .let { if (replacement.isEmpty()) it else it.replace(GAP.toString(), replacement) }
        .replace(GAP_AT_START, "")
        .replace(DOUBLED_PUNCTUATION, "")
        .replace(GAP_BEFORE_PUNCTUATION, "")
        .replace(GAP.toString(), "")

    private fun norm(u: String) = u.trim().substringAfter("://").removePrefix("www.").trimEnd('.', ',', ';', '/', ')').lowercase()
}
