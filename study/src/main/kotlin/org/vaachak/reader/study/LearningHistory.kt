package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.LearningReview
import org.vaachak.study.core.vault.LearningSnapshot
import org.vaachak.study.core.vault.PracticeItem
import org.vaachak.study.core.vault.PracticeRound
import java.util.UUID

private const val RECENT_RATING_LIMIT = 20

@Composable
internal fun LearningHistory(model: LearningUiModel, data: LearningSnapshot, start: (PracticeRound) -> Unit) {
    var selected by remember { mutableStateOf<UUID?>(null) }
    val items = data.attempts[selected]
    if (items != null) {
        AttemptDetail(model, selected, items, start) { selected = null }
        return
    }
    Text("Learning history")
    Text("${data.reviews.size} recorded card ratings · ${data.attempts.size} completed practice attempts")
    if (data.attempts.isEmpty()) Text("No completed practice yet.")
    data.attempts.entries.sortedByDescending { (_, rows) -> (rows.first().content as PracticeItem).at }
        .forEach { (id, rows) ->
            val correct = rows.count { (it.content as PracticeItem).correct }
            LearningButton("Practice · $correct / ${rows.size}", "learning-attempt-$id") { selected = id }
        }
    ExamHistory(data) { model.viewExamResult(it) }
    Text("Recent card ratings")
    data.reviews.sortedByDescending { (it.content as LearningReview).at }.take(RECENT_RATING_LIMIT).forEach { entry ->
        val review = entry.content as LearningReview
        Text("${review.rating.name} · next interval ${review.after.days} day(s) · revision ${review.cardRevision}")
    }
}

@Composable
private fun AttemptDetail(model: LearningUiModel, id: UUID?, entries: List<LearningEntry>,
                          start: (PracticeRound) -> Unit, back: () -> Unit) {
    val attempt = checkNotNull(id)
    var deleting by remember { mutableStateOf(false) }
    val items = entries.map { it.content as PracticeItem }
    val correct = items.count { it.correct }
    Text("Practice result · $correct / ${items.size}")
    Text("${items.size - correct} incorrect · no penalty · observed performance, not mastery")
    items.groupBy { it.question.topic }.forEach { (topic, group) ->
        Text("$topic: ${group.count { it.correct }} / ${group.size}")
    }
    entries.sortedBy { (it.content as PracticeItem).position }.forEach { AttemptQuestion(it) }
    LearningButton("Practice missed historical questions", "learning-retry-missed", correct < items.size) {
        model.task({ retry(attempt) }, start)
    }
    LearningButton("Delete attempt", "learning-delete-attempt") { deleting = true }
    if (deleting) {
        Text("Delete this historical attempt? This is logical deletion, not secure erasure.")
        LearningButton("Confirm delete attempt", "learning-confirm-attempt") {
            model.save({ deleteAttempt(attempt) }, back)
        }
        LearningButton("Keep attempt", "learning-keep-attempt") { deleting = false }
    }
    LearningButton("Back to history", "learning-attempt-back", action = back)
    LearningBack(back)
}

@Composable
private fun AttemptQuestion(entry: LearningEntry) {
    val item = entry.content as PracticeItem
    val question = item.question
    Text("${item.position + 1}. ${question.prompt}")
    Text("Submitted: ${item.selected.sorted().joinToString { question.options[it] }}")
    Text("Correct: ${question.correct.sorted().joinToString { question.options[it] }}")
    Text(question.explain)
    Text(if (item.correct) "Correct" else "Incorrect")
    if (hasLearningSource(entry)) LearningSource(entry)
}

@Composable
internal fun LearningImportPreview(model: LearningUiModel, preview: LearningPreview) {
    Text("Review import · no records written yet")
    when (preview) {
        is LearningPreview.Cards -> {
            Text("${preview.drafts.size} flashcards")
            preview.drafts.forEach { Text("${it.front}\n${it.back}") }
            LearningButton("Import all cards", "learning-import-confirm") {
                model.save({ importCards(preview.deck, preview.drafts) }) { model.showPreview(null) }
            }
        }
        is LearningPreview.Questions -> {
            Text("${preview.drafts.size} questions")
            preview.drafts.forEach { Text("${it.topic} · ${it.prompt}\n${it.options.joinToString()}\n${it.explain}") }
            LearningButton("Import all questions", "learning-import-confirm") {
                model.save({ importQuestions(preview.drafts) }) { model.showPreview(null) }
            }
        }
    }
    LearningButton("Cancel import", "learning-import-preview-cancel") { model.showPreview(null) }
    LearningBack { model.showPreview(null) }
}
