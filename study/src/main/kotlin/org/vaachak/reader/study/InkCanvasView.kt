package org.vaachak.reader.study

import android.content.Context
import android.graphics.Canvas
import android.graphics.Bitmap
import org.vaachak.study.core.PdfPageRaster
import android.graphics.Paint
import android.os.Build
import android.view.MotionEvent
import android.view.View
import org.vaachak.study.core.vault.InkPage
import org.vaachak.study.core.vault.InkPoint

private const val NO_POINTER = -1

/** Group the private editor callbacks without increasing the view configuration arity. */
internal class InkAppearance(val colors: Pair<Int, Int>, val raster: PdfPageRaster? = null)

internal class InkCanvasCallbacks(val commit: (InkPage) -> Boolean, val limit: () -> Unit)

/** A private transient view. No state saving, bitmap cache, files or input logging. */
internal class InkCanvasView(context: Context) : View(context) {
    private val viewport = InkViewport()
    private val painter = InkPainter()
    private val input = InkCanvasInput(this, viewport)
    private val indicator = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }
    private val pageImage = InkPageImage()
    private var paperColor = 0
    private var inkColor = 0

    init {
        isSaveEnabled = false
        importantForAutofill = IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        contentDescription = "Handwriting canvas"
    }

    fun configure(page: InkPage, config: InkOptions, appearance: InkAppearance, edit: Boolean,
                  callbacks: InkCanvasCallbacks) {
        input.configure(page, config, edit, callbacks)
        pageImage.update(appearance.raster)
        paperColor = appearance.colors.first
        inkColor = appearance.colors.second
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        input.cancelGesture()
        viewport.resize(w, h, input.options.zoom)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(paperColor)
        if (!hasWindowFocus()) return
        canvas.save()
        canvas.translate(viewport.left, viewport.top)
        canvas.scale(viewport.scale, viewport.scale)
        painter.draw(canvas, input.page, inkColor, pageImage.bitmap)
        input.eraserPoint?.let {
            indicator.color = if (pageImage.bitmap != null) android.graphics.Color.BLACK else inkColor
            canvas.drawCircle(it.x, it.y, input.options.eraser.radius, indicator)
        }
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = input.handle(event)

    override fun performClick(): Boolean { super.performClick(); return true }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus) { input.clearPrivateView(); pageImage.clear() }
    }

    override fun onDetachedFromWindow() {
        input.clearPrivateView()
        pageImage.clear()
        super.onDetachedFromWindow()
    }
}

/** Owns the transient input state; the View owns rendering and lifecycle callbacks. */
private class InkCanvasInput(private val view: View, private val viewport: InkViewport) {
    private var committed = InkPage()
    var options = InkOptions()
        private set
    private var gesture: InkGesture? = null
    private var pointer = NO_POINTER
    private var pen = false
    private var lastX = 0f
    private var lastY = 0f
    var eraserPoint: InkPoint? = null
        private set
    private var editable = false
    private var onCommit: (InkPage) -> Boolean = { false }
    private var onLimit: () -> Unit = {}
    val page get() = gesture?.page ?: committed

    fun configure(page: InkPage, config: InkOptions, edit: Boolean, callbacks: InkCanvasCallbacks) {
        if (committed != page || options !== config || editable != edit) cancelGesture()
        if (options.zoom != config.zoom) viewport.resize(view.width, view.height, config.zoom)
        committed = page
        viewport.pdf = page.pdf
        options = config
        editable = edit
        onCommit = callbacks.commit
        onLimit = callbacks.limit
    }

    fun handle(event: MotionEvent): Boolean {
        if (!editable || !view.hasWindowFocus()) return false
        val obscured = MotionEvent.FLAG_WINDOW_IS_OBSCURED or MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED
        if (event.flags and obscured != 0 || cancelledBySystem(event)) {
            cancelGesture()
        } else {
            try {
                dispatch(event)
            } catch (_: IllegalArgumentException) {
                cancelGesture()
                onLimit()
            }
            view.postInvalidateOnAnimation()
        }
        return true
    }

    private fun dispatch(event: MotionEvent) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> start(event)
            MotionEvent.ACTION_POINTER_DOWN -> if (!pen || stylus(event, event.actionIndex)) cancelGesture()
            MotionEvent.ACTION_MOVE -> move(event)
            MotionEvent.ACTION_UP -> finish(event)
            MotionEvent.ACTION_POINTER_UP -> if (event.getPointerId(event.actionIndex) == pointer) finish(event)
            MotionEvent.ACTION_CANCEL -> cancelGesture()
        }
    }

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
        view.parent?.requestDisallowInterceptTouchEvent(true)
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
        view.performClick()
    }

    fun cancelGesture() {
        gesture = null
        pointer = NO_POINTER
        pen = false
        eraserPoint = null
        view.parent?.requestDisallowInterceptTouchEvent(false)
        view.invalidate()
    }

    fun clearPrivateView() {
        cancelGesture()
        committed = InkPage()
        editable = false
        onCommit = { false }
        onLimit = {}
    }
}

/** Keep raster ownership local to the protected view; never recycle an image still queued for drawing. */
private class InkPageImage {
    private var source: PdfPageRaster? = null
    var bitmap: Bitmap? = null
        private set

    fun update(raster: PdfPageRaster?) {
        if (source !== raster) {
            source = raster
            bitmap = raster?.toBitmap()
        }
    }

    fun clear() { source = null; bitmap = null }
}

private fun cancelledBySystem(event: MotionEvent) = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    event.flags and MotionEvent.FLAG_CANCELED != 0

private fun stylus(event: MotionEvent, index: Int) = event.getToolType(index) in
    listOf(MotionEvent.TOOL_TYPE_STYLUS, MotionEvent.TOOL_TYPE_ERASER)
