package org.vaachak.reader.study

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.vaachak.study.core.EpubRenderPage
import org.vaachak.study.core.EpubSession
import org.vaachak.study.core.EpubTarget
import org.vaachak.study.core.HybridAppearance
import org.vaachak.study.core.ReaderSourceAnchor

private const val POSITION_SAVE_DELAY_MS = 350L

/** Main-thread UI state. Session access and persistence are serialized in core. */
internal class EpubReaderController(val session: EpubSession, private val scope: CoroutineScope) {
    var page by mutableStateOf<EpubRenderPage?>(null)
        private set
    var appearance by mutableStateOf(HybridAppearance())
        private set
    var ready by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var invalid by mutableStateOf(false)
        private set
    var saved by mutableStateOf(false)
        private set
    val tools = EpubReaderToolState(session, ::action)
    val bookmarks get() = tools.bookmarks
    val hits get() = tools.hits
    val searchedQuery get() = tools.searchedQuery
    var highlight by mutableStateOf<String?>(null)
        private set
    private var current = EpubTarget(0)
    val bookmarkTarget get() = current.takeIf { ready }
    val closingTarget get() = current.takeIf { ready && !failed && !closed }
    private var saveJob: Job? = null
    private var closed = false
    private var actionJob: Job? = null

    suspend fun initialize(anchor: ReaderSourceAnchor.Epub? = null) {
        appearance = session.appearance()
        val state = session.state()
        tools.replaceBookmarks(state.bookmarks)
        invalid = anchor == null && state.invalid
        if (!invalid) load(anchor?.let { session.source.resolve(it) } ?: state.target ?: EpubTarget(0), null)
    }
    fun navigate(target: EpubTarget, query: String? = null) = transition {
        invalid = false
        load(target, query)
    }
    private suspend fun load(target: EpubTarget, query: String?) {
        saveJob?.cancel()
        ready = false
        saved = false
        page = null
        current = target
        highlight = query
        val next = session.page(target, appearance)
        if (!closed) page = next
    }
    fun changeDisplay(value: HybridAppearance) = transition {
        session.display(value)
        appearance = value
        load(current.copy(fragment = null), null)
    }
    fun accepts(candidate: EpubRenderPage) = page === candidate && !failed && !closed

    fun frame(candidate: EpubRenderPage, fraction: Double) {
        if (!accepts(candidate)) return
        ready = true
        moved(candidate, fraction)
    }
    fun moved(candidate: EpubRenderPage, fraction: Double) {
        if (!ready || !accepts(candidate)) return
        current = candidate.target.copy(fragment = null, progression = fraction)
        saved = false
        saveJob?.cancel()
        val target = current
        saveJob = scope.launch {
            try {
                delay(POSITION_SAVE_DELAY_MS)
                session.save(target)
                if (accepts(candidate) && current == target) saved = true
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { stop(failure = true) }
        }
    }
    private fun transition(block: suspend () -> Unit) {
        if (busy || failed || closed) return
        val previous = current.takeIf { ready }
        ready = false
        saved = false
        saveJob?.cancel()
        action {
            if (previous != null) session.save(previous)
            block()
        }
    }
    private fun action(block: suspend () -> Unit) {
        if (busy || failed || closed) return
        busy = true
        actionJob = scope.launch {
            try { block() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { stop(failure = true) }
            finally { if (!closed) busy = false }
        }
    }
    fun stop(failure: Boolean = false) {
        if (closed) return
        closed = true
        saveJob?.cancel()
        actionJob?.cancel()
        // Normal disposal must not publish a new frame into a departing composition.
        if (failure) {
            failed = true
            ready = false
            page = null
        }
    }
}
