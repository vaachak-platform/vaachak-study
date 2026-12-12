package org.vaachak.reader.study

import org.vaachak.study.core.vault.InkLimits
import org.vaachak.study.core.vault.InkPoint

/** Fit a fixed paper rectangle; pan only inside the zoomed extent. */
internal const val FALLBACK_PRESSURE = 0.5f

internal class InkViewport {
    var scale = 1f
        private set
    var left = 0f
        private set
    var top = 0f
        private set
    private var width = 0f
    private var height = 0f

    fun resize(w: Int, h: Int, zoom: Int) {
        width = w.toFloat()
        height = h.toFloat()
        scale = minOf(width / InkLimits.WIDTH, height / InkLimits.HEIGHT) * zoom
        left = (width - InkLimits.WIDTH * scale) / 2f
        top = (height - InkLimits.HEIGHT * scale) / 2f
    }

    fun pan(dx: Float, dy: Float) {
        val x = width - InkLimits.WIDTH * scale
        val y = height - InkLimits.HEIGHT * scale
        left = if (x >= 0) x / 2 else (left + dx).coerceIn(x, 0f)
        top = if (y >= 0) y / 2 else (top + dy).coerceIn(y, 0f)
    }

    fun point(x: Float, y: Float, pressure: Float, clamp: Boolean = false): InkPoint? {
        if (scale <= 0f || !x.isFinite() || !y.isFinite()) return null
        val px = (x - left) / scale
        val py = (y - top) / scale
        val inside = px in 0f..InkLimits.WIDTH && py in 0f..InkLimits.HEIGHT
        return if (!clamp && !inside) null else InkPoint(
            px.coerceIn(0f, InkLimits.WIDTH), py.coerceIn(0f, InkLimits.HEIGHT),
            if (pressure.isFinite()) pressure.coerceIn(0f, 1f) else FALLBACK_PRESSURE,
        )
    }
}
