package org.vaachak.reader.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.vaachak.study.core.vault.InkPdfGeometry
import org.vaachak.study.core.vault.InkPoint

class InkPdfViewportTest {
    @Test fun landscapeSourceStaysAlignedAcrossZoomAndResize() {
        val view = InkViewport()
        view.pdf = InkPdfGeometry(1400, 700)
        view.resize(500, 700, 1)
        assertNull(view.point(250f, 10f, 0.5f))
        assertEquals(InkPoint(500f, 700f, 0.5f), view.point(250f, 350f, 0.5f))
        assertEquals(InkPoint(500f, 450f, 0.5f), view.point(250f, 10f, 0.5f, clamp = true))
        view.resize(1000, 700, 2)
        view.pan(-200f, -200f)
        val x = view.left + 500f * view.scale
        val y = view.top + 700f * view.scale
        assertEquals(InkPoint(500f, 700f, 0.5f), view.point(x, y, 0.5f))
    }
}
