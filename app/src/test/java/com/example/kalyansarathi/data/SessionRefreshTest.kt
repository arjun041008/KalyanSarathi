/** Tests refreshing a saved search: AI advice is never replaced by advice-less cards; unanswered chat lines are dropped; renamed ids follow the alias map. */
package com.example.kalyansarathi.data

import com.example.kalyansarathi.rag.Match
import com.example.kalyansarathi.rag.Pick
import com.example.kalyansarathi.rag.testScheme
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionRefreshTest {
    private val m = Match(testScheme("a"), emptyList())
    private val withAdvice = listOf(Pick(m, "fit", "advice", listOf(1)))
    private val saved = ChatSession(id = 1, userProfileId = 1, title = "t", timestamp = 5, language = Language.HINDI,
        schemeIds = "a", adviceJson = encodeAdvice(Language.HINDI, withAdvice))

    // an offline re-run (rule-based cards, no advice) must not wipe the saved AI advice.
    @Test fun fallbackCardsDoNotReplaceSavedAdvice() {
        val r = refreshedSession(saved, Language.ENGLISH, listOf(Pick(Match(testScheme("b"), emptyList()))), now = 99)
        assertEquals(saved.copy(timestamp = 99), r)
    }

    @Test fun newAdviceReplacesTheOldOne() {
        val r = refreshedSession(saved, Language.ENGLISH, withAdvice, now = 99)
        assertEquals(Language.ENGLISH, r.language)
        assertEquals(Language.ENGLISH, adviceLanguage(r.adviceJson))
        assertEquals(99, r.timestamp)
    }

    @Test fun sessionWithoutAdviceTakesTheNewCards() {
        val r = refreshedSession(saved.copy(adviceJson = ""), Language.ENGLISH, listOf(Pick(Match(testScheme("b"), emptyList()))), now = 99)
        assertEquals("b", r.schemeIds)
    }

    // a question saved without an answer is not restored.
    @Test fun unansweredQuestionsAreDropped() {
        fun msg(text: String, user: Boolean) = ChatMessage(userProfileId = 1, message = text, isFromUser = user)
        val saved = listOf(msg("q1", true), msg("a1", false), msg("q2", true), msg("q3", true), msg("a3", false), msg("q4", true))
        assertEquals(listOf("q1", "a1", "q3", "a3"), answeredOnly(saved).map { it.message })
    }
}

class SchemeIdAliasTest {
    @Test fun renamedIdsFollowTheAliasMap() {
        val aliases = mapOf("old-id" to "new-id")
        assertEquals("new-id", currentSchemeId("old-id", aliases))
        assertEquals("other", currentSchemeId("other", aliases))
        assertEquals(listOf("a", "b"), decodeIds("a,,b"))
    }
}
