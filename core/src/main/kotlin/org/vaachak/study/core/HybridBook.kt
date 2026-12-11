package org.vaachak.study.core

import android.content.Context
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.search.search
import org.readium.r2.shared.util.getOrElse

internal data class HybridChapter(val href: String, val label: String, val location: EpubLocation)
internal data class HybridContents(val chapter: Int, val label: String, val fragment: String?, val depth: Int)
internal data class HybridHit(val chapter: Int, val locator: Locator)

internal const val EPUB_OPEN_TIMEOUT_MS = 30_000L
private const val MAX_SEARCH_QUERY = 100
private const val MAX_SEARCH_PAGES = 32
private const val MAX_SEARCH_HITS = 100

/** Actual Readium positions/search, bound to a verified private edition. */
internal class HybridBook internal constructor(
    private val prepared: EpubBoundary.Prepared,
    private val publication: Publication,
    val reading: HybridReadingAccess,
    val chapters: List<HybridChapter>,
    val positions: HybridPositions,
    val contents: List<HybridContents>,
) : AutoCloseable {
    val title = publication.metadata.title.orEmpty()
    val httpAttempts get() = reading.httpAttempts

    suspend fun router(appearance: HybridAppearance): PassiveResourceRouter = withContext(reading.io) {
        reading.authorize()
        passiveRouter(prepared, appearance)
    }

    suspend fun search(query: String): List<HybridHit> = withContext(reading.io) {
        withTimeout(EPUB_OPEN_TIMEOUT_MS) {
            require(query.isNotBlank() && query.length <= MAX_SEARCH_QUERY)
            reading.authorize()
            val iterator = checkNotNull(publication.search(query))
            try {
                val hits = mutableListOf<HybridHit>()
                repeat(MAX_SEARCH_PAGES) {
                    currentCoroutineContext().ensureActive()
                    val page = iterator.next().getOrElse { error("Publication search failed") }
                    if (page == null) {
                        reading.authorize()
                        return@withTimeout hits.toList()
                    }
                    for (locator in page.locators) {
                        val href = locator.href.toString().substringBefore('#')
                        val index = chapters.indexOfFirst { it.href == href }
                        check(index >= 0) { "Search result outside admitted spine" }
                        hits.add(HybridHit(index, locator))
                        if (hits.size == MAX_SEARCH_HITS) {
                            reading.authorize()
                            return@withTimeout hits.toList()
                        }
                    }
                }
                reading.authorize()
                hits.toList()
            } finally { iterator.close() }
        }
    }

    override fun close() { try { publication.close() } finally { prepared.close() } }

    companion object {
        suspend fun open(context: Context, store: EpubReadingStore, document: LibraryDocument,
                         sourceRoot: File, workspace: File, io: CoroutineDispatcher): HybridBook =
            HybridBookOpener(context, store, sourceRoot, workspace, io).open(document)
    }
}

internal class HybridReadingAccess(
    private val store: EpubReadingStore, private val identity: EpubIdentity, private val spine: Set<String>,
    val httpAttempts: AtomicInteger, val io: CoroutineDispatcher,
) {
    suspend fun authorize() { check(store.authorize(identity.profile, identity.document) == identity) }
    fun anchor(location: EpubLocation): ReaderSourceAnchor.Epub {
        EpubLocatorJson.validate(location)
        return ReaderSourceAnchor.Epub(ReaderEdition(identity.profile, identity.document, identity.sha256),
            EpubLocatorCodec.encode(identity, spine, location))
    }
    fun location(anchor: ReaderSourceAnchor.Epub): EpubLocation {
        require(anchor.edition == ReaderEdition(identity.profile, identity.document, identity.sha256))
        return EpubLocatorCodec.decode(identity, spine, anchor.locator).also(EpubLocatorJson::validate)
    }
    suspend fun load() = store.load(identity, spine)
    suspend fun save(location: EpubLocation) = store.save(identity, spine, location)
    suspend fun bookmark(location: EpubLocation) = store.addBookmark(identity, spine, location)
    suspend fun remove(id: String) = store.removeBookmark(identity, id)
}
