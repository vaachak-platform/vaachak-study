package org.vaachak.study.core

import kotlin.math.floor
import kotlin.math.min

internal data class PdfRasterSpec(val page: Int, val width: Int, val height: Int) {
    init {
        require(page >= 0 && width in 1..MAX_EDGE && height in 1..MAX_EDGE)
    }

    val bytes: Int get() = width * height * BYTES_PER_PIXEL

    fun fit(sourceWidth: Int, sourceHeight: Int): PdfRasterInfo {
        require(sourceWidth > 0 && sourceHeight > 0)
        val scale = min(width.toDouble() / sourceWidth, height.toDouble() / sourceHeight)
        return PdfRasterInfo(page, sourceWidth, sourceHeight,
            floor(sourceWidth * scale).toInt().coerceIn(1, width),
            floor(sourceHeight * scale).toInt().coerceIn(1, height))
    }

    companion object {
        const val MAX_EDGE = 2048
        const val BYTES_PER_PIXEL = 4
    }
}

internal data class PdfRasterInfo(
    val page: Int,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val width: Int,
    val height: Int,
) {
    fun requireMatches(spec: PdfRasterSpec, count: Int) {
        ensureImport(page in 0 until count && page == spec.page && sourceWidth > 0 && sourceHeight > 0,
            "Invalid PDF page response.")
        ensureImport(this == spec.fit(sourceWidth, sourceHeight), "Invalid PDF raster geometry.")
    }

    val bytes: Int get() = width * height * PdfRasterSpec.BYTES_PER_PIXEL
}

internal fun restoredPdfPage(position: String?, pageCount: Int): Int {
    require(pageCount > 0)
    val encoded = when {
        position == null -> null
        position.startsWith("pdf:v1:") -> position.removePrefix("pdf:v1:")
        position.startsWith("page:") -> position.removePrefix("page:")
        else -> null
    }
    val page = encoded?.takeIf { it.isNotEmpty() && it.all { digit -> digit in '0'..'9' } }?.toIntOrNull()
    return page?.takeIf { it in 0 until pageCount } ?: 0
}
