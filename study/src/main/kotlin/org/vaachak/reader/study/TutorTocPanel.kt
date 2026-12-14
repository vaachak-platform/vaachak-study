package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.catch
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.ReaderEdition
import org.vaachak.study.core.ReaderSourceAnchor
import org.vaachak.study.core.vault.TutorLimits
import org.vaachak.study.core.vault.TutorWorkspace
import java.util.UUID

internal class TutorTocRow(val label: String, val source: ReaderSourceAnchor.Epub)
internal class TutorTocPreview(val rows: List<TutorTocRow>, val total: Int)

@Composable
internal fun TutorTocPanel(workspace: TutorWorkspace.Browse, subject: UUID, profile: String,
    library: LibraryActions, back: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    val documents by remember(profile) { library.documents(profile).catch { emit(emptyList()) } }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var preview by remember { mutableStateOf<TutorTocPreview?>(null) }
    val current = preview
    if (current == null) {
        Text("Choose a local document. Only admitted EPUB contents are supported; PDFs use manual authoring.")
        val available = documents.filter { it.profileId == profile && !it.pendingRemoval && it.format == "EPUB" }
        if (available.isEmpty()) Text("No supported EPUB documents available. You can author topics manually.")
        available.forEach { doc ->
            LearningButton(doc.title, "tutor-toc-document-${doc.id}") {
                model.task({ snapshot(); val result = readTutorToc(library, doc); snapshot(); result }) { preview = it }
            }
        }
    } else TutorTocSelectionPanel(workspace, subject, current)
    LearningButton("Cancel TOC preview", "tutor-toc-cancel", action = back)
    LearningBack(back)
}

private suspend fun readTutorToc(library: LibraryActions, document: LibraryDocument): TutorTocPreview {
    val reader = library.epub(document)
    try {
        val edition = ReaderEdition(document.profileId, document.id, document.sha256)
        val rows = reader.authoredContents.take(TutorLimits.TOPICS).map { entry ->
            val anchor = reader.source.anchor(entry.target)
            require(anchor.edition == edition)
            TutorTocRow(entry.label, anchor)
        }
        return TutorTocPreview(rows, reader.authoredContents.size)
    } finally { reader.close() }
}
