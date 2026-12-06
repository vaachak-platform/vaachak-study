package org.vaachak.reader.study

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.runner.RunWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.vaachak.study.core.DisplayMode
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.Profile

@RunWith(AndroidJUnit4::class)
class LibraryFilterTest {
    @get:Rule val rule = createComposeRule()
    private val profile = Profile("test", "Research", true)
    private fun document(i: Int, format: String) = LibraryDocument("$format-$i", profile.id,
        "$format-$i", format, "file-$i.$format", "$format title $i", "Author $i", 1024, i.toLong())
    private val mixed = (1..100).flatMap { listOf(document(it, "PDF"), document(it, "EPUB")) }
    private var documents by mutableStateOf(mixed)
    private lateinit var scroll: LazyGridState
    private lateinit var focus: FocusManager
    private var keyboard: SoftwareKeyboardController? = null

    @Test fun gridAndListFilterExactlyAndResetScroll() {
        rule.setContent {
            scroll = rememberLazyGridState()
            focus = LocalFocusManager.current
            keyboard = LocalSoftwareKeyboardController.current
            StudyTheme(DisplayMode.E_INK) {
                LibraryPanel(
                    LibraryPanelData(profile, documents, LocalDensity.current.density < 2f, LibraryOperation()),
                    LibraryCallbacks({}, {}, {}, {}), scroll,
                )
            }
        }
        count(200)
        filter("pdf", 100)
        bottom(99, "PDF-1")
        filter("epub", 100)
        bottom(99, "EPUB-1")
        rule.onNodeWithTag("library-view").performClick()
        count(100)
        assertAtTop()
        bottom(99, "EPUB-1")
        filter("pdf", 100)
        rule.runOnIdle { documents = mixed + document(101, "EPUB") }
        count(100)
        rule.onNodeWithTag("library-search").performTextReplacement("file-7.PDF")
        rule.runOnIdle { focus.clearFocus(); keyboard?.hide() }
        count(1)
        rule.onNodeWithTag("document-PDF-7").assertIsDisplayed()
        rule.onNodeWithTag("library-search").performTextReplacement("")
        rule.runOnIdle { focus.clearFocus(); keyboard?.hide() }
        rule.runOnIdle { documents = mixed.filter { it.format == "EPUB" } }
        count(0)
        rule.onNodeWithText("No matching documents").assertIsDisplayed()
        rule.runOnIdle {
            assertEquals(1, scroll.layoutInfo.totalItemsCount) // One real empty-state item.
            assertFalse(scroll.canScrollForward)
        }
        filter("all", 100)
    }

    private fun count(expected: Int) {
        rule.onNodeWithText("$expected documents").assertIsDisplayed()
        rule.runOnIdle { assertEquals(if (expected == 0) 1 else expected, scroll.layoutInfo.totalItemsCount) }
    }

    private fun assertAtTop() = rule.runOnIdle { assertEquals(0, scroll.firstVisibleItemIndex) }

    private fun filter(name: String, expected: Int) {
        rule.onNodeWithTag("filter-$name").performClick()
        count(expected)
        assertAtTop()
    }

    private fun bottom(index: Int, id: String) {
        rule.onNodeWithTag("library-results").performScrollToIndex(index)
        rule.onNodeWithTag("document-$id").assertIsDisplayed()
        rule.runOnIdle {
            assertTrue(scroll.layoutInfo.visibleItemsInfo.any { it.key == id })
            assertFalse(scroll.canScrollForward)
        }
    }
}
