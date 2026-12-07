package org.vaachak.study.core

import org.junit.Assert.assertThrows
import org.junit.Test

class PdfProbeReplyTest {
    private val valid = PdfProbeReply(PdfProbeProtocol.OK, 12, 2, 3, false, false)

    @Test fun isolatedValidReply() {
        valid.requireIsolation(1, 1)
        valid.requireValidPdf()
    }

    @Test fun rejectsSameProcessOrPermissionViolations() {
        for (reply in listOf(valid.copy(workerUid = 1), valid.copy(workerPid = 1),
            valid.copy(workerUid = -1), valid.copy(privateReadable = true), valid.copy(internetGranted = true))) {
            assertThrows(ImportFailure::class.java) { reply.requireIsolation(1, 1) }
        }
    }

    @Test fun rejectsMalformedReplyAndLockedInput() {
        for (reply in listOf(valid.copy(pages = 0), valid.copy(status = -1),
            valid.copy(status = PdfProbeProtocol.INVALID))) {
            assertThrows(ImportFailure::class.java) { reply.requireIsolation(1, 1) }
        }
        val locked = valid.copy(status = PdfProbeProtocol.LOCKED, pages = 0)
        locked.requireIsolation(1, 1)
        assertThrows(ImportFailure::class.java) { locked.requireValidPdf() }
    }
}
