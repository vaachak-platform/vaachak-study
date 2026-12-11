package org.vaachak.reader.study

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.vaachak.study.core.PdfPageText
import org.vaachak.study.core.PdfReaderSession
import org.vaachak.study.core.PdfSearchResult

private const val QUERY_LIMIT = 100
private enum class PdfTool { BOOKMARKS, SEARCH, TEXT }

private class PdfToolsState {
    var tab by mutableStateOf(PdfTool.BOOKMARKS)
    var bookmarks by mutableStateOf<List<Int>>(emptyList())
    var bookmarksLoaded by mutableStateOf(false)
    var query by mutableStateOf("")
    var result by mutableStateOf<PdfSearchResult?>(null)
    var pageText by mutableStateOf<PdfPageText?>(null)
    var busy by mutableStateOf(false)
    var error by mutableStateOf(false)

    suspend fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = false
        try { action() }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = true }
        finally { busy = false }
    }
}

@Composable
internal fun PdfReaderTools(session: PdfReaderSession, page: Int, dismiss: () -> Unit, navigate: (Int) -> Unit) {
    val state = remember(session, page) { PdfToolsState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(state) { state.run {
        state.bookmarks = session.bookmarks()
        state.bookmarksLoaded = true
    } }
    AlertDialog(onDismissRequest = dismiss, title = { Text("PDF study tools") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.verticalScroll(rememberScrollState()).testTag("pdf-study-panel")) {
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                PdfTool.entries.forEach { tab ->
                    TextButton(enabled = !state.busy, onClick = { state.tab = tab },
                        modifier = Modifier.testTag("pdf-tool-${tab.name.lowercase()}")) {
                        Text(tab.name.lowercase().replaceFirstChar { it.uppercase() })
                    }
                }
            }
            ReaderNoteAction("pdf-create-note", !state.busy) { session.anchor(page) }
            if (state.error) Text("Operation failed. Close and reopen tools to retry.")
            if (state.busy) Text("Working…")
            when (state.tab) {
                PdfTool.BOOKMARKS -> PdfBookmarkPanel(state, page, navigate) {
                    scope.launch { state.run {
                        session.setBookmark(page, page !in state.bookmarks)
                        state.bookmarks = session.bookmarks()
                    } }
                }
                PdfTool.SEARCH -> PdfSearchPanel(state, session, navigate) { start ->
                    scope.launch { state.run {
                        state.result = null
                        state.result = session.search(state.query.trim(), start)
                    } }
                }
                PdfTool.TEXT -> PdfTextPanel(state, session.textAvailable, page) {
                    scope.launch { state.run { state.pageText = session.pageText(page) } }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Close") } })
}

@Composable
private fun PdfBookmarkPanel(state: PdfToolsState, page: Int, navigate: (Int) -> Unit, toggle: () -> Unit) {
    TextButton(onClick = toggle, enabled = !state.busy && state.bookmarksLoaded,
        modifier = Modifier.testTag("pdf-bookmark-toggle")) {
        Text(if (page in state.bookmarks) "Remove current bookmark" else "Bookmark page ${page + 1}")
    }
    if (state.bookmarksLoaded && state.bookmarks.isEmpty()) Text("No saved bookmarks")
    PdfPageList(state.bookmarks, navigate)
}

@Composable
private fun PdfSearchPanel(state: PdfToolsState, session: PdfReaderSession, navigate: (Int) -> Unit,
                           search: (Int) -> Unit) {
    if (!session.textAvailable) { Text("PDF search requires Android 15 or newer."); return }
    OutlinedTextField(state.query, { state.query = it.take(QUERY_LIMIT); state.result = null },
        enabled = !state.busy, singleLine = true, label = { Text("Find text") },
        modifier = Modifier.fillMaxWidth().testTag("pdf-search-query"))
    TextButton(enabled = !state.busy && state.query.isNotBlank(), onClick = { search(0) },
        modifier = Modifier.testTag("pdf-search-start")) { Text("Search from beginning") }
    state.result?.let { result ->
        Text("Pages ${result.firstPage + 1}–${result.nextPage} of ${session.pageCount}")
        if (result.matchingPages.isEmpty()) Text("No matching pages in this range")
        PdfPageList(result.matchingPages, navigate)
        if (result.nextPage < session.pageCount) {
            TextButton(enabled = !state.busy, onClick = { search(result.nextPage) }) { Text("Search next pages") }
        }
    }
    Text("Scanned image-only pages may have no searchable text.")
}

@Composable
private fun PdfTextPanel(state: PdfToolsState, available: Boolean, page: Int, load: () -> Unit) {
    if (!available) { Text("PDF text requires Android 15 or newer."); return }
    TextButton(enabled = !state.busy, onClick = load, modifier = Modifier.testTag("pdf-text-load")) {
        Text("Read text on page ${page + 1}")
    }
    state.pageText?.let { value ->
        if (value.truncated) Text("Page text shortened to the supported limit.")
        if (value.text.isBlank()) Text("No extractable text on this page")
        else LazyColumn(Modifier.heightIn(max = 200.dp)) {
            item { SelectionContainer { Text(value.text, Modifier.testTag("pdf-extracted-text")) } }
        }
    }
}

@Composable
private fun PdfPageList(pages: List<Int>, navigate: (Int) -> Unit) {
    LazyColumn(Modifier.heightIn(max = 180.dp)) {
        items(pages, key = { it }) { page ->
            TextButton(onClick = { navigate(page) }, modifier = Modifier.testTag("pdf-tool-page-$page")) {
                Text("Page ${page + 1}")
            }
        }
    }
}
