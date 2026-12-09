package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.LibraryRules

@Composable
internal fun DocumentManagementDialog(document: LibraryDocument, operation: LibraryOperation,
                                      actions: LibraryActions, picker: LibraryPicker, dismiss: () -> Unit) {
    var title by remember(document.id, document.title) { mutableStateOf(document.title) }
    var author by remember(document.id, document.author) { mutableStateOf(document.author.orEmpty()) }
    val closeFocus = remember { FocusRequester() }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Manage document") }, text = {
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        Column(Modifier.verticalScroll(rememberScrollState()).testTag("document-management"),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ManagementNotice(document.profileId, operation, actions::dismiss, actions::cancel)
            OutlinedTextField(title, { title = it.take(LibraryRules.MAX_NAME) }, singleLine = true,
                label = { Text("Title") }, modifier = Modifier.fillMaxWidth().testTag("metadata-title"))
            OutlinedTextField(author, { author = it.take(LibraryRules.MAX_NAME) }, singleLine = true,
                label = { Text("Author (optional)") }, modifier = Modifier.fillMaxWidth().testTag("metadata-author"))
            TextButton(enabled = title.isNotBlank() && !operation.busy, onClick = {
                focus.clearFocus(force = true)
                // Keep keyboard-mode focus on a control that stays enabled during the save.
                closeFocus.requestFocus()
                keyboard?.hide()
                actions.management.edit(document.profileId, document.id, title, author)
            }, modifier = Modifier.testTag("metadata-save")) { Text("Save metadata") }
            Text("Metadata changes affect only this library entry, not the original document.")
            Text("Restore a missing copy using the exact original edition. Existing copies are never overwritten.")
            TextButton(enabled = !operation.busy, onClick = { picker.restore(document.id) },
                modifier = Modifier.testTag("document-relink")) { Text("Relink missing copy") }
        }
    }, confirmButton = {
        TextButton(onClick = dismiss, modifier = Modifier.focusRequester(closeFocus)) { Text("Close") }
    })
}

@Composable
internal fun ManagementNotice(profile: String, operation: LibraryOperation, dismiss: () -> Unit, cancel: () -> Unit) {
    if (operation.busy && operation.profile == profile) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        TextButton(onClick = cancel) { Text("Cancel operation") }
    }
    if (operation.profile == profile && operation.message != null) {
        Text(operation.message)
        TextButton(onClick = dismiss) { Text("Dismiss message") }
    }
}
