package org.vaachak.reader.study

import android.net.Uri
import org.vaachak.study.core.LibraryRepository

internal class LibraryManagementActions(
    private val repository: LibraryRepository,
    private val perform: (String, suspend () -> String) -> Unit,
) {
    fun observe(profile: String) = repository.organizer.observe(profile)

    fun create(profile: String, name: String) = perform(profile) {
        repository.organizer.create(profile, name)
        "Workspace created"
    }

    fun rename(profile: String, id: String, name: String) = perform(profile) {
        repository.organizer.rename(profile, id, name)
        "Workspace renamed"
    }

    fun delete(profile: String, id: String) = perform(profile) {
        repository.organizer.delete(profile, id)
        "Workspace removed; documents retained"
    }

    fun membership(profile: String, workspace: String, document: String, included: Boolean) = perform(profile) {
        repository.organizer.setMember(profile, workspace, document, included)
        "Workspace updated"
    }

    fun edit(profile: String, document: String, title: String, author: String) = perform(profile) {
        repository.organizer.editMetadata(profile, document, title, author)
        "Document metadata saved"
    }

    fun restore(profile: String, id: String, uri: Uri) = perform(profile) {
        repository.relink.restoreUri(profile, id, uri)
        "Original edition restored"
    }
}
