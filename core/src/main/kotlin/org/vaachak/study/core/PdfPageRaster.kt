package org.vaachak.study.core

import android.graphics.Bitmap
import java.nio.ByteBuffer

/** Detached, bounded raster. No Binder handle, file descriptor or native renderer escapes the exchange. */
class PdfPageRaster internal constructor(
    val pageCount: Int,
    private val info: PdfRasterInfo,
    private val pixels: ByteArray,
) {
    val pageIndex: Int get() = info.page
    val sourceWidth: Int get() = info.sourceWidth
    val sourceHeight: Int get() = info.sourceHeight
    val width: Int get() = info.width
    val height: Int get() = info.height

    /** Caller owns the returned bitmap and must release it when no longer displayed. */
    fun toBitmap(): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        var complete = false
        try {
            check(bitmap.rowBytes == width * PdfRasterSpec.BYTES_PER_PIXEL)
            bitmap.copyPixelsFromBuffer(ByteBuffer.wrap(pixels))
            complete = true
            return bitmap
        } finally {
            if (!complete) bitmap.recycle()
        }
    }
}
