package org.vaachak.reader.study

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.vaachak.study.core.vault.LearningEntry
import org.vaachak.study.core.vault.startExam
import org.vaachak.study.core.vault.LearningSnapshot
import org.vaachak.study.core.vault.PracticeRound
import java.util.UUID

private const val BACK_TO_PRACTICE = "Back to Practice"
private const val HUB_TAG = "learning-hub"

private enum class LearningScreen {
    HUB, DECKS, CARDS, BANK, HISTORY, REVIEW, PRACTICE, EDIT_DECK, EDIT_CARD, EDIT_QUESTION
}

private class LearningNavigation {
    var screen by mutableStateOf(LearningScreen.HUB)
    var deck by mutableStateOf<UUID?>(null)
    var editing by mutableStateOf<LearningEntry?>(null)
    var queue by mutableStateOf<List<LearningEntry>>(emptyList())
    var round by mutableStateOf<PracticeRound?>(null)
}

@Composable
internal fun LearningPrivate(model: LearningUiModel, pick: (UUID?) -> Unit) {
    val active = model.exam
    if (active != null) {
        ExamActive(active)
        return
    }
    val data = model.data
    if (data == null) {
        Text(if (model.busy) "Loading learning data…" else "Learning data unavailable.")
        LearningButton("Lock and reopen", "learning-reopen", action = model::close)
        return
    }
    val nav = remember { LearningNavigation() }
    val result = model.submittedExam
    val preview = model.preview
    when {
        result != null -> ExamResult(data, result) { round ->
            model.viewExamResult(null)
            startPractice(model, nav, round)
        }
        preview != null -> LearningImportPreview(model, preview)
        else -> LearningBrowse(model, data, nav, pick)
    }
}

@Composable
private fun LearningBrowse(model: LearningUiModel, data: LearningSnapshot, nav: LearningNavigation,
                           pick: (UUID?) -> Unit) {
    if (model.busy) Text("Working…")
    when (nav.screen) {
        LearningScreen.HUB -> LearningHub(model, data, nav)
        LearningScreen.DECKS -> LearningDecks(model, data, nav)
        LearningScreen.CARDS -> LearningCards(model, data, nav, pick)
        LearningScreen.BANK -> LearningBank(model, data, nav, pick)
        LearningScreen.HISTORY -> LearningHistory(model, data) { round -> startPractice(model, nav, round) }
        else -> LearningFocused(model, data, nav)
    }
    if (nav.screen == LearningScreen.HISTORY) LearningButton(BACK_TO_PRACTICE, HUB_TAG) {
        nav.screen = LearningScreen.HUB
    }
}

@Composable
private fun LearningFocused(model: LearningUiModel, data: LearningSnapshot, nav: LearningNavigation) {
    when (nav.screen) {
        LearningScreen.EDIT_DECK -> DeckEditor(nav.editing) { nav.screen = LearningScreen.DECKS; model.focus(false) }
        LearningScreen.EDIT_CARD -> CardEditor(data, checkNotNull(nav.deck), nav.editing) {
            nav.screen = LearningScreen.CARDS; model.focus(false); model.consumeAnchor()
        }
        LearningScreen.EDIT_QUESTION -> QuestionEditor(nav.editing) {
            nav.screen = LearningScreen.BANK; model.focus(false); model.consumeAnchor()
        }
        LearningScreen.REVIEW -> CardReview(nav.queue) { nav.screen = LearningScreen.HUB; model.focus(false) }
        LearningScreen.PRACTICE -> PracticeReview(checkNotNull(nav.round)) {
            nav.round = null; nav.screen = LearningScreen.HISTORY; model.focus(false)
        }
        else -> Unit
    }
}

private fun edit(model: LearningUiModel, nav: LearningNavigation, screen: LearningScreen,
                 entry: LearningEntry? = null) {
    nav.editing = entry
    nav.screen = screen
    model.focus(true)
}

private fun startPractice(model: LearningUiModel, nav: LearningNavigation, round: PracticeRound) {
    nav.round = round
    nav.screen = LearningScreen.PRACTICE
    model.focus(true)
}

@Composable
private fun LearningHub(model: LearningUiModel, data: LearningSnapshot, nav: LearningNavigation) {
    val due = data.due(System.currentTimeMillis()).take(org.vaachak.study.core.vault.LearningLimits.MAX_BATCH)
    val anchor = model.anchor
    if (anchor != null) {
        Text("Create from the admitted reader position. PDF page or approximate EPUB locator, not exact selection.")
        LearningButton("Choose a deck for a linked card", "learning-linked-card") { nav.screen = LearningScreen.DECKS }
        LearningButton("Create linked question", "learning-linked-question") {
            edit(model, nav, LearningScreen.EDIT_QUESTION)
        }
        LearningButton("Cancel source draft", "learning-linked-cancel") { model.consumeAnchor() }
    }
    Text("${data.decks.size} decks · ${data.cards.size} cards · ${data.questions.size} questions")
    Text("${data.due(System.currentTimeMillis()).size} cards due")
    LearningButton("Refresh due reviews", "learning-refresh") { model.save({ snapshot() }) }
    LearningButton("Review due cards", "learning-review", due.isNotEmpty() && anchor == null) {
        nav.queue = due; nav.screen = LearningScreen.REVIEW; model.focus(true)
    }
    LearningButton("Decks and flashcards", "learning-decks") { nav.screen = LearningScreen.DECKS }
    LearningButton("Question bank", "learning-bank") { nav.screen = LearningScreen.BANK }
    PracticeSetup(data) { topic, count -> model.task({ practice(topic, count) }) { startPractice(model, nav, it) } }
    LearningButton("History and mistakes", "learning-history") { nav.screen = LearningScreen.HISTORY }
    ExamSetup(data) { topic, rules -> model.examTask { startExam(topic, rules) } }
    LearningButton("Lock private learning", "learning-lock", action = model::close)
}

@Composable
private fun LearningDecks(model: LearningUiModel, data: LearningSnapshot, nav: LearningNavigation) {
    Text("Decks")
    if (data.decks.isEmpty()) Text("No decks. Create a deck to add cards.")
    LearningButton("Create deck", "learning-new-deck") { edit(model, nav, LearningScreen.EDIT_DECK) }
    data.decks.forEach { entry ->
        val deck = entry.content as org.vaachak.study.core.vault.LearningDeck
        LearningButton(deck.name, "learning-deck-${entry.id}") {
            nav.deck = entry.id
            nav.screen = LearningScreen.CARDS
        }
        LearningButton("Rename ${deck.name}", "learning-rename-${entry.id}") {
            edit(model, nav, LearningScreen.EDIT_DECK, entry)
        }
        LearningDelete(entry, "Delete empty deck", data.cards.none {
            (it.content as org.vaachak.study.core.vault.LearningCard).deck == entry.id
        })
    }
    LearningButton(BACK_TO_PRACTICE, HUB_TAG) { nav.screen = LearningScreen.HUB }
}

@Composable
private fun LearningCards(model: LearningUiModel, data: LearningSnapshot, nav: LearningNavigation,
                          pick: (UUID?) -> Unit) {
    val deck = checkNotNull(nav.deck)
    val cards = data.cards.filter { (it.content as org.vaachak.study.core.vault.LearningCard).deck == deck }
    Text("Flashcards")
    LearningButton("Create card", "learning-new-card") { edit(model, nav, LearningScreen.EDIT_CARD) }
    LearningButton("Import cards (JSON)", "learning-import-cards") { pick(deck) }
    cards.forEach { entry ->
        val card = entry.content as org.vaachak.study.core.vault.LearningCard
        LearningButton(card.draft.front, "learning-card-${entry.id}") {
            edit(model, nav, LearningScreen.EDIT_CARD, entry)
        }
        LearningDelete(entry, "Delete card")
    }
    LearningButton("Back to decks", "learning-decks-back") { nav.screen = LearningScreen.DECKS }
}

@Composable
private fun LearningBank(model: LearningUiModel, data: LearningSnapshot, nav: LearningNavigation,
                          pick: (UUID?) -> Unit) {
    Text("Question bank")
    LearningButton("Create question", "learning-new-question") { edit(model, nav, LearningScreen.EDIT_QUESTION) }
    LearningButton("Import questions (JSON)", "learning-import-questions") { pick(null) }
    data.questions.forEach { entry ->
        val question = entry.content as org.vaachak.study.core.vault.QuestionDraft
        Text(question.topic)
        LearningButton(question.prompt, "learning-question-${entry.id}") {
            edit(model, nav, LearningScreen.EDIT_QUESTION, entry)
        }
        LearningDelete(entry, "Delete question")
    }
    LearningButton(BACK_TO_PRACTICE, HUB_TAG) { nav.screen = LearningScreen.HUB }
}
