/** Tests speech text clean-up and the tel: link parser. */
package com.example.kalyansarathi.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeechAndLinkTest {
    @Test fun cleanStripsMarkdownAndLinks() {
        assertEquals("Hello world and link", SpeechText.clean("**Hello** __world__ and [link](https://a.gov.in)"))
        assertEquals("one\ntwo", SpeechText.clean("* one\n- two"))
        assertEquals("Fine", SpeechText.clean("✓ Fine"))
    }

    @Test fun splitKeepsChunksShortAndAtSentenceEnds() {
        val text = "First sentence. Second sentence! तीसरा वाक्य। Fourth?"
        assertEquals(listOf(text), SpeechText.split(text))
        val chunks = SpeechText.split(text, maxLen = 20)
        assert(chunks.all { it.length <= 20 }) { chunks.toString() }
        assertEquals(text.replace(" ", ""), chunks.joinToString("").replace(" ", ""))
        assertEquals(emptyList<String>(), SpeechText.split("  "))
        assertEquals(3, SpeechText.split("x".repeat(25), maxLen = 10).size)
    }

    @Test fun telUriAcceptsPlainNumbersOnly() {
        assertEquals("tel:1800110001", telUri("1800-11-0001"))
        assertEquals("tel:14434", telUri(" 14434 "))
        assertEquals("tel:+911123456789", telUri("+91 11 2345 6789"))
        assertEquals("tel:1800111555", telUri("(1800) 111 555"))
        assertNull(telUri("1800-11-0001 (toll free)"))
        assertNull(telUri("call 100"))
        assertNull(telUri("12"))
        assertNull(telUri(null))
        assertNull(telUri("javascript:alert(1)"))
    }
}
