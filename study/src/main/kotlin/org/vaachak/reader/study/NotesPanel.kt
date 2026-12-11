package org.vaachak.reader.study

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private const val SEARCH_IDLE_MS = 300_000L

@Composable
internal fun NotesPanel(profile: String, model: NotesUiModel) {
    val route = LocalNotesRoute.current
    val linked = route?.linked
    if (linked != null) ContextualNotesPanel(profile, model, linked)
    else StandardNotesPanel(profile, model, route)
}

@Composable
private fun StandardNotesPanel(profile: String, model: NotesUiModel, route: NotesRoute?) {
    val privacy = LocalNotesPrivacy.current
    val export = rememberNotesExport(profile, model, privacy)
    NotesEffects(profile, model, export)
    NotesBackHandler(model)
    val currentEditor = model.editor
    val ready = model.opened && !model.busy
    if (ready && model.confirmation == null && currentEditor?.editing == true) {
        CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
            PrivateNoteEditorLayout(model, currentEditor)
        }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ScreenTitle(Destination.NOTES)
        model.message?.let { Text(it, Modifier.testTag("notes-message")) }
        if (!model.opened) {
            NotesEntry(privacy != null && !export.pending) { privacy?.protect(); model.enter(profile) }
            export.Handoff()
        } else {
            NoteButton("Lock notes", "notes-lock", !model.busy) { model.close() }
            if (model.busy) Text("Working…")
            else CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
                NotesBody(model, route, export)
            }
        }
    }
}

@Composable
private fun NotesEffects(profile: String, model: NotesUiModel, export: NotesExportUi) {
    val currentEditor = model.editor
    LaunchedEffect(currentEditor?.original?.id, currentEditor?.original?.revision, currentEditor?.editing) {
        export.clearUnsent()
    }
    DisposableEffect(profile, model) { onDispose { model.close() } }
    LaunchedEffect(model.searchVersion) {
        if (model.matches != null) {
            val version = model.searchVersion
            delay(SEARCH_IDLE_MS)
            model.expireSearch(version)
        }
    }
}

@Composable
private fun NotesBackHandler(model: NotesUiModel) {
    val nested = model.editor != null || model.notebookEdit != null || model.notebook != null
    BackHandler(model.opened && nested) {
        if (model.busy) return@BackHandler
        if (model.editor != null || model.notebookEdit != null) model.cancelEditor() else model.browseNotebooks()
    }
}

@Composable
internal fun NotesEntry(enabled: Boolean, open: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().testTag("empty-notes")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Open private notes")
            Text("Notes are encrypted on this device. Key loss or uninstall can permanently prevent recovery.")
            Text("Explicit text exports are readable outside Study. No extra device PIN is required.")
            Button(onClick = open, enabled = enabled, modifier = Modifier.testTag("notes-enter")) { Text("Open notes") }
        }
    }
}

@Composable
private fun NotesBody(model: NotesUiModel, route: NotesRoute?, export: NotesExportUi) {
    val confirmation = model.confirmation
    val editor = model.editor
    val notebookEdit = model.notebookEdit
    when {
        confirmation != null -> NotesConfirm(model, confirmation)
        editor != null -> SavedNoteDetail(model, editor, route, export)
        notebookEdit != null -> NotebookEditor(model, notebookEdit)
        model.notebook != null -> NotebookContents(model)
        else -> NotebookBrowser(model)
    }
}

@Composable
internal fun NoteButton(label: String, tag: String, enabled: Boolean = true, action: () -> Unit) {
    OutlinedButton(onClick = action, enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)) { Text(label) }
}
