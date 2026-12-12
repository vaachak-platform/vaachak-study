package org.vaachak.study.core.vault

import java.util.Collections

/** Canonical paper coordinates; not screen pixels. No content-bearing toString. */
object InkLimits {
    const val WIDTH = 1000f
    const val HEIGHT = 1400f
    const val MAX_STROKES = 256
    const val MAX_POINTS = 6000
    const val HISTORY = 20
}

enum class InkPaper { BLANK, RULED }
enum class InkTool { PEN, HIGHLIGHTER }
private const val THIN_PEN_UNITS = 2f
private const val MEDIUM_PEN_UNITS = 4f
private const val THICK_PEN_UNITS = 8f
private const val THIN_ERASER_RADIUS = 12f
private const val MEDIUM_ERASER_RADIUS = 24f
private const val THICK_ERASER_RADIUS = 48f

enum class InkWidth(val units: Float) { THIN(THIN_PEN_UNITS), MEDIUM(MEDIUM_PEN_UNITS), THICK(THICK_PEN_UNITS) }
enum class InkEraser(val radius: Float) {
    THIN(THIN_ERASER_RADIUS), MEDIUM(MEDIUM_ERASER_RADIUS), THICK(THICK_ERASER_RADIUS),
}

data class InkPoint(val x: Float, val y: Float, val pressure: Float) {
    init {
        require(x in 0f..InkLimits.WIDTH && y in 0f..InkLimits.HEIGHT && pressure in 0f..1f) {
            "Invalid ink point"
        }
    }
    override fun toString() = "InkPoint(redacted)"
}

private const val PRESSURE_BASE = 0.5f
private const val MARKER_MULTIPLIER = 3f

class InkStroke(val tool: InkTool, val width: InkWidth, points: List<InkPoint>) {
    init { require(points.size in 1..InkLimits.MAX_POINTS) { "Invalid ink stroke size" } }
    val points: List<InkPoint> = Collections.unmodifiableList(ArrayList(points))
    fun diameter(pressure: Float): Float = when (tool) {
        InkTool.PEN -> width.units * (PRESSURE_BASE + pressure)
        InkTool.HIGHLIGHTER -> width.units * MARKER_MULTIPLIER
    }
    override fun equals(other: Any?) = other is InkStroke && tool == other.tool &&
        width == other.width && points == other.points
    override fun hashCode() = 31 * (31 * tool.hashCode() + width.hashCode()) + points.hashCode()
    override fun toString() = "InkStroke(redacted)"
}

class InkPage(val paper: InkPaper = InkPaper.RULED, strokes: List<InkStroke> = emptyList(),
              val pdf: InkPdfGeometry? = null) {
    init {
        require(strokes.size <= InkLimits.MAX_STROKES && strokes.sumOf { it.points.size } <= InkLimits.MAX_POINTS) {
            "Ink page capacity reached"
        }
    }
    init {
        if (pdf != null) {
            require(paper == InkPaper.BLANK && strokes.all { stroke -> stroke.points.all(pdf::contains) }) {
                "Ink outside PDF page"
            }
        }
    }
    val strokes: List<InkStroke> = Collections.unmodifiableList(ArrayList(strokes))
    val pointCount = this.strokes.sumOf { it.points.size }
    fun append(stroke: InkStroke) = withStrokes(strokes + stroke)
    internal fun withStrokes(value: List<InkStroke>) = InkPage(paper, value, pdf)
    fun withPaper(value: InkPaper) = InkPage(value, strokes, pdf)
    override fun equals(other: Any?): Boolean {
        if (other !is InkPage) return false
        return paper == other.paper && strokes == other.strokes && pdf == other.pdf
    }
    override fun hashCode() = 31 * (31 * paper.hashCode() + strokes.hashCode()) + (pdf?.hashCode() ?: 0)
    override fun toString() = "InkPage(redacted)"
}
