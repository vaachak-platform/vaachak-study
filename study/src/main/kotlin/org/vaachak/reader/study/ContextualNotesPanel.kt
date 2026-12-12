package org.vaachak.reader.study

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.vaachak.study.core.ReaderSourceAnchor

/** The original reader is disposed before entering this protected composition. */
@Composable
internal fun ContextualNotesPanel(profile: String, model: NotesUiModel, route: LinkedNoteContext) {
    val privacy = LocalNotesPrivacy.current
    DisposableEffect(profile, model) { onDispose { model.close() } }
    LaunchedEffect(route.anchor) {
        if (route.takeQuickEntry()) enterLinked(profile, model, route, privacy)
    }
    val cancel: () -> Unit = {
        if (!model.busy) {
            if (model.dirty) model.cancelEditor() else route.cancel()
        }
    }
    BackHandler { cancel() }
    Column(Modifier.fillMaxSize().padding(16.dp).testTag("linked-note-context"),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Add note", style = MaterialTheme.typography.titleLarge)
        model.message?.let { Text(it, Modifier.testTag("notes-message")) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val split = StudyLayout.wide(maxWidth.value, LocalDensity.current.fontScale)
            if (split) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { LinkedSourceSummary(route) }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    LinkedProtectedBody(profile, model, route, privacy)
                }
            } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinkedSourceSummary(route)
                LinkedProtectedBody(profile, model, route, privacy)
            }
        }
        if (!model.busy && model.confirmation == null && model.notebookEdit == null) {
            LinkedNoteFooter(model, route, cancel)
        }
    }
}

@Composable
private fun LinkedSourceSummary(route: LinkedNoteContext) {
    OutlinedCard(Modifier.fillMaxWidth().testTag("linked-source-summary")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Original source", style = MaterialTheme.typography.titleMedium)
            Text(sourceLabel(route.anchor), style = MaterialTheme.typography.bodyMedium)
            Text("Save & return reopens this edition at the admitted position. Reader is closed while editing.")
        }
    }
}

@Composable
private fun LinkedProtectedBody(profile: String, model: NotesUiModel, route: LinkedNoteContext,
                                privacy: NotesPrivacy?) {
    if (!model.opened) NotesEntry(privacy != null) { enterLinked(profile, model, route, privacy) }
    else if (model.busy) Text("Working…")
    else CompositionLocalProvider(LocalSaveableStateRegistry provides null) { LinkedNoteBody(model, route) }
}

private fun enterLinked(profile: String, model: NotesUiModel, route: LinkedNoteContext, privacy: NotesPrivacy?) {
    if (privacy == null) return
    privacy.protect()
    if (model.enter(profile, browse = false, revoked = route::revoked)) {
        route.acknowledge()
        model.startLinkedDraft(route.anchor, route.suggestedNotebook)
    }
}

@Composable
private fun LinkedNoteBody(model: NotesUiModel, route: LinkedNoteContext) {
    val confirmation = model.confirmation
    val editor = model.editor
    when {
        confirmation != null -> NotesConfirm(model, confirmation, route::cancel)
        editor != null -> {
            LinkedNotebookChooser(model)
            if (editor.draft.ink != null) {
                InkEditorFields(model, editor)
                NoteButton("Lock notes", "notes-lock") { model.close() }
            } else {
                NoteButton("Handwritten note", "notes-linked-ink", editor.draft.excerpt.isEmpty()) { model.chooseInk() }
                if (route.anchor is ReaderSourceAnchor.Pdf) {
                    NoteButton("PDF page markup", "notes-linked-markup", editor.draft.excerpt.isEmpty()) {
                        model.chooseMarkup()
                    }
                }
                NoteDraftFields(editor.draft, model::draft)
            }
            Text("Linked reader position (not exact text selection).")
            Text("Save before leaving. Locking or backgrounding discards unsaved changes.")
        }
        else -> Text("Note editor unavailable. Return to the reader and retry.")
    }
}

@Composable
private fun LinkedNoteFooter(model: NotesUiModel, route: LinkedNoteContext, cancel: () -> Unit) {
    val editor = model.editor
    val notebook = model.notebook
    if (editor != null && notebook != null && model.opened) {
        NoteButton("Save & return", "notes-save-note", editor.draft.title.isNotBlank()) {
            model.saveNote { route.saved(notebook.id) }
        }
    } else if (editor != null) Text("Choose or create a notebook to save this note.")
    NoteButton("Cancel & return", "linked-note-cancel", action = cancel)
}

private fun sourceLabel(anchor: ReaderSourceAnchor) = when (anchor) {
    is ReaderSourceAnchor.Pdf -> "Source · PDF page ${anchor.page + 1}"
    is ReaderSourceAnchor.Epub -> "Source · EPUB reading position (approximate)"
}
