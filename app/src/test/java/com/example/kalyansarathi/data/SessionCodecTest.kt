/** Tests the encoding of scheme ids and condition answers stored in ChatSession columns. */
package com.example.kalyansarathi.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionCodecTest {
    @Test fun idsRoundTrip() {
        val ids = listOf("pm-kisan", "ujjwala-2-0", "up-kanya-sumangala")
        assertEquals(ids, decodeIds(encodeIds(ids)))
        assertEquals("", encodeIds(emptyList()))
        assertEquals(emptyList<String>(), decodeIds(""))
        assertEquals(listOf("a", "b"), decodeIds("a,,b,"))
    }

    @Test fun conditionsRoundTrip() {
        val m = mapOf("land_owner" to true, "widow" to false)
        assertEquals(m, decodeConditions(encodeConditions(m)))
        assertEquals("", encodeConditions(emptyMap()))
        assertEquals(emptyMap<String, Boolean>(), decodeConditions(""))
    }

    @Test fun malformedConditionsAreIgnored() {
        assertEquals(mapOf("ok" to true), decodeConditions("ok=1,broken,=1,a=b=c"))
    }
}
