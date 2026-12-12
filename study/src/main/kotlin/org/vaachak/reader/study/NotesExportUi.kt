package org.vaachak.reader.study

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import org.vaachak.study.core.vault.NoteExportTicket
import org.vaachak.study.core.vault.NotesExportType

/** Picker state retains only record/profile/revision/format and URI, never decrypted text. */
internal class NotesExportUi(private val profile: String, private val model: NotesUiModel,
                             private val privacy: NotesPrivacy?, private val resolver: ContentResolver) {
    private var ticket by mutableStateOf<NoteExportTicket?>(null)
    private var uri by mutableStateOf<Uri?>(null)
    private var choosing by mutableStateOf(false)
    private var choosingFormat by mutableStateOf(false)
    private var notice by mutableStateOf<String?>(null)
    private var text: ManagedActivityResultLauncher<String, Uri?>? = null
    private var markdown: ManagedActivityResultLauncher<String, Uri?>? = null
    private var png: ManagedActivityResultLauncher<String, Uri?>? = null
    val pending get() = ticket != null && (choosing || uri != null)

    fun launchers(text: ManagedActivityResultLauncher<String, Uri?>,
                  markdown: ManagedActivityResultLauncher<String, Uri?>,
                  png: ManagedActivityResultLauncher<String, Uri?>) {
        this.text = text
        this.markdown = markdown
        this.png = png
    }

    fun formats() {
        reset()
        choosingFormat = true
    }

    fun clearUnsent() { if (!pending) reset() }

    private fun request(type: NotesExportType) {
        ticket = model.exportTicket(type)
        choosingFormat = ticket == null
        notice = if (ticket == null) "Saved revision unavailable. Reopen the note." else null
    }

    fun result(value: Uri?) {
        choosing = false
        if (ticket == null || value?.scheme != "content") {
            reset()
            notice = "Export cancelled or destination unavailable. No data written."
        } else uri = value
    }

    private fun reset() {
        ticket = null
        uri = null
        choosing = false
        choosingFormat = false
    }

    private fun choose() {
        val value = ticket ?: return
        // Recheck the saved revision and active lease before the external activity takes focus.
        val fresh = model.exportTicket(value.type)
        if (fresh == null || !fresh.sameRevision(value)) { reset(); return }
        model.close()
        choosing = true
        try {
            when (value.type) {
                NotesExportType.TEXT -> checkNotNull(text).launch("Vaachak-note.txt")
                NotesExportType.MARKDOWN -> checkNotNull(markdown).launch("Vaachak-note.md")
                NotesExportType.PNG -> checkNotNull(png).launch("Vaachak-ink.png")
            }
        } catch (_: Exception) {
            reset()
            notice = "File picker unavailable. No note data written."
        }
    }

    private fun finish() {
        val value = ticket
        val destination = uri
        if (value == null || destination == null) return
        if (value.profile.toString() != profile || destination.scheme != "content" || privacy == null) {
            reset()
        } else {
            privacy.protect()
            if (model.enter(profile, browse = false)) {
                reset()
                model.export(value) { checkNotNull(resolver.openOutputStream(destination, "wt")) }
            }
        }
    }

    @Composable
    fun Consent(ink: Boolean = false) {
        if (choosingFormat) {
            notice?.let { Text(it) }
            Text("1 · Choose export format")
            if (ink) {
                Text("PNG contains ink only, without source page, paper rules, title or caption.")
                NoteButton("Ink only (.png)", "notes-export-png") { request(NotesExportType.PNG) }
            } else {
                NoteButton("Plain text (.txt)", "notes-export-text") { request(NotesExportType.TEXT) }
                NoteButton("Markdown (.md)", "notes-export-markdown") { request(NotesExportType.MARKDOWN) }
            }
            NoteButton("Cancel export", "notes-export-cancel", action = ::reset)
        } else if (ticket != null && !pending) {
            Text("2 · Choose destination")
            Text("Export creates a readable plaintext copy outside Study. Other apps or the provider may retain it.")
            NoteButton("Choose destination", "notes-export-choose", action = ::choose)
            NoteButton("Cancel export", "notes-export-cancel", action = ::reset)
        }
    }

    @Composable
    fun Handoff() {
        notice?.let { Text(it) }
        if (uri != null && ticket != null) {
            Text("3 · Confirm plaintext export")
            Text("Confirm writing the saved revision to your chosen plaintext destination. " +
                "Partial writes are possible.")
            NoteButton("Write export", "notes-export-write", action = ::finish)
            NoteButton("Cancel export", "notes-export-cancel") {
                reset()
                notice = "Cancelled. The provider may retain an empty file."
            }
        } else if (choosing) Text("Waiting for file picker…")
    }
}

private fun NoteExportTicket.sameRevision(other: NoteExportTicket): Boolean =
    id == other.id && revision == other.revision && profile == other.profile

@Composable
internal fun rememberNotesExport(profile: String, model: NotesUiModel, privacy: NotesPrivacy?): NotesExportUi {
    val resolver = LocalContext.current.contentResolver
    val result = remember(profile, model, privacy, resolver) { NotesExportUi(profile, model, privacy, resolver) }
    val text = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain"), result::result)
    val md = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown"), result::result)
    val png = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png"), result::result)
    result.launchers(text, md, png)
    return result
}
