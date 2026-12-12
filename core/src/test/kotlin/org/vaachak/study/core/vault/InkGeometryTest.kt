package org.vaachak.study.core.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertSame
import org.junit.Assert.fail
import org.junit.Test

class InkGeometryTest {
    private fun p(x: Float, y: Float = 300f, pressure: Float = 0.5f) = InkPoint(x, y, pressure)
    private fun line(y: Float = 300f, tool: InkTool = InkTool.PEN) =
        InkStroke(tool, InkWidth.MEDIUM, listOf(p(100f, y, 0.2f), p(900f, y, 0.8f)))

    @Test fun partialErasurePreservesEndsAndPressure() {
        val original = InkPage(strokes = listOf(line()))
        val erased = InkEraserGeometry.erase(original, p(500f), p(500f), InkEraser.MEDIUM)
        assertEquals(2, erased.strokes.size)
        val left = erased.strokes.first().points
        val right = erased.strokes.last().points
        assertEquals(original.strokes.first().points.first(), left.first())
        assertEquals(original.strokes.first().points.last(), right.last())
        assertTrue(left.last().x in 470f..478f && right.first().x in 522f..530f)
        assertTrue(left.last().pressure in 0.4f..0.5f && right.first().pressure in 0.5f..0.6f)
        assertEquals(InkWidth.MEDIUM, erased.strokes.first().width)
        assertEquals(InkTool.PEN, erased.strokes.last().tool)
        assertEquals(InkPaper.RULED, erased.paper)
    }

    @Test fun sweptEraserHitsMultipleStrokesAndKeepsUnrelatedInk() {
        val original = InkPage(strokes = listOf(line(300f), line(600f, InkTool.HIGHLIGHTER), line(900f)))
        val result = InkEraserGeometry.erase(original, p(500f, 100f), p(500f, 750f), InkEraser.THIN)
        assertEquals(5, result.strokes.size)
        assertEquals(original.strokes.last(), result.strokes.last())
        assertEquals(InkTool.HIGHLIGHTER, result.strokes[2].tool)
        assertEquals(InkTool.HIGHLIGHTER, result.strokes[3].tool)
    }

    @Test fun noHitAndDotRemoval() {
        val dot = InkStroke(InkTool.PEN, InkWidth.THIN, listOf(p(500f)))
        val page = InkPage(strokes = listOf(dot))
        assertSame(page, InkEraserGeometry.erase(page, p(500f, 500f), p(500f, 500f), InkEraser.THICK))
        assertTrue(InkEraserGeometry.erase(page, p(500f), p(500f), InkEraser.THIN).strokes.isEmpty())
    }

    @Test fun undoRedoNoOpAndBranch() {
        val initial = InkPage(strokes = listOf(line()))
        val history = InkHistory(initial)
        history.commit(initial)
        assertFalse(history.canUndo)
        val after = InkEraserGeometry.erase(initial, p(500f), p(500f), InkEraser.THICK)
        history.commit(after)
        assertEquals(initial, history.undo())
        assertEquals(after, history.redo())
        history.undo()
        history.commit(initial.withPaper(InkPaper.BLANK))
        assertFalse(history.canRedo)
        assertEquals(initial, history.undo())
    }

    @Test fun fragmentOverflowFailsWithoutChangingOriginal() {
        val page = InkPage(strokes = List(InkLimits.MAX_STROKES) { line() })
        rejects { InkEraserGeometry.erase(page, p(500f), p(500f), InkEraser.THIN) }
        assertEquals(InkLimits.MAX_STROKES, page.strokes.size)
        assertEquals(2 * InkLimits.MAX_STROKES, page.pointCount)
    }

    @Test fun historyIsBounded() {
        val history = InkHistory(InkPage())
        repeat(InkLimits.HISTORY + 5) { index ->
            history.commit(InkPage(strokes = listOf(InkStroke(InkTool.PEN, InkWidth.THIN, listOf(p(index.toFloat()))))))
        }
        repeat(InkLimits.HISTORY) { assertTrue(history.canUndo); history.undo() }
        assertFalse(history.canUndo)
        repeat(InkLimits.HISTORY) { assertTrue(history.canRedo); history.redo() }
        assertFalse(history.canRedo)
    }

    private fun rejects(action: () -> Unit) {
        try { action(); fail("Expected invalid input") } catch (_: IllegalArgumentException) { }
    }
}
