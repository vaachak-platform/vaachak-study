package org.vaachak.reader.study

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

@Composable
internal fun LinkedNotebookChooser(model: NotesUiModel) {
    var expanded by remember { mutableStateOf(false) }
    val chosen = model.notebook
    val creating = model.notebookEdit
    Text(if (chosen == null) "Choose a notebook" else "Notebook: ${chosen.title}")
    if (creating != null) {
        OutlinedTextField(creating.title, model::notebookTitle,
            Modifier.fillMaxWidth().testTag("notes-notebook-title"),
            label = { Text("Notebook title") }, singleLine = true)
        NoteButton("Create notebook", "notes-save-notebook", creating.title.isNotBlank()) { model.saveLinkedNotebook() }
        NoteButton("Cancel new notebook", "linked-notebook-cancel", action = model::cancelLinkedNotebook)
    } else {
        if (chosen != null) NoteButton(if (expanded) "Hide notebooks" else "Change notebook",
            "linked-notebook-change") {
            expanded = !expanded
        }
        if (chosen == null || expanded) LinkedNotebookOptions(model) { expanded = false }
    }
}

@Composable
private fun LinkedNotebookOptions(model: NotesUiModel, collapse: () -> Unit) {
    NoteButton("New notebook", "notes-new-notebook") { model.editNotebook() }
    model.notebooks.items.forEach { item ->
        NoteButton(item.title, "notes-notebook-${item.id}") { model.chooseLinkedNotebook(item); collapse() }
    }
    if (model.notebooks.items.isEmpty()) Text("No notebooks on this page")
    NoteButton("First page", "notes-first-page") { model.linkedNotebookPage() }
    model.notebooks.next?.let { next -> NoteButton("Next page", "notes-next-page") { model.linkedNotebookPage(next) } }
}
