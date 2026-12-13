package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.Profile
import java.text.DateFormat
import java.util.Date
import java.util.Locale

private const val BYTES_PER_KIB = 1024L
private const val BYTES_PER_MIB = BYTES_PER_KIB * BYTES_PER_KIB

internal fun documentSize(bytes: Long): String = when {
    bytes >= BYTES_PER_MIB -> String.format(Locale.ROOT, "%.1f MiB", bytes / BYTES_PER_MIB.toDouble())
    bytes >= BYTES_PER_KIB -> String.format(Locale.ROOT, "%.1f KiB", bytes / BYTES_PER_KIB.toDouble())
    else -> "$bytes B"
}

@Composable
private fun Cover(document: LibraryDocument, modifier: Modifier = Modifier) {
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small, border = androidx.compose.foundation.BorderStroke(1.dp,
            MaterialTheme.colorScheme.outline)) {
        Box(Modifier.heightIn(min = 76.dp).padding(8.dp), contentAlignment = Alignment.Center) {
            Text(document.format, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
internal fun LibraryCard(document: LibraryDocument, grid: Boolean, onClick: () -> Unit) {
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag("document-${document.id}")) {
        if (grid) Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Cover(document, Modifier.fillMaxWidth())
            CardText(document)
        } else Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Cover(document, Modifier.width(64.dp))
            Column(Modifier.weight(1f)) { CardText(document) }
        }
    }
}

@Composable
private fun CardText(document: LibraryDocument) {
    Text(document.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(document.author ?: "Author unknown", style = MaterialTheme.typography.bodySmall,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text("${document.format} · ${documentSize(document.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
    Text(if (document.pendingRemoval) "Removal incomplete" else if (document.readingPosition == null)
        "Not started" else "Reading position saved", style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun LibraryEmpty(empty: Boolean, busy: Boolean, onImport: () -> Unit,
                          workspace: Boolean = false, clear: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().testTag("empty-library")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (empty) "No documents yet" else "No matching documents",
                style = MaterialTheme.typography.titleMedium)
            Text(if (empty) "Import PDF or EPUB documents to build your local study library."
                else if (workspace) "Try another search or format, or edit workspace membership."
                else "Try another search or format.")
            Button(onClick = if (empty) onImport else clear, enabled = !empty || !busy) {
                Text(if (empty) "Import document" else "Clear filters")
            }
        }
    }
}

internal data class LibraryDetailActions(
    val onBack: () -> Unit,
    val open: (() -> Unit)?,
    val remove: () -> Unit,
    val manage: (() -> Unit)? = null,
)

@Composable
internal fun LibraryDetails(profile: Profile, document: LibraryDocument, busy: Boolean,
                            actions: LibraryDetailActions) {
    val (onBack, open, remove) = actions
    var confirm by rememberSaveable(document.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton(onClick = onBack) { Text("‹ Library") }
        Text("Document details", style = MaterialTheme.typography.titleLarge)
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Cover(document, Modifier.fillMaxWidth())
                CardText(document)
                if (document.format == "PDF") {
                    Button(onClick = { open?.invoke() }, enabled = open != null && !busy && !document.pendingRemoval,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("pdf-open")) {
                        Text(if (document.readingPosition == null) "Open reader" else "Resume")
                    }
                    Text("Page-by-page reading · Original PDF unchanged")
                } else if (document.format == "EPUB" && open != null) {
                    Button(onClick = open, enabled = !busy && !document.pendingRemoval,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("epub-open")) {
                        Text(if (document.readingPosition == null) "Open EPUB" else "Resume EPUB")
                    }
                    Text("Reflowable reading · Original EPUB unchanged")
                } else {
                    OutlinedButton(onClick = {}, enabled = false) { Text("Open reader · Later") }
                    Text("Reading will be enabled when the ${document.format} reader is integrated.")
                }
            }
        }
        Text("Source edition", style = MaterialTheme.typography.titleMedium)
        Text("Links are bound to this original edition, not its filename.")
        if (open != null) Text("Open the reader and choose Add card to link learning content to this edition.")
        Text("File information", style = MaterialTheme.typography.titleMedium)
        DocumentFacts(profile, document)
        Text("Manage document", style = MaterialTheme.typography.titleMedium)
        actions.manage?.let { manage ->
            OutlinedButton(onClick = manage, enabled = !busy && !document.pendingRemoval,
                modifier = Modifier.testTag("library-manage")) { Text("Edit metadata or relink") }
        }
        Text("Removing this entry deletes its private library copy, not the original file. Linked notes are retained.")
        OutlinedButton(onClick = { confirm = true }, enabled = !busy, modifier = Modifier.testTag("library-remove")) {
            Text(if (document.pendingRemoval) "Retry removal" else "Remove from library")
        }
    }
    if (confirm) GuardedConfirmation(onDismissRequest = { confirm = false }, title = { Text("Remove document?") },
        text = { Text("Remove ${document.title} from ${profile.name}? Your original file and saved notes remain. " +
            "Links to this record may become unavailable.") },
        confirmButton = { Button(onClick = { confirm = false; remove() }) { Text("Remove") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
}

@Composable
private fun DocumentFacts(profile: Profile, document: LibraryDocument) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Original filename" to document.filename, "Format" to document.format,
                "Size" to documentSize(document.sizeBytes), "Added" to DateFormat.getDateInstance()
                    .format(Date(document.addedAt)),
                "Profile" to profile.name, "Storage" to "App-private copy").forEach { (label, value) ->
                Text(label, style = MaterialTheme.typography.labelLarge)
                Text(value, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
