/** Turns a helpline number from the corpus into a tel: URI. */
package com.example.kalyansarathi.utils

/**
 * "tel:" link for a helpline number from the corpus, or null if the text is not a plain phone number.
 * Accepts digits with spaces, dashes, brackets and an optional leading +; 3 to 15 digits (e.g. 1800-11-0001, 14434).
 */
fun telUri(number: String?): String? {
    val trimmed = number?.trim() ?: return null
    if (!Regex("\\+?[(0-9][0-9 ()\\-]*").matches(trimmed)) return null
    val digits = trimmed.filter { it.isDigit() }
    if (digits.length !in 3..15) return null
    return "tel:" + (if (trimmed.startsWith("+")) "+" else "") + digits
}
