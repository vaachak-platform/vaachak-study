package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.LearningCard
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.TutorAssessment
import org.vaachak.study.core.vault.TutorEvidence
import org.vaachak.study.core.vault.TutorLimits
import org.vaachak.study.core.vault.TutorTopic
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.mapTutorCards
import org.vaachak.study.core.vault.resetTutorUnderstanding
import org.vaachak.study.core.vault.tutorEvidence
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@Composable
internal fun TutorEvidenceScreen(workspace: TutorWorkspace.Browse) {
    val model = checkNotNull(LocalLearningModel.current)
    var results by remember { mutableStateOf<List<TutorEvidence>?>(null) }
    var selected by remember { mutableStateOf<LearningEntry?>(null) }
    val reload: () -> Unit = { model.task({ tutorEvidence() }) { results = it } }
    LaunchedEffect(Unit) { reload() }
    Text("Learning evidence · separate observations, not mastery")
    LearningButton("Refresh evidence", "tutor-evidence-refresh", action = reload)
    val current = selected
    if (current == null) {
        if (workspace.topics.isEmpty()) Text("No topics. Author a curriculum and map questions or cards.")
        workspace.topics.forEach { topic ->
            LearningButton((topic.content as TutorTopic).title, "tutor-evidence-topic-${topic.id}") { selected = topic }
        }
    } else {
        Text((current.content as TutorTopic).title)
        val evidence = results?.singleOrNull { it.topic.matches(current) }
        if (evidence == null) Text(if (model.busy) "Loading evidence…" else "Evidence unavailable. Refresh to retry.")
        else TutorEvidenceDetails(evidence, workspace)
        TutorCardMapEditor(current, workspace)
        TutorResetEvidence(current, reload)
        LearningButton("Back to evidence topics", "tutor-evidence-topics") { selected = null }
    }
}

@Composable
private fun TutorEvidenceDetails(value: TutorEvidence, workspace: TutorWorkspace.Browse) {
    Text("Coverage · ${value.acknowledged} / ${value.objectives} acknowledged current objectives")
    Text("Coverage is explicit lesson acknowledgement, not understanding.")
    Text("Recall · ${value.recall.size} mapped cards · ${value.recall.count { it.due }} due")
    value.recall.forEach { recall ->
        val card = workspace.cards.singleOrNull { it.id == recall.card }?.content as? LearningCard
        if (card != null) Text("${card.draft.front} · ${recall.rating?.name ?: "Not rated"} · self-rated")
    }
    val result = value.understanding
    val label = when (result.assessment) {
        TutorAssessment.NOT_ASSESSED -> "Not assessed"
        TutorAssessment.LIMITED -> "Limited evidence"
        TutorAssessment.REVISIT -> "Revisit"
        TutorAssessment.CONSOLIDATE -> "Consolidate"
        TutorAssessment.STRONG -> "Strong recent evidence"
    }
    Text("Understanding · $label")
    Text("${result.correct} / ${result.total} distinct current questions" +
        (result.percentage?.let { " · $it%" } ?: ""))
    result.observedAt?.let {
        Text("Latest observation · ${Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()} UTC")
    }
    Text("${result.duplicates} repeat observations replaced · ${result.excluded} ineligible observations · " +
        "${value.staleMappings} stale question mappings")
    Text("30-day UTC window. No assisted checks, self-review, unanswered items, historical retries or " +
        "unwitnessed legacy practice. Edited revisions and reset evidence remain historical.")
}

@Composable
private fun TutorCardMapEditor(topic: LearningEntry, workspace: TutorWorkspace.Browse) {
    val model = checkNotNull(LocalLearningModel.current)
    var editing by remember(topic.id) { mutableStateOf(false) }
    var selected by remember(topic.id) { mutableStateOf<Set<UUID>>(workspace.cardMappings[topic.id].orEmpty()
        .filter { id -> workspace.cards.any { it.id == id } }.toSet()) }
    LearningButton("Map recall cards explicitly", "tutor-map-cards") { editing = !editing }
    if (!editing) return
    if (workspace.cards.isEmpty()) Text("No cards. Author cards in Practice first.")
    workspace.cards.forEach { entry ->
        val card = entry.content as LearningCard
        val checked = entry.id in selected
        LearningButton((if (checked) "Selected: " else "") + card.draft.front, "tutor-card-map-${entry.id}",
            checked || selected.size < TutorLimits.QUESTIONS) {
            selected = if (checked) selected - entry.id else selected + entry.id
        }
    }
    LearningButton("Save card mapping", "tutor-save-card-mapping") {
        model.task({ mapTutorCards(topic.tutorRef(), selected.sortedBy(UUID::toString)) }) { model.refreshTutor() }
    }
    LearningButton("Cancel mapping edit", "tutor-cancel-card-mapping") { editing = false }
}

@Composable
private fun TutorResetEvidence(topic: LearningEntry, reload: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    var confirm by remember(topic.id) { mutableStateOf(false) }
    LearningButton("Reset current understanding evidence", "tutor-reset-evidence") { confirm = true }
    if (confirm) {
        Text("Suppress observations through now for this topic revision? Historical attempts and recall are retained.")
        LearningButton("Confirm evidence reset", "tutor-confirm-evidence-reset") {
            model.task({ resetTutorUnderstanding(topic.tutorRef()) }) { confirm = false; reload() }
        }
        LearningButton("Keep evidence", "tutor-cancel-evidence-reset") { confirm = false }
    }
}
