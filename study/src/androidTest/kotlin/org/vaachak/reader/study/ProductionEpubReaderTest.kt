package org.vaachak.reader.study

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import kotlinx.coroutines.flow.first
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.StudyDatabase

@RunWith(AndroidJUnit4::class)
class ProductionEpubReaderTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun assertEpubGeometry() {
        val strip = rule.onNodeWithTag("epub-action-strip").fetchSemanticsNode().boundsInRoot
        val canvas = rule.onNodeWithTag("epub-canvas").fetchSemanticsNode().boundsInRoot
        val footer = rule.onNodeWithTag("epub-footer").fetchSemanticsNode().boundsInRoot
        check(strip.bottom <= canvas.top && canvas.bottom <= footer.top && canvas.height > 0f)
        rule.onNodeWithTag("epub-create-note").assertIsDisplayed()
    }

    @Test fun referenceCorpusAndReaderControls() {
        val held = InstrumentationRegistry.getArguments().getString("vaachakQaHeldFrame")
        check(held == null || held == "V17") { "Unexpected held-frame argument for EPUB workflow" }
        if (held != null) QaFrames.recordIdentity()
        val registry = InstrumentationRegistry.getInstrumentation()
        val db = StudyDatabase.open(registry.targetContext)
        val repository = LibraryRepository(db, registry.targetContext, Dispatchers.IO)
        val entries = mutableListOf<LibraryDocument>()
        try {
            awaitTag("nav-library")
            var profile: String? = null
            rule.waitUntil(15_000) {
                profile = runBlocking { db.profiles().observe().firstActive() }
                profile != null
            }
            val id = checkNotNull(profile)
            listOf("pg14474.epub", "pg25509.epub", "pg52091.epub", "long.epub").forEach { name ->
                entries += runBlocking {
                    val result = repository.importStream(id, name) { registry.context.assets.open("s024d/$name") }
                    (result as ImportResult.Added).document
                }
            }
            click("nav-library")
            if (held == "V17") {
                open(entries.first())
                assertEpubGeometry()
                capture("epub-corpus-candle")
                exitReader()
                return
            }
            entries.take(3).forEachIndexed { i, document ->
                open(document)
                capture("epub-corpus-${listOf("candle", "science", "geometry")[i]}")
                click("epub-next")
                waitSaved()
                rule.onNodeWithText("Chapter 2 of ${listOf(4, 7, 12)[i]}").assertIsDisplayed()
                capture("epub-corpus-${listOf("candle", "science", "geometry")[i]}-second")
                exitReader()
            }
            exercise(entries.last())
            exerciseLifecycle(entries.last())
        } finally {
            runBlocking { entries.forEach { repository.remove(it.profileId, it.id) } }
            db.close()
        }
    }

    private suspend fun kotlinx.coroutines.flow.Flow<List<org.vaachak.study.core.Profile>>.firstActive(): String? =
        first().singleOrNull { it.active }?.id

    private fun awaitTag(tag: String) = rule.waitUntil(30_000) {
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }
    private fun click(tag: String) {
        if (tag in setOf("epub-contents", "epub-bookmarks", "epub-display")) {
            rule.onNodeWithTag("epub-more-tools").performClick()
        }
        awaitTag(tag)
        val node = rule.onNodeWithTag(tag)
        if (tag in setOf("epub-find", "epub-hit-0", "epub-remove-0",
            "epub-larger")) node.performScrollTo()
        node.performClick()
    }
    private fun waitSaved() = rule.waitUntil(30_000) {
        rule.onAllNodesWithText("Reading position saved · approximate").fetchSemanticsNodes().isNotEmpty()
    }
    private fun open(document: LibraryDocument) {
        awaitTag("library-results")
        rule.onNodeWithTag("library-results").performScrollToKey(document.id)
        click("document-${document.id}")
        awaitTag("epub-open")
        rule.onNodeWithTag("epub-open").performScrollTo().performClick()
        waitSaved()
        rule.onNodeWithTag("epub-web").assertIsDisplayed()
    }
    private fun exitReader() {
        click("epub-back")
        awaitSessionClosed()
        rule.onNodeWithTag("epub-open").assertIsDisplayed()
        rule.onNodeWithText("‹ Library").performClick()
    }
    private fun awaitSessionClosed() {
        val cache = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        rule.waitUntil(30_000) { !File(cache, "study-epub-session-v1").exists() }
        rule.waitUntil(30_000) { rule.onAllNodesWithTag("epub-reader").fetchSemanticsNodes().isEmpty() }
    }
    private fun exerciseLifecycle(document: LibraryDocument) {
        open(document)
        click("epub-focus")
        click("epub-focus")
        click("epub-contents")
        click("epub-panel-close")
        click("epub-prev")
        waitSaved()
        click("epub-next")
        // Close while the replacement chapter may still be loading.
        exitReader()
        open(document)
        rule.activityRule.scenario.recreate()
        awaitTag("nav-library")
        awaitSessionClosed()
    }
    private fun exercise(document: LibraryDocument) {
        open(document)
        verifyControlSemantics()
        assertEpubGeometry()
        capture("epub-reader")
        click("epub-contents")
        capture("epub-contents")
        click("epub-panel-close")
        click("epub-next")
        waitSaved()
        click("epub-bookmarks")
        click("epub-add-bookmark")
        awaitTag("epub-bookmark-0")
        capture("epub-bookmarks")
        click("epub-panel-close")
        click("epub-search")
        awaitTag("epub-query")
        rule.onNodeWithTag("epub-query").performTextReplacement("vaachakneedle")
        click("epub-find")
        awaitTag("epub-hit-0")
        capture("epub-search")
        click("epub-hit-0")
        waitSaved()
        click("epub-display")
        click("epub-larger")
        click("epub-panel-close")
        waitSaved()
        click("epub-display")
        rule.onNodeWithText("Text size 120%").assertIsDisplayed()
        capture("epub-display")
        click("epub-panel-close")
        click("epub-focus")
        capture("epub-focus")
        click("epub-focus")
        exitReader()
        open(document)
        rule.onNodeWithText("Chapter 2 of 2").assertIsDisplayed()
        capture("epub-resume")
        click("epub-display")
        rule.onNodeWithText("Text size 120%").assertIsDisplayed()
        click("epub-panel-close")
        click("epub-bookmarks")
        awaitTag("epub-bookmark-0")
        click("epub-remove-0")
        click("epub-panel-close")
        exitReader()
    }
    private fun verifyControlSemantics() {
        val labels = mapOf("epub-back" to "Back", "epub-focus" to "Focus",
            "epub-search" to "Search", "epub-more-tools" to "More tools")
        labels.forEach { (tag, label) ->
            rule.onNodeWithTag(tag).assert(hasClickAction() and hasText(label)).assertIsDisplayed()
        }
        rule.onNodeWithTag("epub-more-tools").performClick()
        mapOf("contents" to "Contents", "bookmarks" to "Bookmarks", "display" to "Display").forEach { (tag, label) ->
            rule.onNodeWithTag("epub-$tag").assert(hasClickAction() and hasText(label)).assertIsDisplayed()
        }
        rule.onNodeWithTag("epub-contents").performClick()
        click("epub-panel-close")
    }
    private fun capture(name: String) {
        rule.waitForIdle()
        EpubCandidateEvidence.capture(name)
    }
}
