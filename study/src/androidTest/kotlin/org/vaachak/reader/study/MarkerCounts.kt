package org.vaachak.reader.study

import android.graphics.Bitmap
import android.graphics.Color

internal data class MarkerCounts(val red: Int, val green: Int, val blue: Int) {
    companion object {
        private const val STEP = 5
        private const val HIGH = 220
        private const val LOW = 40

        fun scan(bitmap: Bitmap): MarkerCounts {
            var red = 0
            var green = 0
            var blue = 0
            for (y in STEP until bitmap.height - STEP step STEP) {
                for (x in STEP until bitmap.width - STEP step STEP) {
                    val pixel = bitmap.getPixel(x, y)
                    val r = Color.red(pixel)
                    val g = Color.green(pixel)
                    val b = Color.blue(pixel)
                    if (r > HIGH && g < LOW && b < LOW) red++
                    if (g > HIGH && r < LOW && b < LOW) green++
                    if (b > HIGH && r < LOW && g < LOW) blue++
                }
            }
            return MarkerCounts(red, green, blue)
        }
    }
}
