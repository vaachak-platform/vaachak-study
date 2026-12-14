package org.vaachak.reader.study

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

private const val DARK_SURROUND_ARGB = 0xFF303530L
private const val PAPER_SURROUND_ARGB = 0xFFDEDEDEL
private const val DARK_BACKGROUND_LUMINANCE = 0.5f

@Composable
internal fun PdfActionStrip(controller: PdfReaderController, state: ReaderState,
                            tools: (PdfTool) -> Unit, display: () -> Unit) {
    val session = controller.toolsSession()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("pdf-action-strip"),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (session != null) ReaderNoteAction("pdf-create-note", state.frame?.page == state.target) {
            session.anchor(state.target)
        }
        ReaderButton("Search", "pdf-search-direct", session != null) { tools(PdfTool.SEARCH) }
        ReaderButton("More tools", "pdf-study-tools", session != null) { tools(PdfTool.BOOKMARKS) }
        ReaderButton("Display", "pdf-display", action = display)
        if (session != null) ReaderCardAction("pdf-create-card", state.frame?.page == state.target) {
            session.anchor(state.target)
        }
        if (session != null) ReaderTutorAction("pdf-link-tutor", state.frame?.page == state.target) {
            session.anchor(state.target)
        }
    }
}

@Composable
internal fun PdfDisplay(view: ReaderView, update: (ReaderView) -> Unit, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Display") },
        text = { ReaderFitControls(view, update) },
        confirmButton = { TextButton(onClick = dismiss, modifier = Modifier.testTag("pdf-display-close")) {
            Text("Done")
        } })
}

@Composable
internal fun readerSurround(): Color {
    val luminance = MaterialTheme.colorScheme.background.luminance()
    return if (luminance < DARK_BACKGROUND_LUMINANCE) Color(DARK_SURROUND_ARGB) else Color(PAPER_SURROUND_ARGB)
}
