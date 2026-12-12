package org.vaachak.study.core.vault

/** Physical source dimensions, authenticated inside the ink payload, not screen pixels. */
data class InkPdfGeometry(val sourceWidth: Int, val sourceHeight: Int) {
    init {
        require(sourceWidth > 0 && sourceHeight > 0) { "Invalid PDF geometry" }
    }
    private val scale = minOf(InkLimits.WIDTH / sourceWidth, InkLimits.HEIGHT / sourceHeight)
    val width = sourceWidth * scale
    val height = sourceHeight * scale
    val left = (InkLimits.WIDTH - width) / 2f
    val top = (InkLimits.HEIGHT - height) / 2f
    val right = minOf(InkLimits.WIDTH, left + width)
    val bottom = minOf(InkLimits.HEIGHT, top + height)
    init { require(width >= 1f && height >= 1f) { "Unsupported PDF geometry" } }

    fun contains(point: InkPoint) = point.x in left..right && point.y in top..bottom
}
