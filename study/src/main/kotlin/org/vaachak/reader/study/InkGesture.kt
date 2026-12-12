package org.vaachak.reader.study

import org.vaachak.study.core.vault.InkEraser
import org.vaachak.study.core.vault.InkEraserGeometry
import org.vaachak.study.core.vault.InkLimits
import org.vaachak.study.core.vault.InkPage
import org.vaachak.study.core.vault.InkPoint
import org.vaachak.study.core.vault.InkStroke
import org.vaachak.study.core.vault.InkTool
import org.vaachak.study.core.vault.InkWidth

internal enum class CanvasTool { PEN, HIGHLIGHTER, ERASER, PAN }
internal class InkOptions(
    val tool: CanvasTool = CanvasTool.PEN,
    val width: InkWidth = InkWidth.MEDIUM,
    val eraser: InkEraser = InkEraser.MEDIUM,
    val finger: Boolean = false,
    val zoom: Int = 1,
)

/** A failed or cancelled gesture cannot publish a partial result. */
internal class InkGesture(private val before: InkPage, private val options: InkOptions, start: InkPoint) {
    private val points = ArrayList<InkPoint>()
    private var previous = start
    var page = before
        private set
    init { move(start) }

    fun move(point: InkPoint) {
        when (options.tool) {
            CanvasTool.PAN -> Unit
            CanvasTool.ERASER -> page = InkEraserGeometry.erase(page, previous, point, options.eraser)
            CanvasTool.PEN, CanvasTool.HIGHLIGHTER -> add(point)
        }
        previous = point
    }

    private fun add(point: InkPoint) {
        if (points.lastOrNull() == point) return
        require(before.pointCount + points.size < InkLimits.MAX_POINTS) { "Ink page capacity reached" }
        points.add(point)
        val tool = if (options.tool == CanvasTool.PEN) InkTool.PEN else InkTool.HIGHLIGHTER
        page = before.append(InkStroke(tool, options.width, points))
    }
}
