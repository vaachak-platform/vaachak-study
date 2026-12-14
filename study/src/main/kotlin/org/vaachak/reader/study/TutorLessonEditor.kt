package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.util.UUID
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.QuestionDraft
import org.vaachak.study.core.vault.TutorBlock
import org.vaachak.study.core.vault.TutorBlockKind
import org.vaachak.study.core.vault.TutorLesson
import org.vaachak.study.core.vault.TutorLimits
import org.vaachak.study.core.vault.TutorObjective
import org.vaachak.study.core.vault.TutorRef
import org.vaachak.study.core.vault.TutorTopic
import org.vaachak.study.core.vault.saveTutorLesson

private class BlockDraft(objectiveId: UUID, old: TutorBlock? = null) {
    var objective by mutableStateOf(old?.objective ?: objectiveId)
    var kind by mutableStateOf(old?.kind ?: TutorBlockKind.EXPLANATION)
    var text by mutableStateOf(old?.text.orEmpty())
    var hints by mutableStateOf(old?.hints.orEmpty())
    var example by mutableStateOf(old?.example.orEmpty())
    var question by mutableStateOf(old?.question)

    fun build(): TutorBlock {
        val exercise = kind == TutorBlockKind.QUESTION || kind == TutorBlockKind.SELF_REVIEW
        return TutorBlock(kind, objective, text, if (exercise) hints.filter { it.isNotBlank() } else emptyList(),
            example.takeIf { kind == TutorBlockKind.SELF_REVIEW }, question.takeIf { kind == TutorBlockKind.QUESTION })
    }
}

@Composable
internal fun TutorLessonEditor(topic: LearningEntry, questions: List<LearningEntry>, previous: LearningEntry?) {
    val model = checkNotNull(LocalLearningModel.current)
    val objectives = (topic.content as TutorTopic).objectives
    val old = previous?.content as? TutorLesson
    var blocks by remember(topic.id, previous?.id) {
        mutableStateOf(old?.blocks?.map { BlockDraft(objectives.first().id, it) }
            ?: objectives.map { BlockDraft(it.id) })
    }
    Text("Ordered lesson blocks. Every current objective needs an authored block.")
    blocks.forEachIndexed { index, block ->
        androidx.compose.runtime.key(block) {
            Text("Block ${index + 1}")
            BlockEditor(block, objectives, questions, index)
            LearningButton("Remove block ${index + 1}", "tutor-block-remove-$index", blocks.size > 1) {
                blocks = blocks.filterNot { it === block }
            }
            LearningButton("Move block up", "tutor-block-up-$index", index > 0) {
                blocks = blocks.toMutableList().also { java.util.Collections.swap(it, index, index - 1) }
            }
        }
    }
    LearningButton("Add block", "tutor-block-add", blocks.size < TutorLimits.BLOCKS) {
        blocks = blocks + BlockDraft(objectives.first().id)
    }
    LearningButton("Save lesson", "tutor-save-lesson", blocks.all { it.text.isNotBlank() }) {
        model.task({
            saveTutorLesson(TutorLesson(topic.tutorRef(), blocks.map { it.build() }), previous?.tutorRef())
        }) {
            model.refreshTutor()
        }
    }
}

@Composable
private fun BlockEditor(draft: BlockDraft, objectives: List<TutorObjective>,
                        questions: List<LearningEntry>, index: Int) {
    Text("Objective")
    objectives.forEach { objective ->
        LearningButton((if (draft.objective == objective.id) "Selected: " else "") + objective.label,
            "tutor-block-$index-objective-${objective.id}") { draft.objective = objective.id }
    }
    TutorChoices("Block type", "tutor-block-$index-kind", TutorBlockKind.entries, draft.kind) { draft.kind = it }
    TutorField("Authored text", "tutor-block-$index-text", draft.text) { draft.text = it }
    if (draft.kind == TutorBlockKind.SELF_REVIEW) {
        TutorField("Author's example or rubric", "tutor-block-$index-example", draft.example) { draft.example = it }
    }
    if (draft.kind == TutorBlockKind.QUESTION) BlockQuestion(draft, questions, index)
    if (draft.kind == TutorBlockKind.QUESTION || draft.kind == TutorBlockKind.SELF_REVIEW) BlockHints(draft, index)
}

@Composable
private fun BlockQuestion(draft: BlockDraft, questions: List<LearningEntry>, index: Int) {
    Text("Choose an existing question revision")
    if (questions.isEmpty()) Text("No questions available. Author a question in Practice first.")
    questions.forEach { entry ->
        val selected = draft.question?.matches(entry) == true
        LearningButton((if (selected) "Selected: " else "") + (entry.content as QuestionDraft).prompt,
            "tutor-block-$index-question-${entry.id}") { draft.question = entry.tutorRef() }
    }
}

@Composable
private fun BlockHints(draft: BlockDraft, index: Int) {
    draft.hints.forEachIndexed { position, hint ->
        TutorField("Hint ${position + 1}", "tutor-block-$index-hint-$position", hint) { text ->
            draft.hints = draft.hints.toMutableList().also { it[position] = text }
        }
        LearningButton("Remove hint ${position + 1}", "tutor-block-$index-hint-remove-$position") {
            draft.hints = draft.hints.filterIndexed { i, _ -> i != position }
        }
    }
    LearningButton("Add hint", "tutor-block-$index-hint-add", draft.hints.size < TutorLimits.HINTS) {
        draft.hints = draft.hints + ""
    }
}
