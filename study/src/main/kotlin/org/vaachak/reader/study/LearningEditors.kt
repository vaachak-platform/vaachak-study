package org.vaachak.reader.study

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.vaachak.study.core.vault.CardDraft
import org.vaachak.study.core.vault.LearningCard
import org.vaachak.study.core.vault.LearningDeck
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.LearningLimits
import org.vaachak.study.core.vault.LearningSnapshot
import org.vaachak.study.core.vault.QuestionDraft
import org.vaachak.study.core.vault.QuestionType
import java.util.UUID

@Composable
internal fun LearningField(label: String, tag: String, value: String, limit: Int, update: (String) -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    OutlinedTextField(value, { next -> model.guarded { update(next.take(limit)) } },
        Modifier.fillMaxWidth().testTag(tag), enabled = !model.busy, label = { Text(label) })
}

@Composable
internal fun DeckEditor(entry: LearningEntry?, back: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    var name by remember(entry?.id) { mutableStateOf((entry?.content as? LearningDeck)?.name.orEmpty()) }
    Text(if (entry == null) "New deck" else "Rename deck")
    LearningField("Deck name", "learning-deck-name", name, LearningLimits.NAME) { name = it }
    LearningButton("Save deck", "learning-save-deck", name.isNotBlank()) { model.save({ deck(name, entry) }, back) }
    LearningDiscard(back)
}

@Composable
internal fun CardEditor(data: LearningSnapshot, deck: UUID, entry: LearningEntry?, back: () -> Unit) {
    val model = checkNotNull(LocalLearningModel.current)
    val old = entry?.content as? LearningCard
    val source = if (entry == null) model.anchor else old?.draft?.source
    var selected by remember(entry?.id, deck) { mutableStateOf(old?.deck ?: deck) }
    var front by remember(entry?.id) { mutableStateOf(old?.draft?.front.orEmpty()) }
    var answer by remember(entry?.id) { mutableStateOf(old?.draft?.back.orEmpty()) }
    var reset by remember { mutableStateOf(false) }
    Text(if (entry == null) "New flashcard" else "Edit flashcard")
    Text("Deck")
    data.decks.forEach { item ->
        LearningButton((if (selected == item.id) "Selected: " else "") + (item.content as LearningDeck).name,
            "learning-card-deck-${item.id}") { selected = item.id }
    }
    LearningField("Front (required)", "learning-front", front, LearningLimits.TEXT) { front = it }
    LearningField("Back (required)", "learning-back", answer, LearningLimits.TEXT) { answer = it }
    if (source != null) Text("Linked reader position · original edition only")
    if (old != null) {
        LearningButton(if (reset) "Reset to new: selected" else "Keep schedule: selected", "learning-reset-schedule") {
            reset = !reset
        }
        Text(if (reset) "Saving will reset the schedule; prior ratings remain."
            else "Saving preserves due date and history.")
        if (entry != null && source != null) LearningSource(entry, "Discard changes and open original source")
    }
    LearningButton("Save card", "learning-save-card", front.isNotBlank() && answer.isNotBlank()) {
        model.save({ card(selected, CardDraft(front, answer, source), entry, reset) }, back)
    }
    LearningDiscard(back)
}

@Composable
internal fun LearningDiscard(back: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    LearningBack { confirm = true }
    LearningButton("Cancel / back", "learning-cancel") { confirm = true }
    if (confirm) {
        Text("Discard unsaved changes?")
        LearningButton("Discard changes", "learning-discard", action = back)
        LearningButton("Keep editing", "learning-keep") { confirm = false }
    }
}

@Composable
internal fun LearningDelete(entry: LearningEntry, label: String, enabled: Boolean = true) {
    val model = checkNotNull(LocalLearningModel.current)
    var confirm by remember(entry.id) { mutableStateOf(false) }
    LearningButton(label, "learning-delete-${entry.id}", enabled) { confirm = true }
    if (confirm) {
        Text("Logical deletion only. Saved review history and attempt snapshots remain unchanged.")
        LearningButton("Confirm deletion", "learning-confirm-delete-${entry.id}") {
            model.save({ delete(entry.id, entry.revision) }) { confirm = false }
        }
        LearningButton("Keep", "learning-keep-${entry.id}") { confirm = false }
    }
}
