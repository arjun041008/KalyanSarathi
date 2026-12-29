/** Tests which text a chat answer shows and reads aloud when part of it came from the internet. */
package com.example.kalyansarathi.viewmodel

import com.example.kalyansarathi.rag.WebAnswer
import com.example.kalyansarathi.rag.WebSource
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatItemTextTest {
    private val web = WebAnswer("The next one is due in March.", listOf(WebSource("PIB", "https://pib.gov.in/x")))

    @Test fun answerWithoutInternetTextIsUnchanged() {
        assertEquals("Not found.", ChatItem(false, "Not found.").fullText())
    }

    @Test fun internetTextFollowsTheCheckedAnswerWithoutLabelOrSources() {
        // citesScheme alone decides: a reopened answer keeps its text even if the cited scheme no longer exists.
        val item = ChatItem(false, "It gives ₹6,000 a year.", web = web, citesScheme = true)
        assertEquals("It gives ₹6,000 a year.\n\nThe next one is due in March.", item.fullText())
    }

    @Test fun notFoundLineIsLeftOutWhenTheInternetAnswered() {
        assertEquals("The next one is due in March.", ChatItem(false, "I could not find this.", web = web).fullText())
    }
}
