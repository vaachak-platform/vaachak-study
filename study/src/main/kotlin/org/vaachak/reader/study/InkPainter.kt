package org.vaachak.reader.study

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import org.vaachak.study.core.vault.InkLimits
import org.vaachak.study.core.vault.InkPage
import org.vaachak.study.core.vault.InkPaper
import org.vaachak.study.core.vault.InkStroke
import org.vaachak.study.core.vault.InkTool

internal class InkPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    fun draw(canvas: Canvas, page: InkPage, background: Int, foreground: Int) {
        canvas.clipRect(0f, 0f, InkLimits.WIDTH, InkLimits.HEIGHT)
        canvas.drawColor(background)
        paint.color = foreground
        if (page.paper == InkPaper.RULED) rules(canvas)
        page.strokes.forEach { stroke(canvas, it) }
    }

    private fun rules(canvas: Canvas) {
        paint.alpha = RULE_ALPHA
        paint.strokeWidth = RULE_WIDTH
        for (y in RULE_SPACING until InkLimits.HEIGHT.toInt() step RULE_SPACING) {
            canvas.drawLine(0f, y.toFloat(), InkLimits.WIDTH, y.toFloat(), paint)
        }
    }

    private fun stroke(canvas: Canvas, stroke: InkStroke) {
        paint.alpha = if (stroke.tool == InkTool.HIGHLIGHTER) MARKER_ALPHA else OPAQUE
        paint.style = Paint.Style.FILL
        val first = stroke.points.first()
        if (stroke.points.size == 1) {
            canvas.drawCircle(first.x, first.y, stroke.diameter(first.pressure) / 2f, paint)
        } else if (stroke.tool == InkTool.HIGHLIGHTER) {
            val path = Path().apply {
                moveTo(first.x, first.y)
                stroke.points.drop(1).forEach { lineTo(it.x, it.y) }
            }
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke.diameter(first.pressure)
            canvas.drawPath(path, paint)
            paint.style = Paint.Style.FILL
        } else {
            stroke.points.zipWithNext().forEach { (a, b) ->
                paint.strokeWidth = stroke.diameter((a.pressure + b.pressure) / 2f)
                canvas.drawLine(a.x, a.y, b.x, b.y, paint)
            }
        }
    }

    private companion object {
        const val RULE_ALPHA = 45
        const val RULE_WIDTH = 1f
        const val RULE_SPACING = 70
        const val MARKER_ALPHA = 80
        const val OPAQUE = 255
    }
}
