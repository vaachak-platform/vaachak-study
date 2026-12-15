package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.QuestionDraft
import org.vaachak.study.core.vault.TutorLimits
import org.vaachak.study.core.vault.TutorObjective
import org.vaachak.study.core.vault.TutorRef
import org.vaachak.study.core.vault.TutorTopic
import org.vaachak.study.core.vault.TutorTopicLinks
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.saveTutorTopic
import java.util.UUID

private class ObjectiveDraft(val id: UUID, val label: String)
private class TopicDraft(old: TutorTopic?, next: Int) {
    var title by mutableStateOf(old?.title.orEmpty())
    var sequence by mutableStateOf((old?.sequence ?: next).toString())
    var objectives by mutableStateOf(old?.objectives?.map { ObjectiveDraft(it.id, it.label) }
        ?: listOf(ObjectiveDraft(UUID.randomUUID(), "")))
    var prerequisites by mutableStateOf(old?.prerequisites.orEmpty().toSet())
    var questions by mutableStateOf(old?.questions.orEmpty())
    var linkReader by mutableStateOf(false)
}

@Composable
internal fun TutorTopicEditor(workspace: TutorWorkspace.Browse, subject: UUID,
                              topics: List<LearningEntry>, previous: LearningEntry?,
                              editDependent: (LearningEntry) -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    val old = previous?.content as? TutorTopic
    val draft = remember(previous?.id) { TopicDraft(old, topics.size.coerceAtMost(TutorLimits.TOPICS - 1)) }
    TutorField("Topic title", "tutor-topic-title", draft.title) { draft.title = it }
    TutorField("Sequence (0–199)", "tutor-topic-sequence", draft.sequence) { draft.sequence = it }
    TopicObjectives(draft)
    TopicPrerequisites(topics.filterNot { it.id == previous?.id }, draft)
    TopicQuestions(workspace.questions, draft)
    TutorTopicLink(previous, draft)
    val sequence = draft.sequence.toIntOrNull()
    val valid = sequence != null && sequence in 0 until TutorLimits.TOPICS && draft.title.isNotBlank() &&
        draft.objectives.isNotEmpty() && draft.objectives.all { it.label.isNotBlank() }
    LearningButton("Save topic", "tutor-save-topic", valid) {
        model.task({
            val links = TutorTopicLinks(draft.prerequisites.toList(),
                draft.objectives.map { TutorObjective(it.id, it.label) }, draft.questions)
            val source = if (draft.linkReader) checkNotNull(model.anchor) else old?.source
            saveTutorTopic(TutorTopic(subject, draft.title, checkNotNull(sequence), links, source),
                previous?.tutorRef())
        }) {
            if (draft.linkReader) model.consumeAnchor()
            model.refreshTutor()
        }
    }
    if (previous != null) {
        TutorTopicImpact(workspace, topics, previous, editDependent)
    }
}

@Composable
private fun TopicObjectives(draft: TopicDraft) {
    Text("Objectives")
    draft.objectives.forEachIndexed { index, objective ->
        TutorField("Objective ${index + 1}", "tutor-objective-$index", objective.label) { label ->
            draft.objectives = draft.objectives.map { if (it.id == objective.id) ObjectiveDraft(it.id, label) else it }
        }
        LearningButton("Remove objective ${index + 1}", "tutor-objective-remove-$index", draft.objectives.size > 1) {
            draft.objectives = draft.objectives.filterNot { it.id == objective.id }
        }
    }
    LearningButton("Add objective", "tutor-objective-add", draft.objectives.size < TutorLimits.OBJECTIVES) {
        draft.objectives = draft.objectives + ObjectiveDraft(UUID.randomUUID(), "")
    }
}

@Composable
private fun TopicPrerequisites(topics: List<LearningEntry>, draft: TopicDraft) {
    Text("Prerequisites · select explicitly")
    topics.forEach { entry ->
        val selected = entry.id in draft.prerequisites
        LearningButton((if (selected) "Selected: " else "") + (entry.content as TutorTopic).title,
            "tutor-prerequisite-${entry.id}", selected || draft.prerequisites.size < TutorLimits.PREREQUISITES) {
            draft.prerequisites = if (selected) draft.prerequisites - entry.id else draft.prerequisites + entry.id
        }
    }
}

@Composable
private fun TopicQuestions(questions: List<LearningEntry>, draft: TopicDraft) {
    Text("Diagnostic question mapping · current revisions only")
    if (questions.isEmpty()) Text("No questions in the Practice bank.")
    val stale = draft.questions.filterNot { ref -> questions.any(ref::matches) }
    if (stale.isNotEmpty()) {
        Text("${stale.size} stale question mappings. Remove them before saving.")
        LearningButton("Remove stale mappings", "tutor-question-stale") {
            draft.questions = draft.questions.filter { ref -> questions.any(ref::matches) }
        }
    }
    questions.forEach { entry ->
        val selected = draft.questions.any { it.matches(entry) }
        val prompt = (entry.content as QuestionDraft).prompt
        LearningButton((if (selected) "Selected: " else "") + prompt, "tutor-map-${entry.id}",
            selected || draft.questions.size < TutorLimits.QUESTIONS) {
            val remaining = draft.questions.filterNot { it.id == entry.id }
            draft.questions = if (selected) remaining else remaining + TutorRef(entry.id, entry.revision)
        }
    }
}

@Composable
private fun TutorTopicLink(previous: LearningEntry?, draft: TopicDraft) {
    val model = checkNotNull(LocalLearningModel.current)
    if (model.anchor != null) {
        Text("Admitted reader position · exact edition, PDF page or approximate EPUB locator")
        LearningButton(if (draft.linkReader) "Selected: Link reader position" else "Link reader position",
            "tutor-topic-link") { draft.linkReader = !draft.linkReader }
    }
    if ((previous?.content as? TutorTopic)?.source != null) TutorOriginalSource(checkNotNull(previous))
}
