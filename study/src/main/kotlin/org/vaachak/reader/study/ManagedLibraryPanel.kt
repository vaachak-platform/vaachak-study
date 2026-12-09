package org.vaachak.reader.study

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.vaachak.study.core.WorkspaceSnapshot

@Composable
internal fun ManagedLibraryPanel(data: LibraryPanelData, callbacks: LibraryCallbacks,
                                 actions: LibraryActions, picker: LibraryPicker) {
    val profile = data.profile.id
    val loaded by remember(profile) {
        actions.management.observe(profile).map<WorkspaceSnapshot, WorkspaceLoad> { WorkspaceLoad.Ready(it) }
            .catch { emit(WorkspaceLoad.Failed) }
    }.collectAsStateWithLifecycle(initialValue = WorkspaceLoad.Loading)
    val snapshot = (loaded as? WorkspaceLoad.Ready)?.snapshot
    var selected by rememberSaveable(profile) { mutableStateOf<String?>(null) }
    var showWorkspaces by rememberSaveable(profile) { mutableStateOf(false) }
    var manageDocument by rememberSaveable(profile) { mutableStateOf<String?>(null) }
    val workspace = snapshot?.workspaces?.firstOrNull { it.id == selected }
    val documents = if (workspace == null || snapshot == null) data.documents else {
        val ids = snapshot.documents(workspace.id)
        data.documents.filter { it.id in ids }
    }
    key(profile, workspace?.id) {
        LibraryPanel(data.copy(documents = documents, workspaceName = workspace?.name), callbacks.copy(
            workspaces = { showWorkspaces = true }, manage = { manageDocument = it.id },
            allDocuments = { selected = null }))
    }
    if (showWorkspaces) WorkspaceDialog(data, loaded, actions,
        choose = { selected = it; showWorkspaces = false }, dismiss = { showWorkspaces = false })
    data.documents.firstOrNull { it.id == manageDocument && !it.pendingRemoval }?.let { document ->
        DocumentManagementDialog(document, data.operation, actions, picker) { manageDocument = null }
    }
}

internal sealed interface WorkspaceLoad {
    data object Loading : WorkspaceLoad
    data object Failed : WorkspaceLoad
    data class Ready(val snapshot: WorkspaceSnapshot) : WorkspaceLoad
}
