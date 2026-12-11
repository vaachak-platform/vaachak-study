package org.vaachak.reader.study

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.vaachak.study.core.HybridAppearance
import org.vaachak.study.core.ReaderFamily
import org.vaachak.study.core.ReaderPaper
import org.vaachak.study.core.ReaderSpacing

private const val SELECTED = " · Selected"

private const val MAX_VISIBLE_CONTENT_DEPTH = 4
private const val CONTENT_INDENT_DP = 8
private const val SEARCH_QUERY_LIMIT = 100

@Composable
internal fun EpubTools(panel: EpubPanel, model: EpubReaderController, modifier: Modifier, close: () -> Unit) {
    Column(modifier.padding(8.dp)) {
        EpubButton("Close panel", "epub-panel-close", action = close)
        when (panel) {
            EpubPanel.CONTENTS -> LazyColumn {
                itemsIndexed(model.session.contents) { index, item ->
                    Column(Modifier.padding(start = (item.depth
                        .coerceAtMost(MAX_VISIBLE_CONTENT_DEPTH) * CONTENT_INDENT_DP).dp)) {
                        EpubButton(item.label, "epub-toc-$index", !model.busy) { model.navigate(item.target); close() }
                    }
                }
            }
            EpubPanel.SEARCH -> EpubSearch(model, close)
            EpubPanel.BOOKMARKS -> EpubBookmarks(model, close)
            EpubPanel.DISPLAY -> EpubDisplay(model)
        }
    }
}

@Composable
private fun EpubSearch(model: EpubReaderController, close: () -> Unit) {
    var query by remember { mutableStateOf(model.searchedQuery) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LazyColumn {
        item {
            OutlinedTextField(query, { query = it.take(SEARCH_QUERY_LIMIT) },
                Modifier.fillMaxWidth().testTag("epub-query"),
                label = { Text("Search book") }, singleLine = true)
            EpubButton("Find", "epub-find", query.isNotBlank() && !model.busy) {
                focus.clearFocus()
                keyboard?.hide()
                model.tools.search(query.trim())
            }
            if (model.hits != null) Text(if (model.hits.orEmpty().isEmpty()) "No results" else
                "${model.hits.orEmpty().size} matches (up to 100)")
        }
        itemsIndexed(model.hits.orEmpty()) { i, hit ->
            EpubButton(hit.label, "epub-hit-$i", !model.busy && model.searchedQuery.isNotEmpty()) {
                model.navigate(hit.target, model.searchedQuery)
                close()
            }
        }
    }
}

@Composable
private fun EpubBookmarks(model: EpubReaderController, close: () -> Unit) {
    LazyColumn {
        item {
            EpubButton("Add bookmark", "epub-add-bookmark", model.ready && !model.busy) {
                model.tools.addBookmark(model.bookmarkTarget) }
            ReaderNoteAction("epub-create-note", model.ready && !model.busy) {
                model.session.source.anchor(checkNotNull(model.bookmarkTarget))
            }
            if (model.bookmarks.isEmpty()) Text("No bookmarks yet")
        }
        itemsIndexed(model.bookmarks) { index, record ->
            val target = record.target
            if (target != null) EpubButton(model.session.chapters[target.chapter], "epub-bookmark-$index",
                !model.busy) {
                model.navigate(target); close()
            } else Text("Saved location unavailable")
            EpubButton("Remove bookmark ${index + 1}", "epub-remove-$index", !model.busy) {
                model.tools.removeBookmark(record.id) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpubDisplay(model: EpubReaderController) {
    val value = model.appearance
    LazyColumn {
        item {
            Text("Text size ${value.zoom}%")
            Row {
                EpubButton("Smaller text", "epub-smaller", !model.busy && value.zoom > HybridAppearance.MIN_ZOOM) {
                    model.changeDisplay(value.copy(zoom = value.zoom - HybridAppearance.ZOOM_STEP))
                }
                EpubButton("Larger text", "epub-larger", !model.busy && value.zoom < HybridAppearance.MAX_ZOOM) {
                    model.changeDisplay(value.copy(zoom = value.zoom + HybridAppearance.ZOOM_STEP))
                }
            }
        }
        item {
            Text("Font family")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ReaderFamily.entries.forEachIndexed { i, family ->
                    EpubButton(family.name + if (family == value.family) SELECTED else "",
                        "epub-family-$i", !model.busy) { model.changeDisplay(value.copy(family = family)) }
                }
            }
        }
        item {
            Text("Line spacing")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ReaderSpacing.entries.forEachIndexed { i, spacing ->
                    EpubButton(spacing.name + if (spacing == value.spacing) SELECTED else "",
                        "epub-spacing-$i", !model.busy) { model.changeDisplay(value.copy(spacing = spacing)) }
                }
            }
        }
        item {
            Text("Page theme")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ReaderPaper.entries.forEachIndexed { i, paper ->
                    EpubButton(paper.name + if (paper == value.paper) SELECTED else "",
                        "epub-paper-$i", !model.busy) { model.changeDisplay(value.copy(paper = paper)) }
                }
            }
        }
        item { Text("Saved per profile. Reading position is approximate after reflow.") }
    }
}
