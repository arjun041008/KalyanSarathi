/** Tests that re-saving the same answers finds the existing saved search instead of adding a duplicate. */
package com.example.kalyansarathi.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryDedupeTest {
    private val profile = UserProfile(id = 1, state = "Bihar", age = 34, timestamp = 10)
    private val session = ChatSession(id = 7, userProfileId = 1, title = "Bihar", conditionAnswers = "a=1,b=0")

    @Test fun sameAnswersMatchIgnoringIdTimeAndConditionOrder() {
        val again = profile.copy(id = 0, timestamp = 999)
        assertEquals(session, findDuplicateSession(listOf(session to profile), again, "b=0,a=1"))
    }

    // switching the app language must not create a second saved search for the same answers.
    @Test fun languageDoesNotMakeANewSearch() {
        val hindi = profile.copy(id = 0, timestamp = 999, preferredLanguage = Language.HINDI)
        assertEquals(session, findDuplicateSession(listOf(session to profile), hindi, "a=1,b=0"))
    }

    @Test fun differentFormAnswersAreNotDuplicates() {
        assertNull(findDuplicateSession(listOf(session to profile), profile.copy(age = 35), "a=1,b=0"))
    }

    @Test fun differentConditionAnswersAreNotDuplicates() {
        assertNull(findDuplicateSession(listOf(session to profile), profile, "a=0,b=0"))
        assertNull(findDuplicateSession(emptyList(), profile, ""))
    }
}
