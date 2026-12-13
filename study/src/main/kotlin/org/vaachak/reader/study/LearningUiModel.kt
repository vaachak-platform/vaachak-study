package org.vaachak.reader.study

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.vaachak.study.core.ReaderSourceAnchor
import org.vaachak.study.core.vault.CardDraft
import org.vaachak.study.core.vault.LearningSession
import org.vaachak.study.core.vault.LearningSnapshot
import org.vaachak.study.core.vault.NotesFailure
import org.vaachak.study.core.vault.ProtectedLearning
import org.vaachak.study.core.vault.QuestionDraft
import java.util.UUID

internal sealed interface LearningPreview {
    class Cards(val deck: UUID, val drafts: List<CardDraft>) : LearningPreview
    class Questions(val drafts: List<QuestionDraft>) : LearningPreview
}

internal class LearningUiModel(private val access: ProtectedLearning) {
    var data by mutableStateOf<LearningSnapshot?>(null)
        private set
    var opened by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var focused by mutableStateOf(false)
        private set
    var anchor by mutableStateOf<ReaderSourceAnchor?>(null)
        private set
    var preview by mutableStateOf<LearningPreview?>(null)
        private set

    fun enter(profile: String, source: ReaderSourceAnchor?, ready: () -> Unit = {}) {
        if (!access.open(profile, ::clear)) return
        opened = true
        anchor = source
        task({ snapshot() }) { data = it; ready() }
    }

    fun close() = access.close()
    fun guarded(action: () -> Unit) { access.guarded(action) }
    fun focus(value: Boolean) = guarded { focused = value }
    fun consumeAnchor() = guarded { anchor = null }
    fun showPreview(value: LearningPreview?) = guarded { preview = value }

    fun save(action: suspend LearningSession.() -> LearningSnapshot, complete: () -> Unit = {}) =
        task(action) { data = it; complete() }

    fun <T> task(action: suspend LearningSession.() -> T, complete: (T) -> Unit) {
        if (busy) return
        if (!access.guarded { busy = true; message = null }) return
        access.run(action, { value -> busy = false; complete(value) }, ::failed)
    }

    private fun failed(error: NotesFailure) {
        busy = false
        message = when (error) {
            NotesFailure.CONFLICT -> "Saved revision changed or collection is not empty. Reload and retry."
            NotesFailure.INVALID -> "Invalid or duplicate learning data, or capacity reached. Nothing committed."
            NotesFailure.UNAVAILABLE -> "Saved data or original source unavailable."
            NotesFailure.FAILED -> "Learning operation failed. No success was reported."
        }
    }

    private fun clear() {
        data = null
        opened = false
        busy = false
        message = null
        focused = false
        anchor = null
        preview = null
    }
}
