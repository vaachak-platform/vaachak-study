package org.vaachak.reader.study

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Build
import android.view.MotionEvent
import android.view.View
import org.vaachak.study.core.vault.InkPage
import org.vaachak.study.core.vault.InkPoint

private const val NO_POINTER = -1

/** A private transient view. No state saving, bitmap cache, files or input logging. */
internal class InkCanvasView(context: Context) : View(context) {
    private val viewport = InkViewport()
    private val painter = InkPainter()
    private val indicator = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private var committed = InkPage()
    private var options = InkOptions()
    private var gesture: InkGesture? = null
    private var pointer = NO_POINTER
    private var pen = false
    private var lastX = 0f
    private var lastY = 0f
    private var eraserPoint: InkPoint? = null
    private var editable = false
    private var paperColor = 0
    private var inkColor = 0
    private var onCommit: (InkPage) -> Boolean = { false }
    private var onLimit: () -> Unit = {}

    init {
        isSaveEnabled = false
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        contentDescription = "Handwriting canvas"
    }

    fun configure(page: InkPage, config: InkOptions, colors: Pair<Int, Int>, edit: Boolean,
                  commit: (InkPage) -> Boolean, limit: () -> Unit) {
        if (committed != page || options !== config || editable != edit) cancelGesture()
        if (options.zoom != config.zoom) viewport.resize(width, height, config.zoom)
        committed = page
        options = config
        editable = edit
        paperColor = colors.first
        inkColor = colors.second
        onCommit = commit
        onLimit = limit
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        cancelGesture()
        viewport.resize(w, h, options.zoom)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(paperColor)
        if (!hasWindowFocus()) return
        canvas.save()
        canvas.translate(viewport.left, viewport.top)
        canvas.scale(viewport.scale, viewport.scale)
        painter.draw(canvas, gesture?.page ?: committed, paperColor, inkColor)
        eraserPoint?.let {
            indicator.color = inkColor
            canvas.drawCircle(it.x, it.y, options.eraser.radius, indicator)
        }
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!editable || !hasWindowFocus()) return false
        val obscured = MotionEvent.FLAG_WINDOW_IS_OBSCURED or MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED
        if (event.flags and obscured != 0 || cancelledBySystem(event)) {
            cancelGesture()
            return true
        }
        try {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> start(event)
                MotionEvent.ACTION_POINTER_DOWN -> if (!pen || stylus(event, event.actionIndex)) cancelGesture()
                MotionEvent.ACTION_MOVE -> move(event)
                MotionEvent.ACTION_UP -> finish(event)
                MotionEvent.ACTION_POINTER_UP -> if (event.getPointerId(event.actionIndex) == pointer) finish(event)
                MotionEvent.ACTION_CANCEL -> cancelGesture()
            }
        } catch (_: IllegalArgumentException) {
            cancelGesture()
            onLimit()
        }
        invalidate()
        return true
    }

    private fun cancelledBySystem(event: MotionEvent) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        event.flags and MotionEvent.FLAG_CANCELED != 0

    private fun stylus(event: MotionEvent, index: Int) = event.getToolType(index) in
        listOf(MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER)

    private fun start(event: MotionEvent) {
        cancelGesture()
        pen = stylus(event, 0)
        if (options.tool != CanvasTool.PAN && !pen && !options.finger) return
        lastX = event.x
        lastY = event.y
        if (options.tool != CanvasTool.PAN) {
            val point = viewport.point(lastX, lastY, if (pen) event.pressure else FALLBACK_PRESSURE) ?: return
            gesture = InkGesture(committed, options, point)
            if (options.tool == CanvasTool.ERASER) eraserPoint = point
        }
        pointer = event.getPointerId(0)
        parent?.requestDisallowInterceptTouchEvent(true)
    }

    private fun move(event: MotionEvent) {
        val index = event.findPointerIndex(pointer)
        if (index < 0) return
        if (options.tool == CanvasTool.PAN) {
            viewport.pan(event.getX(index) - lastX, event.getY(index) - lastY)
            lastX = event.getX(index)
            lastY = event.getY(index)
        } else {
            for (h in 0 until event.historySize) {
                sample(event.getHistoricalX(index, h), event.getHistoricalY(index, h),
                    event.getHistoricalPressure(index, h))
            }
            sample(event.getX(index), event.getY(index), event.getPressure(index))
        }
    }

    private fun sample(x: Float, y: Float, pressure: Float) {
        val point = viewport.point(x, y, if (pen) pressure else FALLBACK_PRESSURE, clamp = true) ?: return
        gesture?.move(point)
        if (options.tool == CanvasTool.ERASER) eraserPoint = point
    }

    private fun finish(event: MotionEvent) {
        if (pointer == NO_POINTER) return
        move(event)
        val result = gesture?.page
        cancelGesture()
        if (result != null && result != committed) {
            if (onCommit(result)) committed = result else clearPrivateView()
        }
        performClick()
    }

    override fun performClick(): Boolean { super.performClick(); return true }

    private fun cancelGesture() {
        gesture = null
        pointer = NO_POINTER
        pen = false
        eraserPoint = null
        parent?.requestDisallowInterceptTouchEvent(false)
        invalidate()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) clearPrivateView()
    }

    override fun onDetachedFromWindow() {
        clearPrivateView()
        super.onDetachedFromWindow()
    }

    private fun clearPrivateView() {
        cancelGesture()
        committed = InkPage()
        onCommit = { false }
        onLimit = {}
    }
}
