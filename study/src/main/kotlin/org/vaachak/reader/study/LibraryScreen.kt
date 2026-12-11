package org.vaachak.reader.study

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.vaachak.study.core.DocumentFilter
import org.vaachak.study.core.DocumentSort
import org.vaachak.study.core.EpubSession
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.LibraryRules
import org.vaachak.study.core.Profile

internal data class LibraryCallbacks(
    val pick: () -> Unit,
    val remove: (String) -> Unit,
    val cancel: () -> Unit,
    val dismiss: () -> Unit,
    val reader: ((LibraryDocument) -> PdfReaderController)? = null,
    val epub: (suspend (LibraryDocument) -> EpubSession)? = null,
    val workspaces: (() -> Unit)? = null,
    val manage: ((LibraryDocument) -> Unit)? = null,
    val allDocuments: (() -> Unit)? = null,
)

@Composable
internal fun LibraryScreen(profile: Profile, wide: Boolean, actions: LibraryActions) {
    val records by remember(profile.id) {
        actions.documents(profile.id).map<List<LibraryDocument>, LibraryLoad> { LibraryLoad.Ready(it) }
            .catch { emit(LibraryLoad.Failed) }
    }.collectAsStateWithLifecycle(initialValue = LibraryLoad.Loading)
    val operation by actions.operation.collectAsStateWithLifecycle()
    val picker = rememberLibraryPicker(profile.id, actions)
    val callbacks = LibraryCallbacks(pick = picker.importFile, remove = { actions.remove(profile.id, it) },
        cancel = actions::cancel, dismiss = actions::dismiss, reader = actions::reader, epub = actions::epub)
    when (val loaded = records) {
        is LibraryLoad.Ready -> ManagedLibraryPanel(
            LibraryPanelData(profile, loaded.documents.filter { it.profileId == profile.id }, wide, operation),
            callbacks, actions, picker,
        )
        LibraryLoad.Loading -> Text("Loading local library…", Modifier.padding(16.dp))
        LibraryLoad.Failed -> Text("Library could not load. Reopen Library to retry.", Modifier.padding(16.dp))
    }
}

private sealed interface LibraryLoad {
    data class Ready(val documents: List<LibraryDocument>) : LibraryLoad
    data object Loading : LibraryLoad
    data object Failed : LibraryLoad
}

internal data class LibrarySelection(
    val filter: DocumentFilter = DocumentFilter.ALL,
    val query: String = "",
    val sort: DocumentSort = DocumentSort.RECENT,
    val grid: Boolean = true,
)

internal data class LibraryPanelData(
    val profile: Profile,
    val documents: List<LibraryDocument>,
    val wide: Boolean,
    val operation: LibraryOperation,
    val workspaceName: String? = null,
)

@Composable
internal fun LibraryPanel(
    data: LibraryPanelData,
    callbacks: LibraryCallbacks,
    scroll: LazyGridState = rememberLazyGridState(),
) {
    val documents = data.documents
    val wide = data.wide
    val operation = data.operation
    var filter by rememberSaveable { mutableStateOf(DocumentFilter.ALL) }
    var query by remember(data.profile.id) { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(DocumentSort.RECENT) }
    var grid by rememberSaveable { mutableStateOf(true) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var importing by rememberSaveable { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    val selection = LibrarySelection(filter, query, sort, grid)
    val visible = remember(documents, selection) { LibraryRules.visible(documents, filter, query, sort) }
    val detail = documents.firstOrNull { it.id == selected }
    val choose: (LibrarySelection) -> Unit = { next ->
        filter = next.filter
        query = next.query
        sort = next.sort
        grid = next.grid
    }
    LaunchedEffect(selection) { scroll.scrollToItem(0) }
    BackHandler(detail != null && !reading) { selected = null }
    if (detail != null) {
        SelectedDocument(data, detail, callbacks, { selected = null }) { reading = true }
    } else {
        LibraryBrowser(
            LibraryBrowserData(documents.isEmpty() && data.workspaceName == null, visible, selection, operation,
                data.profile.id, wide, data.workspaceName),
            scroll, LibraryBrowserActions(choose, { importing = true }, { selected = it }), callbacks,
        )
    }
    val readerDocument = detail?.takeUnless { it.pendingRemoval }
    if (reading && readerDocument != null) {
        LibraryReader(readerDocument, callbacks) { reading = false }
    }
    LaunchedEffect(detail?.id, detail?.pendingRemoval) {
        if (detail == null || detail.pendingRemoval) reading = false
    }
    if (importing) ImportDocumentDialog({ importing = false }) {
        importing = false
        callbacks.pick()
    }
}

@Composable
private fun SelectedDocument(data: LibraryPanelData, document: LibraryDocument, callbacks: LibraryCallbacks,
                             back: () -> Unit, open: () -> Unit) {
    val available = readerAvailable(document, callbacks)
    LibraryDetails(data.profile, document, data.operation.busy, LibraryDetailActions(
        onBack = back, open = open.takeIf { available },
        manage = callbacks.manage?.let { action -> { action(document) } },
        remove = { callbacks.remove(document.id); back() },
    ))
}

private fun readerAvailable(document: LibraryDocument, callbacks: LibraryCallbacks): Boolean = when (document.format) {
    "PDF" -> callbacks.reader != null
    "EPUB" -> callbacks.epub != null
    else -> false
}

@Composable
private fun LibraryReader(document: LibraryDocument, callbacks: LibraryCallbacks, dismiss: () -> Unit) {
    when (document.format) {
        "PDF" -> callbacks.reader?.let { PdfReaderDialog(document, it, dismiss) }
        "EPUB" -> callbacks.epub?.let { EpubReaderDialog(document, it, dismiss) }
    }
}

@Composable
private fun ImportDocumentDialog(dismiss: () -> Unit, pick: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Import document") }, text = {
        Text("Choose a PDF or EPUB. Study makes a private local copy and keeps your original file unchanged.")
    }, confirmButton = { Button(onClick = pick) { Text("Choose file") } },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

private data class LibraryBrowserData(
    val empty: Boolean,
    val visible: List<LibraryDocument>,
    val selection: LibrarySelection,
    val operation: LibraryOperation,
    val profileId: String,
    val wide: Boolean,
    val workspaceName: String?,
)

private data class LibraryBrowserActions(
    val choose: (LibrarySelection) -> Unit,
    val onImport: () -> Unit,
    val open: (String) -> Unit,
)

private const val LARGE_FONT_SCALE = 1.3f
private const val WIDE_COLUMNS = 3
private const val COMPACT_COLUMNS = 2

@Composable
private fun LibraryBrowser(data: LibraryBrowserData, scroll: LazyGridState,
                           actions: LibraryBrowserActions, callbacks: LibraryCallbacks) {
    val (choose, onImport, open) = actions
    BoxWithConstraints(Modifier.fillMaxSize().padding(16.dp)) {
        val font = LocalDensity.current.fontScale
        val compact = maxHeight < 560.dp || font >= LARGE_FONT_SCALE
        val columns = when {
            !data.selection.grid || font >= LARGE_FONT_SCALE -> 1
            data.wide -> WIDE_COLUMNS
            else -> COMPACT_COLUMNS
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!compact) LibraryControls(data, choose, onImport, callbacks)
            // The header is scrollable only in a short/large-font viewport. The
            // item source is the already-filtered collection in both layouts.
            LazyVerticalGrid(columns = GridCells.Fixed(columns), state = scroll,
                modifier = Modifier.weight(1f).testTag("library-results"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (compact) item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LibraryControls(data, choose, onImport, callbacks)
                    }
                }
                if (data.visible.isEmpty()) item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    LibraryEmpty(data.empty, data.operation.busy, onImport, data.workspaceName != null) {
                        choose(data.selection.copy(filter = DocumentFilter.ALL, query = ""))
                    }
                }
                items(data.visible, key = { it.id }) { document ->
                    LibraryCard(document, data.selection.grid) { open(document.id) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryControls(data: LibraryBrowserData, choose: (LibrarySelection) -> Unit,
                            onImport: () -> Unit, callbacks: LibraryCallbacks) {
    val selection = data.selection
    ScreenTitle(Destination.LIBRARY)
    Text("Your local documents", style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onImport, enabled = !data.operation.busy,
            modifier = Modifier.heightIn(min = 48.dp).testTag("library-import")) {
            Text("Import")
        }
        OutlinedButton(onClick = { callbacks.workspaces?.invoke() },
            enabled = callbacks.workspaces != null && !data.operation.busy,
            modifier = Modifier.heightIn(min = 48.dp).testTag("library-workspaces")) { Text("Workspaces") }
    }
    data.workspaceName?.let { name ->
        Text("Workspace: $name", Modifier.testTag("library-workspace-name"))
        TextButton(onClick = { callbacks.allDocuments?.invoke() }) { Text("Show all documents") }
    }
    if (data.operation.busy) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        TextButton(onClick = callbacks.cancel) { Text("Cancel operation") }
    }
    if (data.operation.profile == data.profileId && data.operation.message != null) {
        Text(data.operation.message, Modifier.testTag("library-notice"))
        TextButton(onClick = callbacks.dismiss) { Text("Dismiss message") }
    }
    HorizontalDivider()
    OutlinedTextField(selection.query, { choose(selection.copy(query = it.take(LibraryRules.MAX_NAME))) },
        modifier = Modifier.fillMaxWidth().testTag("library-search"), singleLine = true,
        label = { Text("Search library") }, placeholder = { Text("Titles, authors, filenames") })
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DocumentFilter.entries.forEach { filter ->
            FilterChip(selected = selection.filter == filter, onClick = { choose(selection.copy(filter = filter)) },
                label = { Text(if (filter == DocumentFilter.ALL) "All" else filter.name) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("filter-${filter.name.lowercase()}"))
        }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { choose(selection.copy(grid = !selection.grid)) },
            modifier = Modifier.testTag("library-view")) { Text(if (selection.grid) "List view" else "Grid view") }
        TextButton(onClick = { choose(selection.copy(sort = if (selection.sort == DocumentSort.RECENT)
            DocumentSort.TITLE else DocumentSort.RECENT)) }, modifier = Modifier.testTag("library-sort")) {
            Text(if (selection.sort == DocumentSort.RECENT) "Recently added" else "Title A–Z")
        }
    }
    Text("${data.visible.size} documents", Modifier.testTag("library-count"),
        style = MaterialTheme.typography.titleMedium)
}
