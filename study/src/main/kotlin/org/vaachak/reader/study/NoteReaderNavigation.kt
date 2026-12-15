package org.vaachak.reader.study

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.ReaderSourceAnchor

/** Captures only a validated reader anchor, not a private note or a guessed selection range. */
@Composable
internal fun ReaderNoteAction(tag: String, enabled: Boolean, anchor: suspend () -> ReaderSourceAnchor) {
    val route = LocalNotesRoute.current ?: return
    ReaderAnchorAction(tag, enabled, anchor, ReaderAnchorText.NOTE) { route.fromReader(it) }
}

internal enum class ReaderAnchorText(val label: String, val failure: String) {
    NOTE("Add note", "Reader position unavailable. No note was created."),
    CARD("Add card", "Reader position unavailable. No learning record was created."),
    TUTOR("Link to Tutor", "Reader position unavailable. No Tutor record was created."),
}

/** Shared acquisition UI; each call retains independent state and its own destination callback. */
@Composable
internal fun ReaderAnchorAction(
    tag: String, enabled: Boolean, anchor: suspend () -> ReaderSourceAnchor,
    text: ReaderAnchorText, onAnchor: (ReaderSourceAnchor) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Button(enabled = enabled && !busy, modifier = Modifier.heightIn(min = 48.dp).testTag(tag), onClick = {
        busy = true
        failed = false
        scope.launch {
            try { onAnchor(anchor()) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { failed = true }
            finally { busy = false }
        }
    }) { Text(text.label) }
    if (failed) Text(text.failure)
}

/** Exact edition must still be present. A fresh reader revalidates the anchor on entry. */
@Composable
internal fun LinkedNoteReader(anchor: ReaderSourceAnchor, actions: LibraryActions, dismiss: () -> Unit) {
    val edition = anchor.edition
    val records by remember(edition) {
        actions.documents(edition.profileId).map<List<LibraryDocument>, List<LibraryDocument>?> { it }
            .catch { emit(emptyList()) }
    }.collectAsStateWithLifecycle(initialValue = null)
    val document = records?.singleOrNull { it.id == edition.documentId && it.profileId == edition.profileId &&
        it.sha256 == edition.sha256 && !it.pendingRemoval }
    if (records == null || document == null) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Original source", style = MaterialTheme.typography.titleLarge)
            Text(if (records == null) "Checking source edition…" else "Original source unavailable.")
            Text("Saved notes are retained. Only the original library record and exact edition can restore a link.")
            NoteButton("Return to Library", "notes-source-back", action = dismiss)
        }
    } else SourceReader(anchor, document, actions, dismiss)
}

@Composable
private fun SourceReader(anchor: ReaderSourceAnchor, document: LibraryDocument,
                         actions: LibraryActions, dismiss: () -> Unit) {
    when (anchor) {
        is ReaderSourceAnchor.Pdf -> if (document.format == "PDF") {
            PdfReaderDialog(document, { actions.reader(it).also { controller -> controller.initialAnchor(anchor) } },
                dismiss)
        } else SourceUnavailable(dismiss)
        is ReaderSourceAnchor.Epub -> if (document.format == "EPUB") {
            EpubReaderDialog(document, actions::epub, anchor, dismiss)
        } else SourceUnavailable(dismiss)
    }
}

@Composable
private fun SourceUnavailable(dismiss: () -> Unit) {
    Text("Source format changed. No automatic relocation.")
    NoteButton("Return to Library", "notes-source-back", action = dismiss)
}
