package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.TutorLimits
import org.vaachak.study.core.vault.TutorTocSelection
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.importTutorTopics
import org.vaachak.study.core.vault.tutorTocTopics
import java.util.UUID

private class TocDraft(val row: TutorTocRow) {
    var chosen by mutableStateOf(false)
    var title by mutableStateOf(row.label.takeIf { it.length <= TutorLimits.SHORT }.orEmpty())
    var objective by mutableStateOf("")
}

@Composable
internal fun TutorTocSelectionPanel(workspace: TutorWorkspace.Browse, subject: UUID, preview: TutorTocPreview) {
    val model = checkNotNull(LocalLearningModel.current)
    val drafts = remember(preview) { preview.rows.map(::TocDraft) }
    Text("Review TOC · nothing saved · no prerequisites or objectives inferred")
    if (drafts.isEmpty()) Text("No admitted contents. Cancel and author topics manually.")
    if (preview.total > drafts.size) Text("Preview limited to ${drafts.size} of ${preview.total} contents rows.")
    drafts.forEachIndexed { index, draft -> TocRow(index, draft) }
    val selected = drafts.filter { it.chosen }
    val ready = selected.isNotEmpty() && selected.all { it.title.isNotBlank() && it.objective.isNotBlank() }
    Text("${selected.size} selected. Duplicate names or changed editions reject the whole batch.")
    LearningButton("Confirm import of selected topics", "tutor-toc-confirm", ready) {
        model.task({
            val rows = selected.map { TutorTocSelection(it.title, it.objective, it.row.source) }
            val values = tutorTocTopics(subject, workspace.topics, rows)
            importTutorTopics(values)
        }) { model.refreshTutor() }
    }
}

@Composable
private fun TocRow(index: Int, draft: TocDraft) {
    val label = draft.row.label.take(TutorLimits.SHORT)
    val display = if (label.length < draft.row.label.length) "$label…" else label
    LearningButton((if (draft.chosen) "Selected: " else "Select: ") + display, "tutor-toc-row-$index") {
        draft.chosen = !draft.chosen
    }
    if (draft.chosen) {
        TutorField("Topic title", "tutor-toc-title-$index", draft.title) { draft.title = it }
        TutorField("Your objective", "tutor-toc-objective-$index", draft.objective) { draft.objective = it }
        Text("Exact edition · approximate EPUB locator")
    }
}
