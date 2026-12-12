package org.vaachak.reader.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.vaachak.study.core.vault.InkPage
import org.vaachak.study.core.vault.InkPoint
import org.vaachak.study.core.vault.InkHistory
import org.vaachak.study.core.vault.InkStroke
import org.vaachak.study.core.vault.InkTool
import org.vaachak.study.core.vault.InkWidth

class InkInputPolicyTest {
    @Test fun cancelledGestureDoesNotChangeSavedPage() {
        val before = InkPage()
        val gesture = InkGesture(before, InkOptions(), InkPoint(100f, 100f, 0.2f))
        gesture.move(InkPoint(900f, 100f, 0.8f))
        assertEquals(2, gesture.page.pointCount)
        assertEquals(0, before.pointCount)
        val history = InkHistory(before)
        assertFalse(history.canUndo)
        history.commit(gesture.page)
        assertEquals(before, history.undo())
    }

    @Test fun erasingGestureAndPan() {
        val initial = InkPage(strokes = listOf(InkStroke(InkTool.HIGHLIGHTER, InkWidth.MEDIUM,
            listOf(InkPoint(100f, 300f, 0.5f), InkPoint(900f, 300f, 0.5f)))))
        val erase = InkGesture(initial, InkOptions(tool = CanvasTool.ERASER), InkPoint(500f, 100f, 0.5f))
        erase.move(InkPoint(500f, 600f, 0.5f))
        assertEquals(2, erase.page.strokes.size)
        val pan = InkGesture(initial, InkOptions(tool = CanvasTool.PAN), InkPoint(100f, 100f, 0.5f))
        pan.move(InkPoint(300f, 600f, 0.5f))
        assertEquals(initial, pan.page)
    }

    @Test fun viewportRoundTripAndBounds() {
        val view = InkViewport()
        view.resize(500, 700, 1)
        assertEquals(InkPoint(500f, 700f, 0.5f), view.point(250f, 350f, Float.NaN))
        assertNull(view.point(-1f, 0f, 1f))
        assertEquals(InkPoint(0f, 0f, 1f), view.point(-1f, -1f, 2f, clamp = true))
        view.resize(500, 700, 2)
        view.pan(10000f, 10000f)
        assertEquals(0f, view.left, 0f)
        assertEquals(0f, view.top, 0f)
        view.pan(-10000f, -10000f)
        assertEquals(-500f, view.left, 0f)
        assertEquals(-700f, view.top, 0f)
        assertEquals(InkPoint(1000f, 1400f, 0.5f), view.point(500f, 700f, 0.5f))
        view.resize(1000, 700, 1)
        assertNull(view.point(0f, 0f, 0.5f))
        assertEquals(InkPoint(500f, 700f, 0.5f), view.point(500f, 350f, 0.5f))
    }
}
