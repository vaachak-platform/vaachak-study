package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.TutorDiagnosticView
import org.vaachak.study.core.vault.TutorWorkspace
import org.vaachak.study.core.vault.discardTutorDiagnostic
import org.vaachak.study.core.vault.submitTutorDiagnostic
import org.vaachak.study.core.vault.tutorDiagnosticAnswer

@Composable
internal fun TutorDiagnosticRunScreen(view: TutorDiagnosticView) {
    val model = checkNotNull(LocalLearningModel.current)
    if (view.score != null) {
        DiagnosticResult(view)
        LearningButton("Back to Tutor", "tutor-diagnostic-done", action = model::refreshTutor)
        LearningBack(model::refreshTutor)
        return
    }
    val answer: (Set<Int>, Int) -> Unit = { selected, cursor ->
        model.task({ tutorDiagnosticAnswer(view.ref, selected, cursor) }) {
            model.publishTutor(TutorWorkspace.Diagnostic(it))
        }
    }
    Text("Diagnostic · ${view.cursor + 1} of ${view.prompts.size}")
    if (view.repeated.any { it }) Text("Repeat diagnostic · repeated revisions are not new evidence.")
    DiagnosticQuestion(view, answer)
    DiagnosticSubmit(view)
    TutorRunExit { model.task({ discardTutorDiagnostic(view.ref) }) { model.refreshTutor() } }
}

@Composable
private fun DiagnosticQuestion(view: TutorDiagnosticView, answer: (Set<Int>, Int) -> Unit) {
    val question = view.prompts[view.cursor]
    Text(question.prompt)
    question.options.forEachIndexed { index, option ->
        LearningButton((if (index in question.selected) "Selected: " else "") + option,
            "tutor-diagnostic-answer-$index") {
            answer(tutorSelection(question.type, question.selected, index), view.cursor)
        }
    }
    LearningButton("Clear response", "tutor-diagnostic-clear", question.selected.isNotEmpty()) {
        answer(emptySet(), view.cursor)
    }
    LearningButton("Previous question", "tutor-diagnostic-previous", view.cursor > 0) {
        answer(question.selected, view.cursor - 1)
    }
    LearningButton("Next question", "tutor-diagnostic-next", view.cursor < view.prompts.lastIndex) {
        answer(question.selected, view.cursor + 1)
    }
}

@Composable
private fun DiagnosticSubmit(view: TutorDiagnosticView) {
    val model = checkNotNull(LocalLearningModel.current)
    var confirm by remember(view.ref.revision) { mutableStateOf(false) }
    val answered = view.prompts.count { it.selected.isNotEmpty() }
    Text("$answered answered · ${view.prompts.size - answered} unanswered")
    LearningButton("Review submission", "tutor-diagnostic-submit") { confirm = true }
    if (confirm) {
        Text("Submit these saved responses permanently? Unanswered questions receive no credit.")
        LearningButton("Confirm submission", "tutor-diagnostic-confirm") {
            model.task({ submitTutorDiagnostic(view.ref) }) { model.publishTutor(TutorWorkspace.Diagnostic(it)) }
        }
        LearningButton("Continue diagnostic", "tutor-diagnostic-continue") { confirm = false }
    }
}

@Composable
private fun DiagnosticResult(view: TutorDiagnosticView) {
    val score = checkNotNull(view.score)
    Text("Diagnostic submitted · ${score.correct} correct / ${score.total}")
    Text("Historical topic revision ${view.topic.revision} · frozen question revisions")
    Text("${score.incorrect} incorrect · ${score.unanswered} unanswered. Not a mastery certification.")
    view.prompts.forEachIndexed { index, prompt ->
        Text(prompt.prompt)
        Text("Question revision ${view.questionRefs[index].revision}" +
            (if (view.repeated[index]) " · repeat" else ""))
        Text("Submitted: ${prompt.selected.sorted().joinToString { prompt.options[it] }.ifEmpty { "Unanswered" }}")
        Text("Correct: ${view.correctChoices[index].sorted().joinToString { prompt.options[it] }}")
        Text(view.explanations[index])
    }
}
