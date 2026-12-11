package org.vaachak.reader.study

import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.vaachak.study.core.Profile
import org.vaachak.study.core.ReaderSourceAnchor

/** Only ephemeral reader references. No note text, saved-state handles or persisted navigation. */
internal class StudyNotesRouting(private val model: NotesUiModel, window: Window?) {
    val privacy = window?.let(::NotesPrivacy)
    private var anchor by mutableStateOf<ReaderSourceAnchor?>(null)
    private var source by mutableStateOf<ReaderSourceAnchor?>(null)

    fun select(current: Destination, next: Destination): Boolean {
        val leavingNotes = current == Destination.NOTES && next != current
        if (leavingNotes && !canLeaveNotes()) return false
        if (leavingNotes) model.close()
        anchor = null
        source = null
        return true
    }

    private fun canLeaveNotes(): Boolean {
        if (model.busy) return false
        val dirty = model.dirty
        if (dirty) model.cancelEditor()
        return !dirty
    }

    fun profileChanged(active: String?) {
        if (anchor?.edition?.profileId != active) anchor = null
        if (source?.edition?.profileId != active) source = null
    }

    fun route(active: String?, select: (Destination) -> Unit) = NotesRoute(
        anchor?.takeIf { it.edition.profileId == active },
        source?.takeIf { it.edition.profileId == active },
        fromReader = { value ->
            if (value.edition.profileId == active) { select(Destination.NOTES); anchor = value }
        },
        openSource = { value ->
            if (value.edition.profileId == active) { select(Destination.LIBRARY); source = value }
        },
        consumeAnchor = { anchor = null }, dismissSource = { source = null },
    )
}

@Composable
internal fun LibraryOrLinkedSource(profile: Profile, wide: Boolean, actions: LibraryActions) {
    val route = LocalNotesRoute.current
    val source = route?.source
    if (source != null && source.edition.profileId == profile.id && LocalNotesPrivacy.current?.active != true) {
        LinkedNoteReader(source, actions, route.dismissSource)
    } else LibraryScreen(profile, wide, actions)
}
