package org.vaachak.reader.study

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.Window
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.window.DialogWindowProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ConfirmationOverlayTest {
    @get:Rule val rule = createComposeRule()

    @Test fun protectedDialogRejectsObscuredTouchesAndAcceptsCleanInput() {
        var confirmations = 0
        lateinit var window: Window
        rule.setContent {
            MaterialTheme {
                GuardedConfirmation(onDismissRequest = {}, title = { Text("Test confirmation") }, text = {
                    val dialog = (LocalView.current.parent as DialogWindowProvider).window
                    SideEffect { window = dialog }
                    Text("Synthetic test only")
                }, confirmButton = { Button(onClick = { confirmations++ }) { Text("Confirm") } },
                    dismissButton = { TextButton(onClick = {}) { Text("Cancel") } })
            }
        }
        val button = rule.onNodeWithText("Confirm").assertIsDisplayed()
        val point = button.fetchSemanticsNode().boundsInWindow.center
        rule.runOnIdle {
            assertTrue(window.callback is ConfirmationWindowCallback)
            rejectObscuredDown(window, point, MotionEvent.FLAG_WINDOW_IS_OBSCURED)
            rejectObscuredDown(window, point, MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED)
            val down = SystemClock.uptimeMillis()
            dispatch(window, point, down, MotionEvent.ACTION_DOWN, 0)
            dispatch(window, point, down, MotionEvent.ACTION_UP, MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED)
        }
        rule.runOnIdle { assertEquals(0, confirmations) }
        // Positive control for the synthetic dispatch coordinates and path.
        rule.runOnIdle {
            val down = SystemClock.uptimeMillis()
            dispatch(window, point, down, MotionEvent.ACTION_DOWN, 0)
            dispatch(window, point, down, MotionEvent.ACTION_UP, 0)
        }
        rule.runOnIdle { assertEquals(1, confirmations) }
        button.performTouchInput { click() }
        rule.runOnIdle { assertEquals(2, confirmations) }
        // Semantics/accessibility activation does not require a touchscreen event.
        button.performClick()
        rule.runOnIdle { assertEquals(3, confirmations) }
    }

    private fun rejectObscuredDown(window: Window, point: Offset, flags: Int) {
        val down = SystemClock.uptimeMillis()
        assertTrue(dispatch(window, point, down, MotionEvent.ACTION_DOWN, flags))
        assertTrue(dispatch(window, point, down, MotionEvent.ACTION_UP, 0))
    }

    private fun dispatch(window: Window, point: Offset, down: Long, action: Int, flags: Int): Boolean {
        val properties = MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER }
        val coords = MotionEvent.PointerCoords().apply { x = point.x; y = point.y; pressure = 1f; size = 1f }
        val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, 1,
            arrayOf(properties), arrayOf(coords), 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, flags)
        return try { checkNotNull(window.callback).dispatchTouchEvent(event) } finally { event.recycle() }
    }
}
