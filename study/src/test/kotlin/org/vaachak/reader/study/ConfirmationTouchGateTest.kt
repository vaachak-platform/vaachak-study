package org.vaachak.reader.study

import org.junit.Assert.assertEquals
import org.junit.Test

class ConfirmationTouchGateTest {
    @Test fun cleanGestureIsForwarded() {
        val gate = ConfirmationTouchGate()
        assertEquals(ConfirmationTouch.FORWARD, gate.next(starts = true, ends = false, obscured = false))
        assertEquals(ConfirmationTouch.FORWARD, gate.next(starts = false, ends = false, obscured = false))
        assertEquals(ConfirmationTouch.FORWARD, gate.next(starts = false, ends = true, obscured = false))
    }

    @Test fun obscuredDownBlocksEntireGestureEvenAfterOverlayDisappears() {
        val gate = ConfirmationTouchGate()
        assertEquals(ConfirmationTouch.BLOCK, gate.next(starts = true, ends = false, obscured = true))
        assertEquals(ConfirmationTouch.BLOCK, gate.next(starts = false, ends = false, obscured = false))
        assertEquals(ConfirmationTouch.BLOCK, gate.next(starts = false, ends = true, obscured = false))
        assertEquals(ConfirmationTouch.FORWARD, gate.next(starts = true, ends = false, obscured = false))
    }

    @Test fun overlayDuringGestureCancelsOnceAndBlocksRemainder() {
        val gate = ConfirmationTouchGate()
        assertEquals(ConfirmationTouch.FORWARD, gate.next(starts = true, ends = false, obscured = false))
        assertEquals(ConfirmationTouch.CANCEL, gate.next(starts = false, ends = false, obscured = true))
        assertEquals(ConfirmationTouch.BLOCK, gate.next(starts = false, ends = false, obscured = true))
        assertEquals(ConfirmationTouch.BLOCK, gate.next(starts = false, ends = true, obscured = false))
        assertEquals(ConfirmationTouch.FORWARD, gate.next(starts = true, ends = false, obscured = false))
    }

    @Test fun obscuredUpCancelsInsteadOfConfirming() {
        val gate = ConfirmationTouchGate()
        assertEquals(ConfirmationTouch.FORWARD, gate.next(starts = true, ends = false, obscured = false))
        assertEquals(ConfirmationTouch.CANCEL, gate.next(starts = false, ends = true, obscured = true))
        assertEquals(ConfirmationTouch.BLOCK, gate.next(starts = false, ends = true, obscured = false))
    }

    @Test fun completedOrCancelledGestureCannotBeCancelledAgain() {
        val gate = ConfirmationTouchGate()
        gate.next(starts = true, ends = false, obscured = false)
        gate.next(starts = false, ends = true, obscured = false)
        assertEquals(ConfirmationTouch.BLOCK, gate.next(starts = false, ends = false, obscured = true))
    }
}
