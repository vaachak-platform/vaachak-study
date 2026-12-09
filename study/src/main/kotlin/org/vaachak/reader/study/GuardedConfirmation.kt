package org.vaachak.reader.study

import android.os.Build
import android.view.MotionEvent
import android.view.Window
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider

/** Only the dedicated destructive confirmation window is protected, not the reader or system picker. */
@Composable
internal fun GuardedConfirmation(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
) {
    AlertDialog(onDismissRequest = onDismissRequest, title = title, text = {
        ProtectConfirmationWindow()
        text()
    }, confirmButton = confirmButton, dismissButton = dismissButton)
}

@Composable
private fun ProtectConfirmationWindow() {
    val window = (LocalView.current.parent as DialogWindowProvider).window
    DisposableEffect(window) {
        val original = checkNotNull(window.callback)
        val guarded = ConfirmationWindowCallback(original)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.setHideOverlayWindows(true)
        window.callback = guarded
        onDispose {
            // The dialog owns this window; do not replace another component's callback.
            if (window.callback === guarded) window.callback = original
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.setHideOverlayWindows(false)
        }
    }
}

internal class ConfirmationWindowCallback(private val original: Window.Callback) : Window.Callback by original {
    private val gate = ConfirmationTouchGate()

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val mask = MotionEvent.FLAG_WINDOW_IS_OBSCURED or MotionEvent.FLAG_WINDOW_IS_PARTIALLY_OBSCURED
        return when (gate.next(
            starts = event.actionMasked == MotionEvent.ACTION_DOWN,
            ends = event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL,
            obscured = event.flags and mask != 0,
        )) {
            ConfirmationTouch.FORWARD -> original.dispatchTouchEvent(event)
            ConfirmationTouch.CANCEL -> {
                val cancel = MotionEvent.obtain(event)
                try {
                    cancel.action = MotionEvent.ACTION_CANCEL
                    original.dispatchTouchEvent(cancel)
                } finally {
                    cancel.recycle()
                }
                true
            }
            ConfirmationTouch.BLOCK -> true
        }
    }
}
