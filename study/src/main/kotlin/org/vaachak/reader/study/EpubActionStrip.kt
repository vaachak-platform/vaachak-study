package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun EpubActionStrip(model: EpubReaderController, choose: (EpubPanel) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("epub-action-strip"),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ReaderNoteAction("epub-create-note", model.ready && !model.busy) {
            model.session.source.anchor(checkNotNull(model.bookmarkTarget))
        }
        EpubButton("Search", "epub-search") { choose(EpubPanel.SEARCH) }
        EpubMoreTools(choose)
        ReaderCardAction("epub-create-card", model.ready && !model.busy) {
            model.session.source.anchor(checkNotNull(model.bookmarkTarget))
        }
        ReaderTutorAction("epub-link-tutor", model.ready && !model.busy) {
            model.session.source.anchor(checkNotNull(model.bookmarkTarget))
        }
    }
}

@Composable
private fun EpubMoreTools(choose: (EpubPanel) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        EpubButton("More tools", "epub-more-tools") { expanded = true }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(EpubPanel.CONTENTS, EpubPanel.BOOKMARKS, EpubPanel.DISPLAY).forEach { item ->
                DropdownMenuItem(text = { Text(item.name.lowercase().replaceFirstChar { it.uppercase() }) },
                    onClick = { expanded = false; choose(item) },
                    modifier = Modifier.testTag("epub-${item.name.lowercase()}"))
            }
        }
    }
}
