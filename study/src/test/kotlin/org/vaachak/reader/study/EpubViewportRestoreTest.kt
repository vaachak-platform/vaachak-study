package org.vaachak.reader.study

import org.junit.Assert.assertEquals
import org.junit.Test

class EpubViewportRestoreTest {
    @Test fun waitsForGeometryAndActualPosition() {
        val restore = EpubViewportRestore(0.75)
        repeat(5) { assertEquals(EpubRestoreAction.Wait, restore.observe(viewport(0))) }
        repeat(2) { assertEquals(EpubRestoreAction.Wait, restore.observe(viewport(1000))) }
        assertEquals(EpubRestoreAction.Scroll(750), restore.observe(viewport(1000)))
        assertEquals(EpubRestoreAction.Wait, restore.observe(viewport(1000, 750)))
        assertEquals(EpubRestoreAction.Ready, restore.observe(viewport(1000, 750)))
    }

    @Test fun reflowRestartsGeometryAndPositionChecks() {
        val restore = EpubViewportRestore(0.75)
        repeat(3) { restore.observe(viewport(1000)) }
        restore.observe(viewport(1000, 750))
        repeat(2) { assertEquals(EpubRestoreAction.Wait, restore.observe(viewport(2000, 750))) }
        assertEquals(EpubRestoreAction.Scroll(1500), restore.observe(viewport(2000, 750)))
        assertEquals(EpubRestoreAction.Wait, restore.observe(viewport(2000, 1500)))
        assertEquals(EpubRestoreAction.Ready, restore.observe(viewport(2000, 1500)))
    }

    @Test fun zeroRangeAndClampedPositionFailWithinBound() {
        listOf(viewport(0), viewport(1000, 200)).forEach { sample ->
            val restore = EpubViewportRestore(0.75)
            repeat(119) { check(restore.observe(sample) !in setOf(EpubRestoreAction.Ready, EpubRestoreAction.Failed)) }
            assertEquals(EpubRestoreAction.Failed, restore.observe(sample))
        }
    }

    @Test fun invalidSizeAndPixelRoundingAreHandled() {
        val restore = EpubViewportRestore(0.75)
        repeat(5) { assertEquals(EpubRestoreAction.Wait, restore.observe(EpubViewport(0, 0, 1000, 750))) }
        repeat(3) { assertEquals(EpubRestoreAction.Wait, restore.observe(viewport(3, 2))) }
        assertEquals(EpubRestoreAction.Ready, restore.observe(viewport(3, 2)))
    }

    private fun viewport(range: Int, offset: Int = 0) = EpubViewport(800, 1200, range, offset)
}
