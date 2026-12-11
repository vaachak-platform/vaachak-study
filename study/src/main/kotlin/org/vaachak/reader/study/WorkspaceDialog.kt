package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.ProfileRules
import org.vaachak.study.core.Workspace
import org.vaachak.study.core.WorkspaceSnapshot

@Composable
internal fun WorkspaceDialog(data: LibraryPanelData, loaded: WorkspaceLoad, actions: LibraryActions,
                             choose: (String?) -> Unit, dismiss: () -> Unit) {
    val snapshot = (loaded as? WorkspaceLoad.Ready)?.snapshot
    var selected by remember { mutableStateOf<String?>(null) }
    val workspace = snapshot?.workspaces?.firstOrNull { it.id == selected }
    AlertDialog(onDismissRequest = dismiss, title = { Text("Workspaces") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()).testTag("workspace-dialog"),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ManagementNotice(data.profile.id, data.operation, actions::dismiss, actions::cancel)
            when (loaded) {
                WorkspaceLoad.Loading -> Text("Loading workspaces…")
                WorkspaceLoad.Failed -> Text("Workspaces unavailable. Reopen Library to retry.")
                is WorkspaceLoad.Ready -> {
                    if (workspace == null) {
                        Text("Organize by subject or project", style = MaterialTheme.typography.titleMedium)
                        Text("A document may belong to more than one workspace.")
                        CreateWorkspace(data, actions)
                        HorizontalDivider()
                        TextButton(onClick = { choose(null) }) { Text("Show all documents") }
                        Text("Your workspaces", style = MaterialTheme.typography.titleMedium)
                        WorkspaceList(loaded.snapshot.workspaces) { selected = it }
                    } else {
                        TextButton(onClick = { selected = null }) { Text("‹ Workspaces") }
                        WorkspaceEditor(data, loaded.snapshot, workspace, actions, choose)
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = dismiss) { Text("Close") } })
}

@Composable
private fun CreateWorkspace(data: LibraryPanelData, actions: LibraryActions) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var name by remember { mutableStateOf("") }
    WorkspaceName(name, { name = it }, "New workspace name", "workspace-name")
    Button(enabled = name.isNotBlank() && !data.operation.busy, onClick = {
        keyboard?.hide()
        focus.clearFocus(force = true)
        actions.management.create(data.profile.id, name)
        name = ""
    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workspace-create")) {
        Text("Create workspace")
    }
}

@Composable
private fun WorkspaceName(value: String, change: (String) -> Unit, label: String, tag: String) {
    OutlinedTextField(value, { change(it.take(ProfileRules.MAX_NAME)) }, singleLine = true,
        label = { Text(label) }, modifier = Modifier.fillMaxWidth().testTag(tag))
}

@Composable
private fun WorkspaceList(workspaces: List<Workspace>, select: (String) -> Unit) {
    if (workspaces.isEmpty()) Text("No workspaces yet")
    LazyColumn(Modifier.heightIn(max = 160.dp)) {
        items(workspaces, key = { it.id }) { workspace ->
            OutlinedButton(onClick = { select(workspace.id) }, modifier = Modifier.fillMaxWidth()
                .heightIn(min = 48.dp).testTag("workspace-${workspace.id}")) {
                Text(workspace.name)
            }
        }
    }
}

@Composable
private fun WorkspaceEditor(data: LibraryPanelData, snapshot: WorkspaceSnapshot, workspace: Workspace,
                            actions: LibraryActions, choose: (String?) -> Unit) {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var name by remember(workspace.id, workspace.name) { mutableStateOf(workspace.name) }
    var confirm by remember(workspace.id) { mutableStateOf(false) }
    val busy = data.operation.busy
    val profile = data.profile.id
    Text("Manage ${workspace.name}", style = MaterialTheme.typography.titleMedium)
    WorkspaceName(name, { name = it }, "Workspace name", "workspace-rename-name")
    TextButton(onClick = {
        keyboard?.hide()
        focus.clearFocus(force = true)
        actions.management.rename(profile, workspace.id, name)
    },
        enabled = !busy && name.isNotBlank() && name != workspace.name,
        modifier = Modifier.testTag("workspace-rename")) { Text("Rename") }
    Button(onClick = { choose(workspace.id) }, enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("workspace-open")) {
        Text("Show workspace documents")
    }
    HorizontalDivider()
    Text("Include documents", style = MaterialTheme.typography.titleMedium)
    Text("Membership changes do not remove documents from Library.")
    MembershipList(data.documents.filterNot { it.pendingRemoval }, snapshot.documents(workspace.id), busy) { id, set ->
        actions.management.membership(profile, workspace.id, id, set)
    }
    HorizontalDivider()
    TextButton(onClick = { confirm = true }, enabled = !busy, modifier = Modifier.testTag("workspace-delete")) {
        Text("Delete workspace")
    }
    if (confirm) GuardedConfirmation(onDismissRequest = { confirm = false }, title = { Text("Delete workspace?") },
        text = { Text("Only the workspace and its memberships are removed. All documents remain in Library.") },
        confirmButton = { TextButton(enabled = !busy, onClick = {
            confirm = false
            actions.management.delete(profile, workspace.id)
        }) { Text("Delete workspace only") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}

@Composable
private fun MembershipList(documents: List<LibraryDocument>, members: Set<String>, busy: Boolean,
                           toggle: (String, Boolean) -> Unit) {
    if (documents.isEmpty()) Text("Import documents into Library first.")
    LazyColumn(Modifier.heightIn(max = 220.dp).testTag("workspace-members")) {
        items(documents, key = { it.id }) { document ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = document.id in members, enabled = !busy,
                    onCheckedChange = { toggle(document.id, it) },
                    modifier = Modifier.testTag("workspace-member-${document.id}"))
                Text(document.title)
            }
        }
    }
}
