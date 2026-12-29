/** Tests saving and restoring model advice with a search session (SessionCodec advice JSON). */
package com.example.kalyansarathi.data

import com.example.kalyansarathi.rag.Fact
import com.example.kalyansarathi.rag.Match
import com.example.kalyansarathi.rag.Pick
import com.example.kalyansarathi.rag.testScheme
import org.junit.Assert.*
import org.junit.Test

class AdviceCodecTest {
    private fun match(id: String) = Match(testScheme(id).copy(documents = listOf(Fact("Aadhaar card", "q"), Fact("Passbook", "q"))), emptyList())

    @Test fun savedAdviceComesBackOnTheSameCards() {
        val picks = listOf(Pick(match("a"), "fit a", "advice a", listOf(1, 2)), Pick(match("b")))
        val json = encodeAdvice(Language.HINDI, picks)
        assertEquals(Language.HINDI, adviceLanguage(json))
        val back = picksWithSavedAdvice(listOf(match("a"), match("b")), json)
        assertEquals("fit a", back[0].fit)
        assertEquals("advice a", back[0].advice)
        assertEquals(listOf(1, 2), back[0].keyDocuments)
        assertNull(back[1].advice)            // a card without advice keeps its stored text
    }

    @Test fun noAdviceMeansEmptyTextAndNoLanguage() {
        assertEquals("", encodeAdvice(Language.ENGLISH, listOf(Pick(match("a")))))
        assertNull(adviceLanguage(""))
        assertTrue(picksWithSavedAdvice(listOf(match("a")), "").all { it.advice == null })
    }

    @Test fun garbageIsIgnoredNotCrashed() {
        for (bad in listOf("{", "not json", "[]", "{\"language\":1}")) {
            assertNull(bad, adviceLanguage(bad))
            assertTrue(picksWithSavedAdvice(listOf(match("a")), bad).all { it.advice == null })
        }
    }

    @Test fun documentPositionsThatNoLongerExistAreDropped() {
        val json = encodeAdvice(Language.ENGLISH, listOf(Pick(match("a"), "f", "adv", listOf(1, 5))))
        assertEquals(listOf(1), picksWithSavedAdvice(listOf(match("a")), json)[0].keyDocuments)
    }
}
