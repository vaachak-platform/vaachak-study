package org.vaachak.reader.study

import kotlin.math.abs
import kotlin.math.roundToInt

private const val MAX_SAMPLES = 120
private const val STABLE_GEOMETRY_SAMPLES = 3
private const val STABLE_POSITION_SAMPLES = 2
private const val POSITION_TOLERANCE = 0.01

internal data class EpubViewport(val width: Int, val height: Int, val range: Int, val offset: Int) {
    val fraction: Double get() = if (range <= 0) 0.0 else (offset.toDouble() / range).coerceIn(0.0, 1.0)
    fun sameGeometry(other: EpubViewport?) = other != null && width == other.width &&
        height == other.height && range == other.range
}

internal sealed interface EpubRestoreAction {
    data object Wait : EpubRestoreAction
    data class Scroll(val offset: Int) : EpubRestoreAction
    data object Ready : EpubRestoreAction
    data object Failed : EpubRestoreAction
}

/** Bounded native restoration. A transient zero range must never become a saved reading position. */
internal class EpubViewportRestore(private val progression: Double) {
    private var previous: EpubViewport? = null
    private var samples = 0
    private var geometrySamples = 0
    private var positionSamples = 0
    init { require(progression > 0.0 && progression <= 1.0) }

    fun observe(viewport: EpubViewport): EpubRestoreAction {
        samples++
        if (samples >= MAX_SAMPLES) return EpubRestoreAction.Failed
        if (!viewport.sameGeometry(previous)) {
            geometrySamples = 0
            positionSamples = 0
        }
        previous = viewport
        geometrySamples++
        val validGeometry = viewport.width > 0 && viewport.height > 0 && viewport.range > 0
        return if (!validGeometry || geometrySamples < STABLE_GEOMETRY_SAMPLES) {
            EpubRestoreAction.Wait
        } else position(viewport)
    }

    private fun position(viewport: EpubViewport): EpubRestoreAction {
        val desired = (viewport.range * progression).roundToInt()
        val tolerance = maxOf(1, (viewport.range * POSITION_TOLERANCE).roundToInt())
        return if (abs(viewport.offset - desired) > tolerance) {
            positionSamples = 0
            EpubRestoreAction.Scroll(desired)
        } else {
            positionSamples++
            if (positionSamples >= STABLE_POSITION_SAMPLES) EpubRestoreAction.Ready else EpubRestoreAction.Wait
        }
    }
}
