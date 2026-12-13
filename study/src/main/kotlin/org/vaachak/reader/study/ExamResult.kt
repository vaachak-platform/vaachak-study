package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.util.UUID
import org.vaachak.study.core.vault.ExamHeader
import org.vaachak.study.core.vault.ExamItem
import org.vaachak.study.core.vault.ExamScore
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.LearningSnapshot
import org.vaachak.study.core.vault.PracticeRound
import org.vaachak.study.core.vault.deleteExam
import org.vaachak.study.core.vault.examHeaders
import org.vaachak.study.core.vault.examItems
import org.vaachak.study.core.vault.retryExam

@Composable
internal fun ExamHistory(data: LearningSnapshot, open: (UUID) -> Unit) {
    Text("Completed examinations")
    val headers = data.examHeaders().sortedByDescending { (it.content as ExamHeader).timing.start.wall }
    if (headers.isEmpty()) Text("No examinations submitted yet.")
    headers.forEach { entry ->
        val header = entry.content as ExamHeader
        val score = ExamScore.calculate(data.examItems(entry.id).map { it.content as ExamItem }, header.rules)
        LearningButton("Exam · ${examPoints(score.quarters)} / ${score.total}", "exam-result-${entry.id}") {
            open(entry.id)
        }
    }
}

@Composable
internal fun ExamResult(data: LearningSnapshot, id: UUID, retry: (PracticeRound) -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    val entry = data.examHeaders().singleOrNull { it.id == id }
    if (entry == null) {
        Text("Submitted examination unavailable.")
        LearningButton("Back to Practice", "exam-result-back") { model.viewExamResult(null) }
        return
    }
    val header = entry.content as ExamHeader
    val entries = data.examItems(id)
    val items = entries.map { it.content as ExamItem }
    val score = ExamScore.calculate(items, header.rules)
    Text("Examination result · ${examPoints(score.quarters)} / ${score.total}")
    Text("${score.correct} correct · ${score.incorrect} incorrect · ${score.unanswered} unanswered")
    Text("${header.end.name.replace('_', ' ')} · observed performance, not mastery")
    items.groupBy { it.question.topic }.forEach { (topic, group) ->
        Text("$topic: ${group.count { it.pointsCorrect }} / ${group.size}")
    }
    entries.forEach { ExamResultQuestion(it) }
    LearningButton("Practice missed historical questions", "exam-retry", score.correct < score.total) {
        model.task({ retryExam(id) }, retry)
    }
    ExamDelete(entry)
    LearningButton("Back to Practice", "exam-result-back") { model.viewExamResult(null) }
    LearningBack { model.viewExamResult(null) }
}

@Composable
private fun ExamResultQuestion(entry: LearningEntry) {
    val item = entry.content as ExamItem
    val question = item.question
    Text("${item.position + 1}. ${question.prompt}")
    val submitted = if (item.selected.isEmpty()) "Unanswered" else item.selected.sorted()
        .joinToString { question.options[it] }
    Text("Submitted: $submitted")
    Text("Correct: ${question.correct.sorted().joinToString { question.options[it] }}")
    Text(question.explain)
    if (hasLearningSource(entry)) LearningSource(entry)
}

@Composable
private fun ExamDelete(entry: LearningEntry) {
    val model = checkNotNull(LocalLearningModel.current)
    var confirm by remember(entry.id) { mutableStateOf(false) }
    LearningButton("Delete examination history", "exam-delete") { confirm = true }
    if (confirm) {
        Text("Delete this submitted examination? This is logical deletion, not secure erasure.")
        LearningButton("Confirm deletion", "exam-confirm-delete") {
            model.examTask { deleteExam(entry.id, entry.revision) }
        }
        LearningButton("Keep result", "exam-keep-result") { confirm = false }
    }
}
