/** Tests that each known failure cause maps to its own error message. */
package com.example.kalyansarathi.ui

import com.example.kalyansarathi.R
import com.example.kalyansarathi.network.ErrorReason
import com.example.kalyansarathi.viewmodel.FailureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** Each known AI error cause has its own message; unknown causes fall back to the general text. */
class ErrorLabelsTest {
    @Test fun specificReasonsHaveTheirOwnMessage() {
        assertEquals(R.string.error_busy, errorMessageRes(FailureKind.SERVICE, ErrorReason.BUSY))
        assertEquals(R.string.error_timeout, errorMessageRes(FailureKind.SERVICE, ErrorReason.TIMEOUT))
        assertEquals(R.string.error_server, errorMessageRes(FailureKind.SERVICE, ErrorReason.SERVER))
        assertEquals(R.string.error_offline, errorMessageRes(FailureKind.OFFLINE, ErrorReason.OFFLINE))
        ErrorReason.entries.filter { it != ErrorReason.OTHER }.forEach { assertNotNull(it.name, it.messageRes()) }
    }

    @Test fun unknownReasonFallsBackToTheKind() {
        assertEquals(R.string.error_service, errorMessageRes(FailureKind.SERVICE, ErrorReason.OTHER))
        assertEquals(R.string.error_service, errorMessageRes(FailureKind.SERVICE, null))
        assertEquals(R.string.error_offline, errorMessageRes(FailureKind.OFFLINE, null))
    }
}
