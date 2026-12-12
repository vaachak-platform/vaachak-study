package org.vaachak.reader.study

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.rules.ActivityScenarioRule

/** Synthetic input only; never a physical stylus performance claim. */
internal class InkTestInput(
    private val rule: AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>
) {
    fun gesture(ui: NotesExercise, erase: Boolean) {
        ui.awaitTag("ink-canvas")
        rule.onNodeWithTag("ink-canvas").performScrollTo()
        rule.runOnIdle {
            val view = checkNotNull(findInk(rule.activity.window.decorView))
            check(view.hasWindowFocus() && view.width > 0 && view.height > 0)
            val scale = minOf(view.width / 1000f, view.height / 1400f)
            val cx = view.width / 2f
            val cy = view.height / 2f
            val now = SystemClock.uptimeMillis()
            val distance = 300f * scale
            if (erase) {
                send(view, now, MotionEvent.ACTION_DOWN, cx, cy - distance)
                send(view, now, MotionEvent.ACTION_UP, cx, cy + distance)
            } else {
                send(view, now, MotionEvent.ACTION_DOWN, cx - distance, cy)
                send(view, now, MotionEvent.ACTION_UP, cx + distance, cy)
            }
        }
    }

    private fun send(view: InkCanvasView, time: Long, action: Int, x: Float, y: Float) {
        val event = MotionEvent.obtain(time, SystemClock.uptimeMillis(), action, x, y, 0)
        try { check(view.dispatchTouchEvent(event)) } finally { event.recycle() }
    }

    private fun findInk(view: View): InkCanvasView? {
        return when (view) {
            is InkCanvasView -> view
            is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { findInk(view.getChildAt(it)) }
            else -> null
        }
    }
}
