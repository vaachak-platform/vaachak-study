package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.CardRating
import org.vaachak.study.core.vault.ExamItem
import org.vaachak.study.core.vault.LearningCard
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.LearningScheduler
import org.vaachak.study.core.vault.NotesSource
import org.vaachak.study.core.vault.QuestionDraft
import org.vaachak.study.core.vault.PracticeItem

@Composable
internal fun CardReview(queue: List<LearningEntry>, back: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    var index by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    val entry = queue.getOrNull(index)
    if (entry == null) {
        Text("Review complete · $index ratings saved")
        LearningButton("Back to Practice", "learning-review-done", action = back)
        LearningBack(back)
        return
    }
    val card = entry.content as LearningCard
    Text("Review ${index + 1} of ${queue.size}")
    Text(card.draft.front)
    if (!revealed) LearningButton("Reveal answer", "learning-reveal") { revealed = true }
    else {
        Text(card.draft.back)
        if (card.draft.source != null) LearningSource(entry, "End review and open original source")
        CardRating.entries.forEach { rating ->
            val interval = LearningScheduler.next(card.schedule, rating,
                maxOf(System.currentTimeMillis(), card.schedule.dueAt))
            val label = if (interval.days == 0) "10 minutes" else "${interval.days} day(s)"
            LearningButton("${rating.name.lowercase().replaceFirstChar { it.uppercase() }} · $label",
                "learning-rate-${rating.name}") {
                model.save({ rate(entry.id, entry.revision, rating) }) { index++; revealed = false }
            }
        }
    }
    LearningButton("End review (saved ratings retained)", "learning-review-end", action = back)
    LearningBack(back)
}

@Composable
internal fun LearningSource(entry: LearningEntry, label: String = "Open original source") {
    val model = checkNotNull(LocalLearningModel.current)
    val route = LocalNotesRoute.current
    var notice by remember(entry.id) { mutableStateOf<String?>(null) }
    LearningButton(label, "learning-source-${entry.id}", route != null) {
        model.task({ source(entry.id, entry.revision) }) { result ->
            if (result is NotesSource.Available && route != null) {
                model.focus(false)
                model.close()
                route.openSource(result.anchor)
            } else notice = when (result) {
                NotesSource.Missing -> "Original source missing. Learning content retained."
                NotesSource.Changed -> "Source edition changed. No automatic remap."
                else -> "Original position unavailable. Learning content retained."
            }
        }
    }
    notice?.let { Text(it) }
}

internal fun hasLearningSource(entry: LearningEntry): Boolean = when (val content = entry.content) {
    is LearningCard -> content.draft.source != null
    is QuestionDraft -> content.source != null
    is PracticeItem -> content.question.source != null
    is ExamItem -> content.question.source != null
    else -> false
}
