package org.vaachak.study.core.vault

import kotlin.math.abs
import kotlin.math.sqrt

/** Analytic clipping of each segment against a swept circular eraser. Canonical paper units. */
object InkEraserGeometry {
    fun erase(page: InkPage, from: InkPoint, to: InkPoint, size: InkEraser): InkPage {
        val sweep = Sweep(from, to, size.radius.toDouble())
        val result = page.strokes.flatMap { clip(it, sweep) }
        // The page constructor rejects overflow atomically, preserving the pre-gesture page.
        return if (result == page.strokes) page else InkPage(page.paper, result)
    }

    private fun clip(stroke: InkStroke, sweep: Sweep): List<InkStroke> {
        val points = stroke.points
        if (points.size == 1) {
            val point = points.single()
            return if (sweep.interval(point, point, stroke.diameter(point.pressure) / 2.0) == null)
                listOf(stroke) else emptyList()
        }
        val fragments = ArrayList<InkStroke>()
        var current = ArrayList<InkPoint>()
        fun append(point: InkPoint) { if (current.lastOrNull() != point) current.add(point) }
        fun finish() {
            if (current.isNotEmpty()) fragments.add(InkStroke(stroke.tool, stroke.width, current))
            current = ArrayList()
        }
        var changed = false
        points.zipWithNext().forEach { (a, b) ->
            val radius = stroke.diameter((a.pressure + b.pressure) / 2f) / 2.0
            val erased = sweep.interval(a, b, radius)
            if (erased == null || erased.high - erased.low <= EPS) { append(a); append(b) }
            else {
                changed = true
                if (erased.low > 0.0) { append(a); append(interpolate(a, b, erased.low)) }
                finish()
                if (erased.high < 1.0) { append(interpolate(a, b, erased.high)); append(b) }
            }
        }
        finish()
        return if (changed) fragments else listOf(stroke)
    }

    private fun interpolate(a: InkPoint, b: InkPoint, t: Double): InkPoint {
        fun mix(x: Float, y: Float) = (x + (y - x) * t).toFloat()
        return InkPoint(mix(a.x, b.x), mix(a.y, b.y), mix(a.pressure, b.pressure))
    }
}

private data class Interval(val low: Double, val high: Double) {
    fun intersect(other: Interval): Interval? {
        val a = maxOf(low, other.low)
        val b = minOf(high, other.high)
        return if (a <= b) Interval(a, b) else null
    }
}

private const val EPS = 1e-10
private val unit = Interval(0.0, 1.0)
private data class Vector(val x: Double, val y: Double) {
    operator fun minus(other: Vector) = Vector(x - other.x, y - other.y)
    fun dot(other: Vector) = x * other.x + y * other.y
    fun cross(other: Vector) = x * other.y - y * other.x
}
private fun InkPoint.vector() = Vector(x.toDouble(), y.toDouble())

private class Sweep(from: InkPoint, to: InkPoint, private val radius: Double) {
    private val start = from.vector()
    private val end = to.vector()
    private val axis = end - start
    private val length2 = axis.dot(axis)

    fun interval(a: InkPoint, b: InkPoint, halfWidth: Double): Interval? {
        val origin = a.vector()
        val direction = b.vector() - origin
        val r = radius + halfWidth
        val hits = mutableListOf<Interval>()
        circle(origin - start, direction, r)?.let(hits::add)
        if (length2 > EPS) {
            circle(origin - end, direction, r)?.let(hits::add)
            val delta = origin - start
            val along = range(delta.dot(axis), direction.dot(axis), 0.0, length2)
            val bound = r * sqrt(length2)
            val across = range(delta.cross(axis), direction.cross(axis), -bound, bound)
            if (along != null && across != null) along.intersect(across)?.let(hits::add)
        }
        // A capsule is convex, so its intersection with a segment is one interval.
        return if (hits.isEmpty()) null else Interval(hits.minOf { it.low }, hits.maxOf { it.high })
    }
}

private fun range(initial: Double, slope: Double, low: Double, high: Double): Interval? {
    if (abs(slope) < EPS) return if (initial in low..high) unit else null
    val a = (low - initial) / slope
    val b = (high - initial) / slope
    return unit.intersect(Interval(minOf(a, b), maxOf(a, b)))
}

private fun circle(origin: Vector, direction: Vector, radius: Double): Interval? {
    val a = direction.dot(direction)
    val c = origin.dot(origin) - radius * radius
    if (a < EPS) return if (c <= 0) unit else null
    val b = origin.dot(direction)
    val discriminant = b * b - a * c
    return if (discriminant < 0) null else {
        val root = sqrt(discriminant)
        unit.intersect(Interval((-b - root) / a, (-b + root) / a))
    }
}
