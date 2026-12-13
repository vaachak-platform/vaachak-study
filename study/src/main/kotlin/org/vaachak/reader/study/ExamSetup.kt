package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.ExamRules
import org.vaachak.study.core.vault.LearningLimits
import org.vaachak.study.core.vault.LearningSnapshot
import org.vaachak.study.core.vault.QuestionDraft

private class ExamSetupState {
    var topic by mutableStateOf<String?>(null)
    var count by mutableStateOf("10")
    var duration by mutableStateOf("30")
    var penalty by mutableIntStateOf(0)
    var confirm by mutableStateOf(false)
}

@Composable
internal fun ExamSetup(data: LearningSnapshot, start: (String?, ExamRules) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    LearningButton("Mock examination", "exam-setup", data.questions.isNotEmpty()) { expanded = !expanded }
    if (!expanded) return
    val state = remember { ExamSetupState() }
    val topics = data.questions.map { (it.content as QuestionDraft).topic }.distinct().sorted()
    ExamTopic(state, topics)
    LearningField("Question count (1–100)", "exam-count", state.count,
        LearningLimits.MAX_BATCH.toString().length) { state.count = it; state.confirm = false }
    LearningField("Duration (1–180 minutes)", "exam-duration", state.duration,
        ExamRules.MAX_MINUTES.toString().length) { state.duration = it; state.confirm = false }
    ExamPenalty(state)
    val requested = state.count.toIntOrNull()?.takeIf { it in 1..LearningLimits.MAX_BATCH } ?: 0
    val available = data.questions.count { state.topic == null || (it.content as QuestionDraft).topic == state.topic }
    val actual = minOf(requested, available)
    val minutes = state.duration.toIntOrNull()?.takeIf { it in 1..ExamRules.MAX_MINUTES }
    Text("$actual available questions · ${minutes ?: 0} minutes · wrong penalty ${examPoints(state.penalty)}")
    Text("Correct +1, unanswered 0, exact-set answers. No answer feedback until submission. Time continues away.")
    LearningButton("Review examination rules", "exam-review-rules", actual > 0 && minutes != null) {
        state.confirm = true
    }
    if (state.confirm && minutes != null && actual > 0) {
        Text("Start $actual questions for $minutes minutes? The question snapshot and rules will be fixed.")
        LearningButton("Start examination", "exam-start") {
            start(state.topic, ExamRules(actual, minutes, state.penalty))
        }
        LearningButton("Cancel setup", "exam-cancel-setup") { state.confirm = false }
    }
}

@Composable
private fun ExamTopic(state: ExamSetupState, topics: List<String>) {
    LearningButton(if (state.topic == null) "Selected: All topics" else "All topics", "exam-topic-all") {
        state.topic = null; state.confirm = false
    }
    topics.forEachIndexed { index, topic ->
        LearningButton((if (state.topic == topic) "Selected: " else "") + topic, "exam-topic-$index") {
            state.topic = topic; state.confirm = false
        }
    }
}

@Composable
private fun ExamPenalty(state: ExamSetupState) {
    Text("Penalty per wrong answer")
    ExamRules.PENALTIES.forEach { penalty ->
        LearningButton((if (state.penalty == penalty) "Selected: " else "") + examPoints(penalty),
            "exam-penalty-$penalty") { state.penalty = penalty; state.confirm = false }
    }
}

internal fun examPoints(quarters: Int): String = java.math.BigDecimal.valueOf(quarters.toLong())
    .divide(java.math.BigDecimal.valueOf(ExamRules.POINT.toLong())).stripTrailingZeros().toPlainString()
