/** Tests that a removed link leaves no stray punctuation and that other text stays as it was. */
package com.example.kalyansarathi.rag

import org.junit.Assert.assertEquals
import org.junit.Test

class LinkSanitizerTest {
    private val allowed = setOf("https://pmkisan.gov.in/")
    private fun strip(text: String) = LinkSanitizer.strip(text, allowed)

    @Test fun removedLinkInAListLeavesNoDoubledComma() {
        val clean = "You can get it from bank websites, or pmkisan.gov.in."
        assertEquals(clean, strip("You can get it from bank websites, agricoop.gov.in, or pmkisan.gov.in."))
        assertEquals(clean, strip("You can get it from bank websites, https://agricoop.gov.in/kcc, www.evil.com, or pmkisan.gov.in."))
    }

    @Test fun removedLinkLeavesNoEmptyBracketsOrSpaceBeforePunctuation() {
        assertEquals("Visit the portal. Then apply.", strip("Visit the portal (https://evil.com/a). Then apply."))
        assertEquals("Apply online. Then wait.", strip("Apply online https://evil.com/a. Then wait."))
        assertEquals("पोर्टल पर जाएं।", strip("पोर्टल पर जाएं: evil.com।"))
        assertEquals("then apply.", strip("evil.com, then apply."))
    }

    @Test fun normalTextAmountsAndAllowedLinksAreUnchanged() {
        val text = "Income up to ₹1,20,000 (rural), see https://pmkisan.gov.in/. Rate: 3.5%, e.g. for loans [new]."
        assertEquals(text, strip(text))
        assertEquals("odd , , spacing ()", strip("odd , , spacing ()"))
    }
}
