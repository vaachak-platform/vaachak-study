package org.vaachak.study.core

import androidx.room.withTransaction
import kotlinx.coroutines.flow.combine
import java.util.UUID

private const val NOT_FOUND = "Workspace not found."

private const val MAX_WORKSPACES = 128

/** No changes to source files or edition identity. All writes reauthorize in the transaction. */
class LibraryOrganizer internal constructor(private val db: StudyDatabase) {
    private val library = db.library()
    private val spaces = db.workspaces()

    fun observe(profile: String) = combine(spaces.observe(ProfileRules.id(profile)), spaces.observeMembers(profile)) {
        workspaces, members -> WorkspaceSnapshot(workspaces, members)
    }

    suspend fun create(profile: String, name: String): Workspace = db.withTransaction {
        authorize(profile)
        ensureImport(spaces.count(profile) < MAX_WORKSPACES, "Workspace limit reached.")
        val workspace = Workspace(UUID.randomUUID().toString(), profile, workspaceName(name))
        spaces.insert(workspace)
        workspace
    }

    suspend fun rename(profile: String, id: String, name: String) = db.withTransaction {
        authorize(profile)
        ensureImport(spaces.rename(profile, ProfileRules.id(id), workspaceName(name)) == 1, NOT_FOUND)
    }

    suspend fun delete(profile: String, id: String) = db.withTransaction {
        authorize(profile)
        ensureImport(spaces.delete(profile, ProfileRules.id(id)) == 1, NOT_FOUND)
    }

    suspend fun setMember(profile: String, workspace: String, document: String, included: Boolean) =
        db.withTransaction {
            authorize(profile)
            ensureImport(spaces.find(profile, ProfileRules.id(workspace)) != null, NOT_FOUND)
            val entry = library.find(profile, ProfileRules.id(document))
            ensureImport(entry != null && !entry.pendingRemoval, "Document unavailable.")
            if (included) spaces.add(WorkspaceMember(workspace, document)) else spaces.remove(workspace, document)
            Unit
        }

    suspend fun editMetadata(profile: String, document: String, title: String, author: String) = db.withTransaction {
        authorize(profile)
        val validTitle = LibraryRules.clean(title) ?: throw ImportFailure("Enter a document title.")
        ensureImport(library.updateMetadata(profile, ProfileRules.id(document), validTitle,
            LibraryRules.clean(author)) == 1, "Document unavailable.")
    }

    private suspend fun authorize(profile: String) {
        ensureImport(library.active(ProfileRules.id(profile)) == 1, "Profile changed. Retry in the active profile.")
    }
}

internal fun workspaceName(value: String): String {
    val name = ProfileRules.name(value)
    return LibraryRules.clean(name) ?: throw ImportFailure("Enter a workspace name.")
}
