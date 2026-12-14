package org.vaachak.reader.study

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class StudyAppTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun profileGoalThemeAndNavigation() {
        val exercise = StudyAppExercise(rule)
        val held = InstrumentationRegistry.getArguments().getString("vaachakQaHeldFrame")
        when (held) {
            null -> exercise.run()
            "V14" -> exercise.runHeldPdfJump()
            else -> error("Unexpected held-frame argument for PDF workflow")
        }
    }

    @Test fun libraryManagementAndMetadata() {
        StudyAppExercise(rule).runLibraryManagement()
    }
}

private typealias StudyRule = androidx.compose.ui.test.junit4.AndroidComposeTestRule<
    androidx.test.ext.junit.rules.ActivityScenarioRule<MainActivity>, MainActivity>

private class StudyAppExercise(private val rule: StudyRule) {
    private val destinations = listOf("today", "library", "notes", "tutor", "practice")
    private val layout = LayoutChecks(rule, destinations)
    private val categories = listOf("general", "appearance", "library", "reading", "learning", "ai", "sync", "privacy")

    private fun awaitText(text: String, substring: Boolean = false) = awaitStudyText(rule, text, substring)

    private fun nav(label: String) {
        val node = rule.onNodeWithTag("nav-$label")
        node.assertIsDisplayed().performClick()
        if (label in destinations) node.assertIsSelected()
        rule.onNodeWithTag("screen-${if (label == "profile") "settings" else label}").assertIsDisplayed()
    }

    private fun click(text: String) {
        rule.onNodeWithText(text).performScrollTo().assertIsDisplayed().performClick()
    }

    private fun category(label: String) {
        nav("settings")
        rule.onNodeWithTag("settings-$label").performScrollTo().assertIsDisplayed().performClick()
        rule.onNodeWithTag("settings-detail").assertIsDisplayed()
    }

    private fun hideKeyboard() {
        rule.runOnIdle {
            val activity = rule.activity
            val manager = activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            manager.hideSoftInputFromWindow(activity.window.decorView.windowToken, 0)
        }
        rule.waitForIdle()
    }

    private fun capture(name: String, light: Boolean) {
        rule.runOnIdle {
            val window = rule.activity.window
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            check(controller.isAppearanceLightStatusBars == light)
            check(controller.isAppearanceLightNavigationBars == light)
        }
        rule.waitForIdle()
        QaFrames.capture(name, light)
    }

    private fun checkSettings() {
        nav("settings")
        if (layout.wide()) rule.onNodeWithTag("settings-two-pane").assertIsDisplayed()
        else rule.onNodeWithTag("settings-two-pane").assertDoesNotExist()
        categories.forEach { label ->
            rule.onNodeWithTag("settings-$label").performScrollTo()
            layout.fullyVisible("settings-$label", touchTarget = true)
        }
        val guidance = mapOf("library" to "Import, workspaces, metadata and exact-copy recovery",
            "reading" to "Open Display in a reader", "learning" to "Cards, practice and offline lessons",
            "ai" to "AI providers are not available", "sync" to "Encrypted sync and backup are not available")
        guidance.forEach { (label, explanation) ->
            category(label)
            awaitText(explanation, substring = true)
        }
        category("privacy")
        awaitText("Vaachak Study · Local study space")
        if (!layout.wide()) {
            rule.onNodeWithTag("settings-back").assertIsDisplayed().performClick()
            rule.onNodeWithTag("settings-categories").assertIsDisplayed()
        }
        category("appearance")
        awaitText("System (selected)")
        if (!layout.wide()) {
            rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
            rule.onNodeWithTag("settings-categories").assertIsDisplayed()
        }
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithTag("screen-today").assertIsDisplayed()
        nav("profile")
        awaitText("Local profiles")
    }

    private fun newProfile(): String {
        nav("profile")
        val localRun = InstrumentationRegistry.getArguments().getString("vaachakQaRunId") != null
        val name = when {
            !localRun -> "QA-${UUID.randomUUID().toString().take(8)}"
            layout.wide() -> "QA-9e291e2a"
            else -> "QA-9d72fe2a"
        }
        rule.onNodeWithTag("profile-name").performScrollTo().performTextReplacement(name)
        hideKeyboard()
        click("Create profile")
        awaitText("Active profile: $name", substring = true)
        return name
    }

    private fun chooseTheme(label: String) {
        category("appearance")
        click(label)
        awaitText("$label (selected)")
        nav("today")
    }

    private fun captureTheme(theme: String) {
        nav("today")
        layout.checkNavigation()
        destinations.forEach { label ->
            nav(label)
            layout.fullyVisible("title-$label")
            if (label == "today") layout.fullyVisible("today-empty-session")
            else {
                if (label == "library") awaitText("No documents yet")
                layout.fullyVisible("empty-$label")
                when (label) {
                    "library" -> rule.onNodeWithText("No documents yet").assertIsDisplayed()
                    "notes" -> rule.onNodeWithTag("notes-enter").assertIsDisplayed()
                    "practice" -> rule.onNodeWithTag("learning-enter").assertIsDisplayed()
                    else -> rule.onNodeWithTag("tutor-enter").assertIsDisplayed()
                }
            }
            capture("$label-$theme", theme != "dark")
        }
        nav("settings")
        rule.onNodeWithTag("settings-categories").assertIsDisplayed()
        capture("settings-$theme", theme != "dark")
    }

    fun run() {
        QaFrames.recordIdentity()
        awaitText("Save goal")
        layout.checkNavigation()
        checkSettings()
        val name = newProfile()
        chooseTheme("Light")
        captureTheme("light")
        chooseTheme("Dark")
        captureTheme("dark")
        chooseTheme("E Ink")
        rule.onNodeWithTag("goal").performScrollTo().performTextReplacement("Review chapter one")
        hideKeyboard()
        click("Save goal")
        awaitText("Saved goal: Review chapter one")
        // Re-enter Today after goal editing on either layout to reset its scroll state.
        nav("library")
        nav("today")
        awaitText("Saved goal: Review chapter one")
        rule.onNodeWithTag("goal").assertIsNotFocused()
        captureTheme("eink")
        nav("profile")
        click("Switch to Default")
        awaitText("Active profile: Default", substring = true)
        nav("today")
        awaitText("Saved goal: None")
        nav("profile")
        click("Switch to $name")
        awaitText("Active profile: $name", substring = true)
        nav("today")
        awaitText("Saved goal: Review chapter one")
        rule.activityRule.scenario.recreate()
        awaitText("Saved goal: Review chapter one")
        category("appearance")
        awaitText("E Ink (selected)")
        QaFrames.recordDesignChecks()
        captureLibraryCandidate()
    }

    // Explicit focused QA mode only; normal native regression still runs run().
    fun runHeldPdfJump() {
        QaFrames.recordIdentity()
        awaitText("Save goal")
        newProfile()
        category("appearance")
        click("E Ink")
        awaitText("E Ink (selected)")
        captureLibraryCandidate(heldOnly = true)
    }

    fun runLibraryManagement() {
        QaFrames.recordIdentity()
        awaitText("Save goal")
        category("appearance")
        val previous = listOf("System", "Light", "Dark", "E Ink").single { label ->
            rule.onAllNodesWithText("$label (selected)").fetchSemanticsNodes().isNotEmpty()
        }
        if (previous != "E Ink") chooseTheme("E Ink")
        nav("library")
        awaitText("No documents yet")
        nav("today")
        LibraryNativeFixture().use { fixture ->
            val documents = fixture.seed(listOf("text.pdf", "paper.pdf"))
            LibraryManagementExercise(rule).run(documents.first().id)
            nav("today")
        }
        // Restore the prior theme on success so the shell regression remains independent of test order.
        if (previous != "E Ink") chooseTheme(previous)
    }

    private fun exercisePdf(id: String, heldOnly: Boolean = false) {
        rule.onNodeWithTag("filter-pdf").performClick()
        rule.onNodeWithTag("library-sort").performClick()
        rule.onNodeWithTag("document-$id").assertIsDisplayed().performClick()
        awaitText("Document details")
        if (!heldOnly) PdfReaderEvidence.capture("reader-details")
        rule.onNodeWithTag("pdf-open").performScrollTo().performClick()
        awaitText("Page 1 of 12")
        awaitRaster()
        awaitText("Saved page 1")
        assertPdfGeometry()
        if (!heldOnly) PdfReaderEvidence.capture("reader-eink")
        exerciseReaderTools(heldOnly)
        rule.onNodeWithTag("pdf-prev").assertIsNotEnabled()
        rule.onNodeWithTag("pdf-next").performClick()
        awaitText("Page 2 of 12")
        awaitRaster()
        awaitText("Saved page 2")
        exercisePdfStudyTools()
        rule.onNodeWithTag("pdf-jump").performClick()
        rule.onNodeWithTag("pdf-jump-input").performTextReplacement("13")
        rule.onNodeWithTag("pdf-jump-confirm").assertIsNotEnabled()
        PdfReaderEvidence.capture("reader-jump")
        rule.onNodeWithTag("pdf-jump-input").performTextReplacement("12")
        rule.onNodeWithTag("pdf-jump-confirm").performClick()
        awaitText("Page 12 of 12")
        awaitRaster()
        awaitText("Saved page 12")
        rule.onNodeWithTag("pdf-next").assertIsNotEnabled()
        rule.onNodeWithTag("pdf-back").performClick()
        awaitText("Resume")
        rule.onNodeWithTag("pdf-open").performScrollTo().performClick()
        awaitText("Page 12 of 12")
        awaitRaster()
        rule.onNodeWithTag("pdf-back").performClick()
        rule.onNodeWithText("‹ Library").performClick()
        awaitText("2 documents")
        rule.onNodeWithTag("filter-pdf").assertIsSelected()
        awaitText("Title A–Z")
        if (!heldOnly) captureReaderThemes(id)
    }

    private fun assertPdfGeometry() {
        val strip = rule.onNodeWithTag("pdf-action-strip").fetchSemanticsNode().boundsInRoot
        val canvas = rule.onNodeWithTag("pdf-canvas").fetchSemanticsNode().boundsInRoot
        val footer = rule.onNodeWithTag("pdf-footer").fetchSemanticsNode().boundsInRoot
        check(strip.bottom <= canvas.top && canvas.bottom <= footer.top && canvas.height > 0f) {
            "Reader chrome overlaps its document viewport"
        }
        rule.onNodeWithTag("pdf-create-note").assertIsDisplayed()
        rule.onNodeWithTag("pdf-search-direct").assertIsDisplayed()
    }

    private fun exercisePdfStudyTools() {
        rule.onNodeWithTag("pdf-study-tools").performScrollTo().performClick()
        awaitText("No saved bookmarks")
        rule.onNodeWithTag("pdf-bookmark-toggle").performScrollTo().performClick()
        awaitText("Remove current bookmark")
        rule.onNodeWithTag("pdf-tool-page-1").assertIsDisplayed()
        rule.onNodeWithTag("pdf-bookmark-toggle").performScrollTo().performClick()
        awaitText("No saved bookmarks")
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            rule.onNodeWithTag("pdf-tool-text").performScrollTo().performClick()
            rule.onNodeWithTag("pdf-text-load").performScrollTo().performClick()
            rule.waitUntil(15_000) { rule.onAllNodesWithTag("pdf-extracted-text").fetchSemanticsNodes().isNotEmpty() }
        }
        rule.onNodeWithText("Close").performClick()
        awaitRaster()
    }

    private fun exerciseReaderTools(heldOnly: Boolean) {
        rule.onNodeWithTag("pdf-display").performScrollTo().performClick()
        rule.onNodeWithTag("pdf-fit-width").performScrollTo().performClick()
        rule.onNodeWithTag("pdf-zoom-in").performScrollTo().performClick()
        rule.onNodeWithTag("pdf-display-close").performClick()
        awaitRaster()
        if (!heldOnly) PdfReaderEvidence.capture("reader-zoom")
        rule.onNodeWithTag("pdf-focus").assertIsDisplayed().performClick()
        rule.onNodeWithTag("pdf-tools").assertIsDisplayed()
        if (!heldOnly) PdfReaderEvidence.capture("reader-focus")
        rule.onNodeWithTag("pdf-tools").performClick()
        rule.onNodeWithTag("pdf-display").performScrollTo().performClick()
        rule.onNodeWithTag("pdf-zoom-out").performScrollTo().performClick()
        rule.onNodeWithTag("pdf-fit-page").performScrollTo().performClick()
        rule.onNodeWithTag("pdf-display-close").performClick()
        awaitRaster()
    }

    private fun captureReaderThemes(id: String) {
        listOf("Light" to "light", "Dark" to "dark").forEach { (label, theme) ->
            chooseTheme(label)
            nav("library")
            awaitText("2 documents")
            rule.onNodeWithTag("document-$id").assertIsDisplayed().performClick()
            rule.onNodeWithTag("pdf-open").performScrollTo().performClick()
            awaitText("Page 12 of 12")
            awaitRaster()
            awaitText("Saved page 12")
            PdfReaderEvidence.capture("reader-$theme")
            rule.onNodeWithTag("pdf-back").performClick()
            rule.onNodeWithText("‹ Library").performClick()
        }
        chooseTheme("E Ink")
    }

    private fun awaitRaster() {
        rule.waitUntil(15_000) { rule.onAllNodesWithTag("pdf-raster").fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()
    }

    private fun prepareLibraryCandidate(local: Boolean, heldOnly: Boolean) {
        if (heldOnly) {
            nav("library")
            awaitText("3 documents")
            return
        }
        listOf("Light" to "light", "Dark" to "dark", "E Ink" to "eink").forEach { (label, theme) ->
            chooseTheme(label)
            nav("library")
            awaitText("3 documents")
            if (local) capture("library-populated-$theme", theme != "dark")
        }
    }

    private fun captureLibraryCandidate(heldOnly: Boolean = false) {
        LibraryNativeFixture().use { fixture ->
            val documents = fixture.seed()
            val local = InstrumentationRegistry.getArguments().getString("vaachakQaRunId") != null
            prepareLibraryCandidate(local, heldOnly)
            val first = documents.last()
            rule.onNodeWithTag("document-${first.id}").assertIsDisplayed().performClick()
            awaitText("Document details")
            if (local && !heldOnly) capture("library-details-eink", true)
            rule.onNodeWithTag("library-remove").performScrollTo().performClick()
            awaitText("Remove document?")
            rule.onNodeWithText("Cancel").performClick()
            awaitText("Document details")
            rule.onNodeWithTag("library-remove").performScrollTo().performClick()
            rule.onNodeWithText("Remove", substring = false).performClick()
            awaitText("2 documents")
            exercisePdf(documents.first().id, heldOnly)
            nav("today")
        }
    }
}

private class LayoutChecks(private val rule: StudyRule, private val destinations: List<String>) {
    fun wide(): Boolean {
        val configuration = rule.activity.resources.configuration
        return StudyLayout.wide(configuration.screenWidthDp.toFloat(), configuration.fontScale)
    }

    fun fullyVisible(tag: String, touchTarget: Boolean = false) {
        val interaction = rule.onNodeWithTag(tag).assertIsDisplayed()
        val node = interaction.fetchSemanticsNode()
        val bounds = node.boundsInRoot
        check(bounds.width >= node.size.width - 2 && bounds.height >= node.size.height - 2) { "Clipped: $tag" }
        if (touchTarget) {
            val minimum = StudyLayout.MIN_TARGET_DP * rule.activity.resources.displayMetrics.density
            check(bounds.width >= minimum - 2 && bounds.height >= minimum - 2) { "Small touch target: $tag" }
        }
    }

    fun checkNavigation() {
        val expected = if (wide()) "nav-rail" else "nav-bottom"
        rule.onNodeWithTag(expected).assertIsDisplayed()
        rule.onNodeWithTag(if (wide()) "nav-bottom" else "nav-rail").assertDoesNotExist()
        destinations.forEach { fullyVisible("nav-$it", touchTarget = true) }
        fullyVisible("nav-settings", touchTarget = true)
        fullyVisible("nav-profile", touchTarget = true)
        val navBounds = rule.onNodeWithTag(expected).fetchSemanticsNode().boundsInRoot
        val settingsBounds = rule.onNodeWithTag("nav-settings").fetchSemanticsNode().boundsInRoot
        check(settingsBounds.bottom <= navBounds.top + 2) { "Settings must remain in header" }
        val content = rule.onNodeWithTag("screen-today").fetchSemanticsNode().boundsInRoot
        if (wide()) check(navBounds.right <= content.left + 2) { "Rail overlaps content" }
        else check(navBounds.top >= content.bottom - 2) { "Bottom navigation overlaps content" }
    }

}
