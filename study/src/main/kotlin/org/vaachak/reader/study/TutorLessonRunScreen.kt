package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import org.vaachak.study.core.vault.TutorLessonAction
import org.vaachak.study.core.vault.TutorLessonView
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.discardTutorLesson
import org.vaachak.study.core.vault.tutorLessonAction

@Composable
internal fun TutorLessonRunScreen(view: TutorLessonView) {
    val model = checkNotNull(LocalLearningModel.current)
    if (view.completed) {
        Text("Lesson completed · objectives acknowledged, not mastery")
        LearningButton("Back to Tutor", "tutor-completed", action = model::refreshTutor)
        LearningBack(model::refreshTutor)
        return
    }
    val action: (TutorLessonAction) -> Unit = { next ->
        model.task({ tutorLessonAction(view.ref, next) }) { model.publishTutor(TutorWorkspace.Lesson(it)) }
    }
    Text("Lesson · ${view.cursor + 1} of ${view.count} · frozen revision ${view.frozenLessonRevision}")
    if (view.prerequisiteOverride) Text("Prerequisite override recorded for this session.")
    Text(view.text)
    view.hints.forEach { Text("Hint: $it") }
    if (view.canHint) LearningButton("Show next hint", "tutor-lesson-hint") { action(TutorLessonAction.Hint) }
    if (view.prompt != null) LessonQuestion(view, action)
    if (view.canReveal) LearningButton("Reveal author's example", "tutor-lesson-reveal") {
        action(TutorLessonAction.Reveal)
    }
    view.example?.let { Text("Author's example: $it · self-review only") }
    LessonNavigation(view, action)
    TutorRunExit { model.task({ discardTutorLesson(view.ref) }) { model.refreshTutor() } }
}

@Composable
private fun LessonQuestion(view: TutorLessonView, action: (TutorLessonAction) -> Unit) {
    Text(checkNotNull(view.prompt))
    view.options.forEachIndexed { index, option ->
        LearningButton((if (index in view.selected) "Selected: " else "") + option,
            "tutor-lesson-answer-$index", !view.checked) {
            action(TutorLessonAction.Select(tutorSelection(view.type, view.selected, index)))
        }
    }
    LearningButton("Check answer", "tutor-lesson-check", view.selected.isNotEmpty() && !view.checked) {
        action(TutorLessonAction.Check)
    }
    if (view.checked) {
        Text(if (view.correctness == true) "Correct" else "Incorrect")
        Text("Correct: ${view.correctChoices.sorted().joinToString { view.options[it] }}")
        view.explanation?.let { Text(it) }
        if (view.assisted) Text("Hint-assisted response; not independent assessment evidence.")
    }
}

@Composable
private fun LessonNavigation(view: TutorLessonView, action: (TutorLessonAction) -> Unit) {
    val canAcknowledge = !view.done && !view.canReveal && (view.prompt == null || view.checked)
    if (view.done) Text("Block acknowledged")
    LearningButton("Acknowledge reviewed block", "tutor-lesson-ack", canAcknowledge) {
        action(TutorLessonAction.Acknowledge)
    }
    LearningButton("Previous block", "tutor-lesson-previous", view.cursor > 0) {
        action(TutorLessonAction.Navigate(view.cursor - 1))
    }
    LearningButton("Next block", "tutor-lesson-next", view.cursor + 1 < view.count) {
        action(TutorLessonAction.Navigate(view.cursor + 1))
    }
    LearningButton("Finish lesson", "tutor-lesson-finish", view.readyToFinish) { action(TutorLessonAction.Finish) }
}
