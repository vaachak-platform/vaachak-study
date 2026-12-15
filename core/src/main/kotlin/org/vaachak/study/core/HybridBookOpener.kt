package org.vaachak.study.core

import android.content.Context
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.services.positionsByReadingOrder
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.HttpClient
import org.readium.r2.shared.util.http.HttpRequest
import org.readium.r2.shared.util.http.HttpStreamResponse
import org.readium.r2.shared.util.http.HttpTry
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

private const val MAX_CONTENT_LINKS = 512

/** Tracks ownership explicitly across cancellable dispatcher returns. */
internal class HybridBookOpener(
    private val context: Context, private val store: EpubReadingStore,
    private val sourceRoot: File, private val workspace: File, private val io: CoroutineDispatcher,
) {
    private val attempts = AtomicInteger(0)

    suspend fun open(document: LibraryDocument): HybridBook {
        var opened: HybridBook? = null
        var transferred = false
        try {
            val book = withContext(io) {
                withTimeout(EPUB_OPEN_TIMEOUT_MS) { build(document).also { opened = it } }
            }
            transferred = true
            return book
        } finally {
            if (!transferred) withContext(NonCancellable + io) { opened?.close() }
        }
    }

    private suspend fun build(document: LibraryDocument): HybridBook {
        val identity = store.authorize(document.profileId, document.id)
        check(identity.sha256 == document.sha256) { "EPUB edition identity differs" }
        val source = EpubSourceVerification.file(sourceRoot, identity, document.sizeBytes)
        val scope = EpubBoundary.Scope(identity.profile, identity.document, identity.sha256)
        val job = currentCoroutineContext()
        val prepared = EpubBoundary.prepare(EpubBoundary.Grant(identity.profile, scope), scope,
            workspace, { source.inputStream() }) { job.ensureActive() }
        var publication: Publication? = null
        var transferred = false
        try {
            check(store.authorize(identity.profile, identity.document) == identity) { "EPUB authorization changed" }
            val opened = openPublication(context, prepared.file)
            publication = opened
            val book = assemble(prepared, opened, identity)
            transferred = true
            return book
        } finally {
            if (!transferred) try { publication?.close() } finally { prepared.close() }
        }
    }

    private suspend fun assemble(prepared: EpubBoundary.Prepared, publication: Publication,
                                 identity: EpubIdentity): HybridBook {
        val spine = prepared.spine
        check(publication.readingOrder.map { it.href.toString() } == spine) { "Readium spine differs from admission" }
        val groups = publication.positionsByReadingOrder()
        check(groups.size == spine.size) { "Readium position groups differ from admission" }
        val toc = contents(publication.tableOfContents, spine)
        val chapters = groups.mapIndexed { index, positions -> chapter(index, spine, positions, toc) }
        check(store.authorize(identity.profile, identity.document) == identity) { "EPUB authorization changed" }
        val locations = groups.mapIndexed { index, group ->
            group.map { locator ->
                check(locator.href.toString() == spine[index]) { "Readium position outside admitted chapter" }
                EpubLocation(spine[index], locator.toJSON().toString()).also(EpubLocatorJson::validate)
            }
        }
        val reading = HybridReadingAccess(store, identity, spine.toSet(), attempts, io)
        return HybridBook(prepared, publication, reading, chapters, HybridPositions(chapters, locations), toc)
    }

    private fun chapter(index: Int, spine: List<String>, positions: List<Locator>,
                        toc: List<HybridContents>): HybridChapter {
        val locator = positions.firstOrNull() ?: error("Missing Readium chapter position")
        check(locator.href.toString() == spine[index] && locator.locations.progression == 0.0) {
            "Invalid initial Readium chapter position"
        }
        val location = EpubLocation(spine[index], locator.toJSON().toString())
        EpubLocatorJson.validate(location)
        check(Locator.fromJSON(JSONObject(location.json)) == locator) { "Readium locator round trip failed" }
        return HybridChapter(spine[index], toc.firstOrNull { it.chapter == index }?.label
            ?: "Chapter ${index + 1}", location)
    }

    private fun contents(links: List<Link>, spine: List<String>): List<HybridContents> {
        val result = mutableListOf<HybridContents>()
        fun visit(link: Link, depth: Int) {
            val href = link.href.toString()
            val index = spine.indexOf(href.substringBefore('#'))
            check(index >= 0) { "Contents target outside admitted spine" }
            result += HybridContents(index, link.title ?: "Chapter ${index + 1}",
                href.substringAfter('#', "").ifEmpty { null }, depth, !link.title.isNullOrBlank())
            check(result.size <= MAX_CONTENT_LINKS) { "Contents link limit exceeded" }
            link.children.forEach { visit(it, depth + 1) }
        }
        links.forEach { visit(it, 0) }
        check(result.isNotEmpty()) { "Missing publication contents" }
        return result
    }

    private suspend fun openPublication(context: Context, file: File): Publication {
        val offline = object : HttpClient {
            override suspend fun stream(request: HttpRequest): HttpTry<HttpStreamResponse> {
                attempts.incrementAndGet()
                error("HTTP forbidden")
            }
        }
        val retriever = AssetRetriever(context.contentResolver, offline)
        val asset = retriever.retrieve(file).getOrElse { error("Prepared asset retrieval failed") }
        return PublicationOpener(DefaultPublicationParser(context, offline, retriever, null))
            .open(asset, allowUserInteraction = false).getOrElse { error("Prepared publication open failed") }
    }
}
