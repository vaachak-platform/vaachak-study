package org.vaachak.reader.study

import android.graphics.Color
import android.view.WindowManager
import androidx.test.platform.app.InstrumentationRegistry

/** Strict in-memory check: missing screenshot is not passing evidence. No retry or retained bitmap. */
internal fun assertTutorTransitionRedacted(rule: NotesRule, stage: String) =
    assertProtectedWindowRedacted(rule, "Tutor $stage")

internal fun assertProtectedWindowRedacted(rule: NotesRule, stage: String) {
    fun verifySecure() = rule.runOnIdle {
        check(rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0) {
            "Protected window is not secure: $stage"
        }
    }
    verifySecure()
    val bitmap = checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()) {
        "Protected screenshot unavailable; redaction unverified: $stage"
    }
    try {
        val x = bitmap.width / 2
        val y = bitmap.height / 2
        check(x >= REDACTION_RADIUS && y >= REDACTION_RADIUS &&
            x + REDACTION_RADIUS < bitmap.width && y + REDACTION_RADIUS < bitmap.height)
        check((x - REDACTION_RADIUS..x + REDACTION_RADIUS).all { column ->
            (y - REDACTION_RADIUS..y + REDACTION_RADIUS).all { row -> bitmap.getPixel(column, row) == Color.BLACK }
        }) { "Protected screenshot not redacted: $stage" }
    } finally { bitmap.recycle() }
    verifySecure()
}

private const val REDACTION_RADIUS = 32
