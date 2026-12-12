package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.vaachak.study.core.PdfPageRaster
import org.vaachak.study.core.ReaderSourceAnchor
import org.vaachak.study.core.vault.InkPage
import org.vaachak.study.core.vault.InkPdfGeometry
import org.vaachak.study.core.vault.markupRaster

/** No raster is captured from the ordinary reader; request it only under the current Notes lease. */
@Composable
internal fun InkMarkupSurface(model: NotesUiModel, state: NoteEditorState, options: InkOptions,
                              commit: (InkPage) -> Boolean, limit: () -> Unit) {
    val page = requireNotNull(state.draft.ink)
    val geometry = requireNotNull(page.pdf)
    val id = state.original?.id
    val anchor = state.anchor as? ReaderSourceAnchor.Pdf
    var raster by remember(id, anchor, geometry) { mutableStateOf<PdfPageRaster?>(null) }
    var failed by remember(id, anchor, geometry) { mutableStateOf(false) }
    var attempt by remember(id, anchor, geometry) { mutableStateOf(0) }
    DisposableEffect(id, anchor, geometry, attempt) {
        var active = true
        raster = null
        failed = false
        model.access.run({ if (id != null) markupRaster(id) else markupRaster(requireNotNull(anchor)) },
            { result ->
                if (active) {
                    val matches = geometry == InkPdfGeometry(result.sourceWidth, result.sourceHeight)
                    if (matches) raster = result else failed = true
                }
            }, { if (active) failed = true })
        onDispose { active = false }
    }
    val ready = raster
    if (ready != null) {
        Text("Original PDF page · file unchanged", Modifier.testTag("ink-pdf-ready"))
    } else if (failed) {
        Text("Original page unavailable. Ink only; no source remapping.", Modifier.testTag("ink-pdf-unavailable"))
        NoteButton("Retry source", "ink-pdf-retry") { attempt++ }
    } else Text("Loading protected PDF page…")
    // Existing saved ink can be viewed/exported without the source, but cannot be painted over an unknown page.
    InkSurface(page, options, state.editing && ready != null, InkCanvasCallbacks(commit, limit), ready)
}
