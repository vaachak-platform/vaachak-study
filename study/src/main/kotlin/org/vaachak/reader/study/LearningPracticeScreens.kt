package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.LearningLimits
import org.vaachak.study.core.vault.LearningSnapshot
import org.vaachak.study.core.vault.PracticeRound
import org.vaachak.study.core.vault.NotesSource
import org.vaachak.study.core.vault.QuestionDraft
import org.vaachak.study.core.vault.QuestionType

@Composable
internal fun PracticeSetup(data: LearningSnapshot, start: (String?, Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    LearningButton("Quick practice", "learning-practice-setup", data.questions.isNotEmpty()) { expanded = !expanded }
    if (!expanded) return
    var topic by remember { mutableStateOf<String?>(null) }
    var requested by remember { mutableStateOf("10") }
    val topics = data.questions.map { (it.content as QuestionDraft).topic }.distinct().sorted()
    LearningButton(if (topic == null) "Selected: All topics" else "All topics", "learning-topic-all") { topic = null }
    topics.forEachIndexed { index, name ->
        LearningButton((if (topic == name) "Selected: " else "") + name, "learning-topic-$index") { topic = name }
    }
    LearningField("Question count (1–100)", "learning-practice-count", requested,
        LearningLimits.MAX_BATCH.toString().length) { requested = it }
    val available = data.questions.count { topic == null || (it.content as QuestionDraft).topic == topic }
    val count = requested.toIntOrNull()?.takeIf { it in 1..LearningLimits.MAX_BATCH }
    val actual = minOf(count ?: 0, available)
    Text("$actual questions · untimed · immediate explanations · no penalty")
    LearningButton("Start practice ($actual questions)", "learning-start-practice", actual > 0) { start(topic, actual) }
}

private class PracticeProgress {
    var position by mutableIntStateOf(0)
    var selected by mutableStateOf<Set<Int>>(emptySet())
    var checked by mutableStateOf(false)
    var answers by mutableStateOf<List<Set<Int>>>(emptyList())
    var confirmExit by mutableStateOf(false)

    fun choose(type: QuestionType, index: Int) {
        if (checked) return
        selected = if (type == QuestionType.MULTIPLE) {
            if (index in selected) selected - index else selected + index
        } else setOf(index)
    }

    fun advance() {
        answers = answers + listOf(selected)
        position++
        selected = emptySet()
        checked = false
    }
}

@Composable
internal fun PracticeReview(round: PracticeRound, done: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    val progress = remember(round.id) { PracticeProgress() }
    val entry = round.questions[progress.position]
    val question = entry.content as QuestionDraft
    Text("Practice ${progress.position + 1} of ${round.questions.size} · untimed")
    Text(question.topic)
    Text(question.prompt)
    Text(questionLabel(question.type))
    question.options.forEachIndexed { index, option ->
        LearningButton((if (index in progress.selected) "Selected: " else "") + option,
            "learning-answer-$index", !progress.checked) { progress.choose(question.type, index) }
    }
    if (!progress.checked) LearningButton("Check answer", "learning-check-answer", progress.selected.isNotEmpty()) {
        progress.checked = true
    } else PracticeChecked(question, progress) {
        if (progress.position == round.questions.lastIndex) {
            model.save({ finish(round, progress.answers + listOf(progress.selected)) }, done)
        } else progress.advance()
    }
    if (progress.checked && question.source != null) PracticeSource(round, progress.position)
    LearningButton("Leave practice", "learning-practice-exit") { progress.confirmExit = true }
    LearningBack { progress.confirmExit = true }
    if (progress.confirmExit) {
        Text("Discard unfinished practice? No completed attempt will be recorded.")
        LearningButton("Discard attempt", "learning-discard-practice", action = done)
        LearningButton("Continue practice", "learning-keep-practice") { progress.confirmExit = false }
    }
}

@Composable
private fun PracticeChecked(question: QuestionDraft, progress: PracticeProgress, advance: () -> Unit) {
    Text(if (progress.selected == question.correct) "Correct" else "Incorrect")
    Text("Correct answer: ${question.correct.sorted().joinToString { question.options[it] }}")
    Text(question.explain)
    if (question.source != null) Text("Original source is linked; opening it before completion discards this attempt.")
    LearningButton("Next / finish", "learning-practice-next", action = advance)
}

@Composable
private fun PracticeSource(round: PracticeRound, position: Int) {
    val model = checkNotNull(LocalLearningModel.current)
    val route = LocalNotesRoute.current
    var confirm by remember(position) { mutableStateOf(false) }
    var notice by remember(position) { mutableStateOf(false) }
    LearningButton("Open original source", "learning-practice-source", route != null) { confirm = true }
    if (confirm) {
        Text("Leave unfinished practice and open the original source? No attempt is recorded.")
        LearningButton("Discard and open source", "learning-practice-source-confirm") {
            model.task({ practiceSource(round, position) }) { result ->
                if (result is NotesSource.Available && route != null) {
                    model.focus(false)
                    model.close()
                    route.openSource(result.anchor)
                } else { notice = true; confirm = false }
            }
        }
        LearningButton("Continue practice", "learning-practice-source-cancel") { confirm = false }
    }
    if (notice) Text("Original source unavailable. Practice remains open.")
}
