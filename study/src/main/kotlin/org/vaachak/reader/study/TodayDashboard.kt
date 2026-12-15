package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.Profile

internal val LocalStudyNavigation = staticCompositionLocalOf<(Destination) -> Unit> { {} }

@Composable
internal fun TodayDashboard(profile: Profile, busy: Boolean, wide: Boolean, model: StudyViewModel) {
    if (wide) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) { TodayReading(profile.id, model.library) }
        Column(Modifier.weight(1f)) { GoalCard(profile, busy, model::saveGoal) }
    } else {
        TodayReading(profile.id, model.library)
        GoalCard(profile, busy, model::saveGoal)
    }
    Text("Study tools", style = MaterialTheme.typography.titleMedium)
    val select = LocalStudyNavigation.current
    NoteButton("Open Library", "today-library") { select(Destination.LIBRARY) }
    NoteButton("Open private notes", "today-notes") { select(Destination.NOTES) }
    NoteButton("Review cards or resume examination", "today-learning") { select(Destination.PRACTICE) }
    NoteButton("Open private study plan", "today-tutor") { select(Destination.TUTOR) }
    Text("Private study plans and due reviews are available after protected admission.")
}

private sealed interface TodayRecords {
    data object Loading : TodayRecords
    data object Failed : TodayRecords
    class Ready(val documents: List<LibraryDocument>) : TodayRecords
}

@Composable
private fun TodayReading(profile: String, actions: LibraryActions) {
    val records by remember(profile) {
        actions.documents(profile).map<List<LibraryDocument>, TodayRecords> { TodayRecords.Ready(it) }
            .catch { emit(TodayRecords.Failed) }
    }.collectAsStateWithLifecycle(initialValue = TodayRecords.Loading)
    val operation by actions.operation.collectAsStateWithLifecycle()
    val picker = rememberLibraryPicker(profile, actions)
    var opened by remember(profile) { mutableStateOf<String?>(null) }
    val documents = (records as? TodayRecords.Ready)?.documents.orEmpty()
    val chosen = todayReadingChoices(profile, documents)
    Text("Your next study session", style = MaterialTheme.typography.titleMedium)
    OutlinedCard(Modifier.fillMaxWidth().testTag("today-empty-session")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ManagementNotice(profile, operation, actions::dismiss, actions::cancel)
            when (records) {
                TodayRecords.Loading -> Text("Loading local library…")
                TodayRecords.Failed -> Text("Library unavailable. Reopen Today to retry.")
                is TodayRecords.Ready -> TodayChoices(chosen, operation.busy, picker.importFile) { opened = it }
            }
        }
    }
    documents.singleOrNull { it.id == opened && it.profileId == profile && !it.pendingRemoval }?.let { doc ->
        TodayReader(doc, actions) { opened = null }
    }
}

@Composable
private fun TodayChoices(documents: List<LibraryDocument>, busy: Boolean, pick: () -> Unit, open: (String) -> Unit) {
    if (documents.isEmpty()) {
        Text("Start your study library", style = MaterialTheme.typography.titleMedium)
        Text("Import a PDF or EPUB. Study keeps a private local copy; your original is unchanged.")
        Button(onClick = pick, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp).testTag("today-import")) {
            Text("Import document")
        }
    } else {
        documents.forEach { doc ->
            Text(doc.title, style = MaterialTheme.typography.titleMedium)
            Text("${doc.format} · " + if (doc.readingPosition == null) "Not started" else "Saved reading position")
            NoteButton(if (doc.readingPosition == null) "Start reading" else "Resume reading",
                "today-read-${doc.id}", !busy) { open(doc.id) }
        }
    }
}

@Composable
private fun TodayReader(document: LibraryDocument, actions: LibraryActions, dismiss: () -> Unit) {
    when (document.format) {
        "PDF" -> PdfReaderDialog(document, actions::reader, dismiss)
        "EPUB" -> EpubReaderDialog(document, actions::epub, dismiss)
    }
}
