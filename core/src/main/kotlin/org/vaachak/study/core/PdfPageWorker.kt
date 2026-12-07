package org.vaachak.study.core

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.Bundle
import android.os.SharedMemory
import android.system.OsConstants

internal data class PdfRenderRequest(val spec: PdfRasterSpec, val memory: SharedMemory)

/** SharedMemory is allocated by the host; the worker only receives the bounded raster region. */
internal object PdfPageWorker {
    fun render(renderer: PdfRenderer, request: PdfRenderRequest): PdfRasterInfo? {
        if (request.spec.page !in 0 until renderer.pageCount || request.memory.size != request.spec.bytes) return null
        return renderer.openPage(request.spec.page).use { page ->
            val info = request.spec.fit(page.width, page.height)
            renderPage(page, info, request.memory)
            info
        }
    }

    private fun renderPage(page: PdfRenderer.Page, info: PdfRasterInfo, memory: SharedMemory) {
        val bitmap = Bitmap.createBitmap(info.width, info.height, Bitmap.Config.ARGB_8888)
        try {
            check(bitmap.rowBytes == info.width * PdfRasterSpec.BYTES_PER_PIXEL)
            bitmap.eraseColor(Color.WHITE)
            val matrix = Matrix().apply {
                setScale(info.width.toFloat() / page.width, info.height.toFloat() / page.height)
            }
            page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            copyRaster(bitmap, memory)
            ensureImport(memory.setProtect(OsConstants.PROT_READ), "Could not seal PDF raster.")
        } finally {
            bitmap.recycle()
        }
    }

    private fun copyRaster(bitmap: Bitmap, memory: SharedMemory) {
        val buffer = memory.mapReadWrite()
        try {
            bitmap.copyPixelsToBuffer(buffer)
        } finally {
            SharedMemory.unmap(buffer)
        }
    }
}

// API 30–32 use the original Parcelable overload; caller supplies only SharedMemory.
@Suppress("DEPRECATION")
internal fun renderMemory(data: Bundle): SharedMemory? = data.getParcelable(PdfProbeProtocol.RASTER_MEMORY)

internal fun Bundle.putRasterInfo(info: PdfRasterInfo) {
    putInt(PdfProbeProtocol.PAGE, info.page)
    putInt(PdfProbeProtocol.SOURCE_WIDTH, info.sourceWidth)
    putInt(PdfProbeProtocol.SOURCE_HEIGHT, info.sourceHeight)
    putInt(PdfProbeProtocol.WIDTH, info.width)
    putInt(PdfProbeProtocol.HEIGHT, info.height)
}

internal fun Bundle.rasterInfo(): PdfRasterInfo = PdfRasterInfo(
    getInt(PdfProbeProtocol.PAGE, -1), getInt(PdfProbeProtocol.SOURCE_WIDTH),
    getInt(PdfProbeProtocol.SOURCE_HEIGHT), getInt(PdfProbeProtocol.WIDTH), getInt(PdfProbeProtocol.HEIGHT),
)

internal fun Bundle.rasterSpec(): PdfRasterSpec = PdfRasterSpec(
    getInt(PdfProbeProtocol.PAGE, -1), getInt(PdfProbeProtocol.WIDTH), getInt(PdfProbeProtocol.HEIGHT),
)

internal fun decodeRenderRequest(data: Bundle, memory: SharedMemory): PdfRenderRequest? = try {
    PdfRenderRequest(data.rasterSpec(), memory)
} catch (_: IllegalArgumentException) {
    null
}
