package org.vaachak.reader.study

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import org.vaachak.study.core.vault.InkLimits
import org.vaachak.study.core.vault.InkPage
import org.vaachak.study.core.vault.InkRenderer

internal class InkPainter {
    private val renderer = InkRenderer()
    private val rasterPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun draw(canvas: Canvas, page: InkPage, foreground: Int, bitmap: Bitmap?) {
        canvas.clipRect(0f, 0f, InkLimits.WIDTH, InkLimits.HEIGHT)
        val pdf = page.pdf
        if (pdf != null) {
            val bounds = RectF(pdf.left, pdf.top, pdf.right, pdf.bottom)
            canvas.clipRect(bounds)
            bitmap?.let { canvas.drawBitmap(it, null, bounds, rasterPaint) }
        }
        val color = if (bitmap != null) android.graphics.Color.BLACK else foreground
        renderer.draw(canvas, page, color, showRules = true)
    }
}
