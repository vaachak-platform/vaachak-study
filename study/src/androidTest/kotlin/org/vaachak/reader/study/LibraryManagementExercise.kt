package org.vaachak.reader.study

import android.graphics.Bitmap
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

private const val FAILURE_NODE_LIMIT = 512
private const val FAILURE_TEXT_LIMIT = 128_000

internal class LibraryManagementExercise(private val rule: androidx.compose.ui.test.junit4.AndroidComposeTestRule<
    androidx.test.ext.junit.rules.ActivityScenarioRule<MainActivity>, MainActivity>) {
    private val local = InstrumentationRegistry.getArguments().getString("vaachakQaRunId") != null

    fun run(document: String) {
        try {
            exercise(document)
        } catch (failure: ComposeTimeoutException) {
            captureFailure(failure)
            throw failure
        } catch (failure: AssertionError) {
            captureFailure(failure)
            throw failure
        }
    }

    private fun exercise(document: String) {
        rule.onNodeWithTag("nav-library").performClick()
        await("2 documents")
        createWorkspace()
        includeDocument(document)
        rule.onNodeWithTag("workspace-open").performScrollTo().performClick()
        await("1 documents")
        rule.onNodeWithTag("library-workspace-name").assertIsDisplayed()
        openDocument(document)
        editMetadata()
        returnToLibrary()
        rule.onNodeWithTag("library-results").performScrollToKey(document)
        await("Revised academic title")
        removeWorkspace()
        await("2 documents")
        rule.onNodeWithTag("library-results").performScrollToKey(document)
        await("Revised academic title")
        removeDocument(document)
    }

    private fun createWorkspace() {
        rule.onNodeWithTag("library-results").performScrollToIndex(0)
        rule.onNodeWithTag("library-workspaces").assertIsDisplayed().performClick()
        await("No workspaces yet")
        enter("workspace-name", "Research")
        click("workspace-create")
        await("Research")
        rule.onNodeWithText("Research").performClick()
        enter("workspace-rename-name", "Mechanics")
        click("workspace-rename")
        await("Manage Mechanics")
    }

    private fun includeDocument(document: String) {
        rule.onNodeWithTag("workspace-members").performScrollTo()
        val member = rule.onNodeWithTag("workspace-member-$document")
        member.assertIsDisplayed().performClick()
        await("Workspace updated")
        rule.waitUntil(10_000) { runCatching { member.assertIsOn(); true }.getOrDefault(false) }
        rule.onNodeWithTag("workspace-rename-name").assertIsNotFocused()
        capture("s026-workspace")
    }

    private fun editMetadata() {
        click("library-manage")
        enter("metadata-title", "Revised academic title")
        enter("metadata-author", "Research Author")
        click("metadata-save")
        await("Document metadata saved")
        rule.onNodeWithTag("document-relink").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("metadata-title").assertIsNotFocused()
        rule.onNodeWithTag("metadata-author").assertIsNotFocused()
        capture("s026-metadata")
        rule.onNodeWithText("Close").assertIsDisplayed().performClick()
        rule.onNodeWithTag("document-management").assertDoesNotExist()
        await("Revised academic title")
        await("Research Author")
    }

    private fun removeWorkspace() {
        // Compact Library headers are lazy items; returning from details retains scroll.
        rule.onNodeWithTag("library-results").performScrollToIndex(0)
        rule.onNodeWithTag("library-workspaces").assertIsDisplayed().performClick()
        await("Mechanics")
        rule.onNodeWithText("Mechanics").performClick()
        click("workspace-delete")
        await("Delete workspace?")
        rule.onNodeWithText("Cancel").performClick()
        click("workspace-delete")
        rule.onNodeWithText("Delete workspace only").performClick()
        await("No workspaces yet")
        rule.onNodeWithText("Close").assertIsDisplayed().performClick()
        rule.onNodeWithTag("workspace-dialog").assertDoesNotExist()
        awaitLibraryBrowser()
        rule.onNodeWithTag("library-results").performScrollToIndex(0)
        rule.onNodeWithTag("library-notice").assertIsDisplayed()
        rule.onNodeWithText("Dismiss message").assertIsDisplayed().performClick()
    }

    private fun removeDocument(document: String) {
        openDocument(document)
        click("library-remove")
        await("Remove document?")
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithTag("library-remove").performScrollTo().assertIsDisplayed()
        click("library-remove")
        await("Remove document?")
        rule.onNodeWithText("Remove", substring = false).performClick()
        awaitLibraryBrowser()
        rule.onNodeWithTag("library-results").performScrollToIndex(0)
        await("1 documents")
        rule.onNodeWithTag("document-$document").assertDoesNotExist()
    }

    private fun openDocument(document: String) {
        rule.onNodeWithTag("library-results").performScrollToKey(document)
        rule.onNodeWithTag("document-$document").assertIsDisplayed().performClick()
        await("Document details")
    }

    private fun returnToLibrary() {
        rule.onNodeWithText("‹ Library").performScrollTo().assertIsDisplayed().performClick()
        awaitLibraryBrowser()
    }

    private fun awaitLibraryBrowser() {
        rule.waitUntil(10_000) {
            rule.onAllNodesWithTag("library-results").fetchSemanticsNodes().size == 1
        }
        rule.onNodeWithTag("library-results").assertIsDisplayed()
        rule.onNodeWithText("Document details").assertDoesNotExist()
    }

    private fun captureFailure(failure: Throwable) {
        if (local) {
            runCatching { recordFailure() }.exceptionOrNull()?.let { failure.addSuppressed(it) }
        }
    }

    private fun recordFailure() {
        val args = InstrumentationRegistry.getArguments()
        val runId = checkNotNull(args.getString("vaachakQaRunId"))
        check(runId.matches(Regex("[0-9a-f]{32}")))
        val directory = File(checkNotNull(args.getString("additionalTestOutputDir")))
        check(directory.isDirectory || directory.mkdirs())
        val prefix = File(directory, "$runId-management-failure")
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        if (bitmap != null) {
            try {
                File("$prefix.png").outputStream().use {
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally {
                bitmap.recycle()
            }
        }
        val detail = runCatching {
            rule.onAllNodes(SemanticsMatcher("all nodes") { true }, useUnmergedTree = true)
                .fetchSemanticsNodes().take(FAILURE_NODE_LIMIT).joinToString("\n") { node ->
                    "Node ${node.id}: ${node.config}"
                }.take(FAILURE_TEXT_LIMIT)
        }.getOrElse { "Semantics unavailable: ${it.javaClass.simpleName}: ${it.message}" }
        File("$prefix.txt").writeText(detail + "\n")
    }

    private fun enter(tag: String, text: String) {
        rule.onNodeWithTag(tag).performScrollTo().performTextReplacement(text)
        rule.runOnIdle {
            val activity = rule.activity
            activity.getSystemService(InputMethodManager::class.java)
                .hideSoftInputFromWindow(activity.window.decorView.windowToken, 0)
        }
        rule.waitForIdle()
    }

    private fun click(tag: String) = rule.onNodeWithTag(tag).performScrollTo().performClick()

    private fun await(text: String) = awaitStudyText(rule, text)

    private fun capture(name: String) {
        if (local) {
            rule.waitForIdle()
            QaFrames.captureModal(name)
        }
    }
}
