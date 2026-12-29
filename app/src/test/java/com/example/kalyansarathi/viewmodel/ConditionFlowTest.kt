/** Tests the adaptive conditional-question helpers (screening questions, next questions, kept answers). */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.rag.ConditionInfo
import org.junit.Assert.*
import org.junit.Test

class ConditionFlowTest {
    private fun q(id: String, vararg members: String) = ConditionInfo(id, id, id, members.toList())

    @Test fun skippedScreeningQuestionAsksItsMembers() {
        assertEquals(true, storedAnswer(q("group", "a", "b"), null))
        assertNull(storedAnswer(q("plain"), null))
        assertEquals(false, storedAnswer(q("group", "a", "b"), false))
    }

    @Test fun nextQuestionsKeepsAskedOnesAndAddsOnlyNewPending() {
        val asked = listOf(q("bpl"), q("house"), q("business"))
        // After answering "house" (index 1): "business" no longer pending, "work" now is; "bpl" already asked.
        val next = nextQuestions(asked, 1, listOf(q("bpl"), q("work")))
        assertEquals(listOf("bpl", "house", "work"), next.map { it.id })
        assertEquals(listOf("bpl", "house"), nextQuestions(asked, 1, emptyList()).map { it.id })
    }

    @Test fun answersToDroppedQuestionsAreForgotten() {
        val before = listOf(q("a"), q("b"), q("c"))
        val after = listOf(q("a"), q("d"))
        assertEquals(mapOf("a" to true, "x" to false),
            answersStillAsked(mapOf("a" to true, "b" to false, "c" to true, "x" to false), before, after))
    }
}
