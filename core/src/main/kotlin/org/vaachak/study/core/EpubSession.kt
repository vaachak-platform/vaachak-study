package org.vaachak.study.core

import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class EpubSession internal constructor(
    private val book: HybridBook,
    private val preferences: EpubDisplayPreferences,
    authorization: Flow<Boolean>,
    private val io: CoroutineDispatcher,
    private val cleanup: () -> Unit,
) {
    private val gate = Mutex()
    private val guard = EpubAuthorization(authorization)
    private val valid = guard.valid
    val authorized = guard.authorized
    private var closed = false
    private var activePage: AtomicBoolean? = null
    private var cached: Pair<HybridAppearance, PassiveResourceRouter>? = null
    val chapters = book.chapters.map { it.label }
    val contents = book.contents.map { EpubContents(it.label, EpubTarget(it.chapter, it.fragment), it.depth) }
    val authoredContents = contents.filterIndexed { index, _ -> book.contents[index].authoredLabel }
    val title = book.title
    val source = SourceAccess()

    inner class SourceAccess internal constructor() {
        suspend fun anchor(target: EpubTarget): ReaderSourceAnchor.Epub = access {
            require(target.chapter in chapters.indices)
            book.reading.anchor(book.positions.nearest(target))
        }
        suspend fun resolve(anchor: ReaderSourceAnchor.Epub): EpubTarget = access {
            book.positions.target(EpubResume.Saved(book.reading.location(anchor)))
                ?: throw IllegalArgumentException("EPUB source position is unavailable.")
        }
    }

    suspend fun state(): EpubSessionState = access {
        val state = book.reading.load()
        val target = book.positions.target(state.resume)
        EpubSessionState(target, state.resume !is EpubResume.Empty && target == null,
            state.bookmarks.map { EpubBookmarkItem(it.id, book.positions.target(it.resume)) })
    }
    suspend fun appearance(): HybridAppearance = access { preferences.read() }
    suspend fun display(value: HybridAppearance) = access { preferences.write(value) }
    suspend fun page(target: EpubTarget, appearance: HybridAppearance): EpubRenderPage = access {
        require(target.chapter in chapters.indices)
        activePage?.set(false)
        val router = cached?.takeIf { it.first == appearance }?.second ?: book.router(appearance).also {
            cached = appearance to it
        }
        val current = AtomicBoolean(true)
        activePage = current
        EpubRenderPage(router, book.chapters.map { it.href }, target, valid, current)
    }
    suspend fun save(target: EpubTarget) = access { book.reading.save(book.positions.nearest(target)) }
    suspend fun bookmark(target: EpubTarget) = access { book.reading.bookmark(book.positions.nearest(target)) }
    suspend fun remove(id: String) = access { check(book.reading.remove(id)) }
    suspend fun search(query: String): List<EpubSearchHit> = access {
        book.search(query).map { hit ->
            EpubSearchHit(chapters[hit.chapter], EpubTarget(hit.chapter,
                progression = hit.locator.locations.progression?.coerceIn(0.0, 1.0) ?: 0.0))
        }
    }
    suspend fun close() {
        valid.set(false)
        withContext(NonCancellable + io) {
            gate.withLock {
                if (!closed) {
                    closed = true
                    cached = null
                    activePage?.set(false)
                    activePage = null
                    try { guard.close(); book.close() } finally { cleanup() }
                }
            }
        }
    }
    private suspend fun <T> access(action: suspend () -> T): T = withContext(io) {
        gate.withLock {
            check(!closed && valid.get()) { "EPUB session closed" }
            runCatching { book.reading.authorize() }.getOrElse {
                if (it !is CancellationException) valid.set(false)
                throw it
            }
            check(valid.get()) { "EPUB authorization revoked" }
            val result = action()
            check(valid.get()) { "EPUB authorization revoked" }
            result
        }
    }
}
