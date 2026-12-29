/** Renders the light markdown models write (bold and bullets only; links stay plain text). */
package com.example.kalyansarathi.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/**
 * Model text may contain light markdown. We render **bold** and "* " bullets and drop other markup.
 * Links are deliberately NOT clickable: official links only come from the scheme corpus.
 */
fun simpleMarkdown(text: String): AnnotatedString {
    val cleaned = text
        .replace(Regex("(?m)^\\s*[*-]\\s+"), "• ")
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
        .replace("`", "")
    return buildAnnotatedString {
        cleaned.split("**").forEachIndexed { i, part ->
            if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
        }
    }
}
