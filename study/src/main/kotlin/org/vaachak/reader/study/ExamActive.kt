package org.vaachak.reader.study

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.vaachak.study.core.vault.ExamAction
import org.vaachak.study.core.vault.ExamView
import org.vaachak.study.core.vault.QuestionType
import org.vaachak.study.core.vault.examAction

private const val SECOND_MS = 1000L
private const val MINUTE_SECONDS = 60L
private const val BUSY_POLL_MS = 100L

private fun remaining(view: ExamView): Long {
    val wall = System.currentTimeMillis()
    val elapsed = SystemClock.elapsedRealtime()
    if (wall < view.lastWall || elapsed < view.lastElapsed) return 0
    return minOf(view.wallDeadline - wall, view.elapsedDeadline - elapsed).coerceAtLeast(0)
}

@Composable
internal fun ExamActive(view: ExamView) {
    val model = checkNotNull(LocalLearningModel.current)
    val navigate = LocalStudyNavigation.current
    var time by remember(view.id, view.revision) { mutableLongStateOf(remaining(view)) }
    var confirm by remember(view.id) { mutableStateOf(false) }
    val action: (ExamAction) -> Unit = { next -> model.examTask { examAction(view.id, view.revision, next) } }
    LaunchedEffect(view.id, view.revision) {
        while (true) {
            time = remaining(view)
            if (time <= 0) {
                while (model.busy) delay(BUSY_POLL_MS)
                action(ExamAction.Refresh)
                break
            }
            delay(SECOND_MS)
        }
    }
    val seconds = (time + SECOND_MS - 1) / SECOND_MS
    Text("Examination · ${view.position + 1} of ${view.rules.count}")
    Text("Remaining ${seconds / MINUTE_SECONDS} min ${seconds % MINUTE_SECONDS} sec", Modifier.testTag("exam-timer"))
    if (time <= 0) {
        Text("Deadline reached. Finalizing saved answers; no new answer is accepted.")
        LearningButton("Finalize saved answers", "exam-finalize") { action(ExamAction.Refresh) }
    } else {
        ExamLayout(view, action, !confirm)
        LearningButton("Review submission", "exam-submit") { confirm = true }
    }
    ExamExit(view, confirm, { confirm = false }, { action(ExamAction.Submit) }) {
        model.close(); navigate(Destination.TODAY)
    }
    LearningBack { confirm = true }
}

@Composable
private fun ExamLayout(view: ExamView, action: (ExamAction) -> Unit, enabled: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = StudyLayout.wide(maxWidth.value, LocalDensity.current.fontScale)
        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) { ExamQuestion(view, action, enabled) }
            Column(Modifier.weight(1f)) { ExamNavigator(view, action, enabled) }
        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ExamQuestion(view, action, enabled)
            ExamNavigator(view, action, enabled)
        }
    }
}

@Composable
private fun ExamQuestion(view: ExamView, action: (ExamAction) -> Unit, enabled: Boolean) {
    val question = view.questions[view.position]
    Text(question.topic)
    Text(question.prompt, Modifier.testTag("exam-prompt"))
    Text(questionLabel(question.type))
    question.options.forEachIndexed { index, option ->
        LearningButton((if (index in question.selected) "Selected: " else "") + option, "exam-answer-$index", enabled) {
            val selected = if (question.type == QuestionType.MULTIPLE) {
                if (index in question.selected) question.selected - index else question.selected + index
            } else setOf(index)
            action(ExamAction.Select(selected))
        }
    }
    LearningButton("Clear response", "exam-clear", enabled && question.selected.isNotEmpty()) {
        action(ExamAction.Select(emptySet()))
    }
    LearningButton(if (question.flagged) "Remove flag" else "Flag question", "exam-flag", enabled) {
        action(ExamAction.Flag)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExamNavigator(view: ExamView, action: (ExamAction) -> Unit, enabled: Boolean) {
    val answered = view.questions.count { it.selected.isNotEmpty() }
    Text("$answered answered · ${view.questions.count { it.flagged }} flagged")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        view.questions.forEachIndexed { index, question ->
            val state = (if (index == view.position) "Current, " else "") +
                (if (question.selected.isEmpty()) "unanswered" else "answered") +
                (if (question.flagged) ", flagged" else "")
            LearningButton("${index + 1}: $state", "exam-nav-$index", enabled && index != view.position) {
                action(ExamAction.Navigate(index))
            }
        }
    }
    LearningButton("Previous", "exam-previous", enabled && view.position > 0) {
        action(ExamAction.Navigate(view.position - 1))
    }
    LearningButton("Next", "exam-next", enabled && view.position < view.questions.lastIndex) {
        action(ExamAction.Navigate(view.position + 1))
    }
}

@Composable
private fun ExamExit(view: ExamView, confirm: Boolean, cancel: () -> Unit, submit: () -> Unit, leave: () -> Unit) {
    LearningButton("Save and leave · time continues", "exam-leave", action = leave)
    if (confirm) {
        val answered = view.questions.count { it.selected.isNotEmpty() }
        Text("Submit permanently? $answered answered, ${view.rules.count - answered} unanswered. Time continues.")
        LearningButton("Confirm submission", "exam-confirm-submit", action = submit)
        LearningButton("Continue examination", "exam-continue", action = cancel)
    }
}
