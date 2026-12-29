/** Tests parseAge on Latin and Devanagari digits and invalid input. */
package com.example.kalyansarathi.viewmodel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParseAgeTest {
    @Test fun validAges() {
        assertEquals(0, parseAge("0"))
        assertEquals(18, parseAge("18"))
        assertEquals(18, parseAge("  18 "))
        assertEquals(120, parseAge("120"))
        assertEquals(7, parseAge("007"))
    }

    @Test fun outOfRange() {
        assertNull(parseAge("121"))
        assertNull(parseAge("999"))
        assertNull(parseAge("1000"))
    }

    @Test fun notNumbers() {
        for (s in listOf("", "   ", "abc", "-1", "+5", "1 2", "1.5", "1,5", "१२३४")) assertNull("'$s'", parseAge(s))
    }

    @Test fun devanagariDigitsAreAccepted() {
        assertEquals(25, parseAge("२५"))
        assertEquals(120, parseAge("१२०"))
        assertNull(parseAge("१२१"))
    }
}
