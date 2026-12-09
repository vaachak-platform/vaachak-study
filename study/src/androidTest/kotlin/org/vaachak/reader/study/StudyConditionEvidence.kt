package org.vaachak.reader.study

import android.graphics.Bitmap
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

private const val CONDITION_TIMEOUT_MS = 10_000L
private const val MAX_DIAGNOSTIC_NODES = 256
private const val MAX_DIAGNOSTIC_CHARS = 32_000

/** Synthetic local QA only. Collect raw evidence on a timeout without changing the assertion. */
internal fun awaitStudyText(rule: ComposeTestRule, text: String, substring: Boolean = false) {
    try {
        rule.waitUntil(CONDITION_TIMEOUT_MS) {
            rule.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    } catch (failure: ComposeTimeoutException) {
        runCatching { recordConditionFailure(rule, text, substring) }
            .exceptionOrNull()?.let { failure.addSuppressed(it) }
        throw AssertionError("Timed out waiting for '$text' (substring=$substring)", failure)
    }
}

private fun recordConditionFailure(rule: ComposeTestRule, text: String, substring: Boolean) {
    val args = InstrumentationRegistry.getArguments()
    val runId = args.getString("vaachakQaRunId") ?: return
    check(runId.matches(Regex("[0-9a-f]{32}")))
    val directory = File(checkNotNull(args.getString("additionalTestOutputDir")))
    check(directory.isDirectory || directory.mkdirs())
    val prefix = File(directory, "$runId-condition-failure")
    val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
    if (bitmap != null) {
        try {
            File("$prefix.png").outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { bitmap.recycle() }
    }
    val detail = runCatching {
        rule.onAllNodes(SemanticsMatcher("all nodes") { true }, useUnmergedTree = true)
            .fetchSemanticsNodes().take(MAX_DIAGNOSTIC_NODES).joinToString("\n") { node ->
                "Node ${node.id}: ${node.config}"
            }.take(MAX_DIAGNOSTIC_CHARS)
    }.getOrElse { "Semantics unavailable: ${it.javaClass.simpleName}: ${it.message}" }
    File("$prefix.txt").writeText("Expected: $text (substring=$substring)\n$detail\n")
}
