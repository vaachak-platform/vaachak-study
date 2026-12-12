package org.vaachak.study.core.vault

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import java.io.ByteArrayOutputStream

/** Fixed bounded bitmap; no PDF pixels, paper rules, title, caption or metadata. No staging file. */
internal object InkPng {
    private const val PNG_QUALITY = 100
    private const val MAX_BYTES = 6 * 1024 * 1024

    fun encode(page: InkPage): ByteArray {
        val bitmap = Bitmap.createBitmap(InkLimits.WIDTH.toInt(), InkLimits.HEIGHT.toInt(), Bitmap.Config.ARGB_8888)
        val buffer = WipeBuffer()
        try {
            bitmap.eraseColor(Color.WHITE)
            InkRenderer().draw(Canvas(bitmap), page, Color.BLACK, showRules = false)
            check(bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, buffer)) { "PNG encoding failed" }
            check(buffer.size() in 1..MAX_BYTES) { "PNG exceeds limit" }
            return buffer.toByteArray()
        } finally {
            bitmap.eraseColor(Color.WHITE)
            bitmap.recycle()
            buffer.wipe()
        }
    }

    private class WipeBuffer : ByteArrayOutputStream() {
        fun wipe() { buf.fill(0); reset() }
    }
}
