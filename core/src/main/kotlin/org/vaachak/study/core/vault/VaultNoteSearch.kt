package org.vaachak.study.core.vault

import java.text.Normalizer
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal class VaultSearchHit(val id: UUID, val notebook: UUID?, val title: String, val revision: Long)
internal class VaultSearchResult(val hits: List<VaultSearchHit>, val incomplete: Boolean)

internal fun normalizedNoteText(value: String): String =
    Normalizer.normalize(value, Normalizer.Form.NFKC).lowercase(Locale.ROOT)

/** One bounded scan; no persisted index, search history, snippets or whole-vault materialization. */
internal class VaultNoteSearch(
    private val repository: VaultRepository,
    private val session: VaultSession,
    private val io: CoroutineDispatcher,
) {
    suspend fun find(token: VaultSessionToken, text: String): VaultSearchResult {
        val result = scan(token, text)
        session.requireCurrent(token)
        return result
    }

    private suspend fun scan(token: VaultSessionToken, text: String): VaultSearchResult = withContext(io) {
        require(text.length in 1..MAX_INPUT) { "Invalid search text" }
        val needle = normalizedNoteText(text.trim())
        require(needle.isNotBlank() && needle.length <= MAX_NORMALIZED) { "Invalid search text" }
        val scan = Scan(needle)
        var cursor: UUID? = null
        do {
            currentCoroutineContext().ensureActive()
            val page = repository.listNotebooks(token, VaultPageRequest(cursor, PAGE_SIZE))
            for (record in page.records) {
                if (!scan.accept(record) || !scanNotes(token, record.identity.record, scan)) {
                    session.requireCurrent(token)
                    return@withContext scan.result(incomplete = true)
                }
            }
            cursor = page.nextAfter
        } while (cursor != null)
        session.requireCurrent(token)
        scan.result(incomplete = false)
    }

    private suspend fun scanNotes(token: VaultSessionToken, notebook: UUID, scan: Scan): Boolean {
        var cursor: UUID? = null
        do {
            currentCoroutineContext().ensureActive()
            val page = repository.listNotes(token, notebook, VaultPageRequest(cursor, PAGE_SIZE))
            if (!page.records.all(scan::accept)) return false
            cursor = page.nextAfter
        } while (cursor != null)
        return true
    }

    private class Scan(private val needle: String) {
        private var visited = 0
        private val hits = mutableListOf<VaultSearchHit>()

        fun accept(record: VaultRecord): Boolean {
            if (visited == MAX_RECORDS || hits.size == MAX_HITS) return false
            visited++
            val payload = record.payload
            if (listOf(payload.title, payload.body, payload.excerpt).any { normalizedNoteText(it).contains(needle) }) {
                val identity = record.identity
                hits += VaultSearchHit(identity.record, identity.parent, payload.title, identity.revision)
            }
            return true
        }

        fun result(incomplete: Boolean) = VaultSearchResult(hits.toList(), incomplete)
    }

    private companion object {
        const val MAX_INPUT = 128
        const val MAX_NORMALIZED = 512
        const val MAX_RECORDS = 500
        const val MAX_HITS = 20
        const val PAGE_SIZE = 10
    }
}
