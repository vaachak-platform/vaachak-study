package org.vaachak.reader.study

import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.platform.app.InstrumentationRegistry

internal class LibraryManagementExercise(private val rule: androidx.compose.ui.test.junit4.AndroidComposeTestRule<
    androidx.test.ext.junit.rules.ActivityScenarioRule<MainActivity>, MainActivity>) {
    private val local = InstrumentationRegistry.getArguments().getString("vaachakQaRunId") != null

    fun run(document: String) {
        rule.onNodeWithTag("nav-library").performClick()
        await("2 documents")
        createWorkspace()
        includeDocument(document)
        rule.onNodeWithTag("workspace-open").performScrollTo().performClick()
        await("1 documents")
        rule.onNodeWithTag("library-workspace-name").assertIsDisplayed()
        rule.onNodeWithTag("document-$document").assertIsDisplayed().performClick()
        editMetadata()
        rule.onNodeWithText("‹ Library").performClick()
        await("Revised academic title")
        removeWorkspace()
        await("2 documents")
        await("Revised academic title")
        removeDocument(document)
    }

    private fun createWorkspace() {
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
        rule.onNodeWithText("Close").performClick()
        await("Revised academic title")
        await("Research Author")
    }

    private fun removeWorkspace() {
        rule.onNodeWithTag("library-workspaces").performClick()
        await("Mechanics")
        rule.onNodeWithText("Mechanics").performClick()
        click("workspace-delete")
        await("Delete workspace?")
        rule.onNodeWithText("Cancel").performClick()
        click("workspace-delete")
        rule.onNodeWithText("Delete workspace only").performClick()
        await("No workspaces yet")
        rule.onNodeWithText("Close").performClick()
        rule.onNodeWithTag("library-notice").assertIsDisplayed()
        rule.onNodeWithText("Dismiss message").performClick()
    }

    private fun removeDocument(document: String) {
        rule.onNodeWithTag("document-$document").assertIsDisplayed().performClick()
        click("library-remove")
        await("Remove document?")
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithTag("library-remove").assertIsDisplayed()
        click("library-remove")
        await("Remove document?")
        rule.onNodeWithText("Remove", substring = false).performClick()
        await("1 documents")
        rule.onNodeWithTag("document-$document").assertDoesNotExist()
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
