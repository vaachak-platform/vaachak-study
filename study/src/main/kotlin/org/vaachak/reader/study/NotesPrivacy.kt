package org.vaachak.reader.study

import android.os.Build
import android.view.Window
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.vaachak.study.core.ReaderSourceAnchor

/** Set before opening a lease; keep protection during revocation, background and picker handoff. */
internal class NotesPrivacy(private val window: Window) {
    var active by mutableStateOf(false)
        private set
    private var ownedSecure = false
    private var originalAutofill = View.IMPORTANT_FOR_AUTOFILL_AUTO
    private var original: Window.Callback? = null
    private var guarded: Window.Callback? = null

    fun protect() {
        if (active) return
        active = true
        ownedSecure = window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE == 0
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        originalAutofill = window.decorView.importantForAutofill
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.setHideOverlayWindows(true)
        original = window.callback
        guarded = original?.let(::ConfirmationWindowCallback)
        guarded?.let { window.callback = it }
    }

    /** Only after private composition has gone away; normal reader windows are not changed. */
    fun release() {
        if (!active) return
        if (window.callback === guarded) original?.let { window.callback = it }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.setHideOverlayWindows(false)
        if (ownedSecure) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.decorView.importantForAutofill = originalAutofill
        original = null
        guarded = null
        active = false
    }
}

internal class NotesRoute(
    val linked: LinkedNoteContext?,
    val source: ReaderSourceAnchor?,
    val fromReader: (ReaderSourceAnchor) -> Unit,
    val openSource: (ReaderSourceAnchor) -> Unit,
    val dismissSource: () -> Unit,
) {
    val anchor get() = linked?.anchor
}

internal val LocalNotesRoute = staticCompositionLocalOf<NotesRoute?> { null }
internal val LocalNotesPrivacy = staticCompositionLocalOf<NotesPrivacy?> { null }
