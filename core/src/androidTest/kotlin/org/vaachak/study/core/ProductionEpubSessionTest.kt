package org.vaachak.study.core

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProductionEpubSessionTest {
    @Test fun actualPositionsAndDisplayPersistAndRevocationDeniesResources() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        val profile = UUID.randomUUID().toString()
        val other = UUID.randomUUID().toString()
        val root = File(context.noBackupFilesDir, "study-documents-v1")
        val io = TrackingIo()
        val repo = LibraryRepository(db, context, io)
        try {
            db.profiles().insert(Profile(profile, "Reader", true))
            db.profiles().insert(Profile(other, "Other", false))
            val doc = (repo.importStream(profile, "long.epub") {
                InstrumentationRegistry.getInstrumentation().context.assets.open("s024d/long.epub")
            } as ImportResult.Added).document
            val target = EpubTarget(0, progression = 0.75)
            val display = HybridAppearance(ReaderPaper.SEPIA, ReaderFamily.SANS, ReaderSpacing.RELAXED, 140)
            val first = openObserved(repo, doc, io)
            val restored = try {
                check(runCatching { repo.openEpub(doc) }.isFailure)
                val competing = LibraryRepository(db, context, Dispatchers.IO)
                check(runCatching { competing.openEpub(doc) }.isFailure)
                io.observed { exerciseFirstSession(first, target, display) }
            } finally { io.observed { closeFromCancelledCaller(first) } }
            val workspace = File(context.cacheDir.canonicalFile, EpubWorkspace.NAME)
            check(!workspace.exists()) { "EPUB workspace retained after close" }
            check(runCatching { repo.openEpub(doc.copy(sha256 = "0".repeat(SHA_HEX_LENGTH))) }.isFailure)
            check(!workspace.exists()) { "EPUB workspace retained after failed open" }
            val second = repo.openEpub(doc)
            try {
                check(second.state().target == restored)
                val anchor = verifySourceAnchor(second, restored, doc.sha256, other)
                check(second.state().bookmarks.single().target == restored)
                check(second.appearance() == display)
                check(io.observed { second.search("vaachakneedle") }.any { it.target.chapter == 1 })
                val page = second.page(restored, display)
                db.profiles().activate(other)
                withTimeout(REVOKE_TIMEOUT_MS) {
                    while (page.resource("GET", page.url, true)?.input?.use { true } == true) delay(REVOKE_POLL_MS)
                }
                check(!second.authorized.first())
                check(page.resource("GET", page.url, true) == null)
                check(runCatching { second.source.resolve(anchor) }.isFailure)
                check(runCatching { second.save(target) }.isFailure)
                check(runCatching { second.display(HybridAppearance()) }.isFailure)
            } finally { second.close() }
            second.close()
            check(!workspace.exists())
            check(EpubDisplayPreferences(context, other).read() == HybridAppearance())
            db.profiles().activate(profile)
            repo.remove(profile, doc.id)
        } finally {
            db.close()
            File(root, profile).deleteRecursively()
            File(root, other).deleteRecursively()
            context.getSharedPreferences("study-epub-display-v1", Context.MODE_PRIVATE).edit().remove(profile).commit()
        }
        Unit
    }

    private suspend fun openObserved(repo: LibraryRepository, doc: LibraryDocument, io: TrackingIo): EpubSession {
        verifyCancelledOpen(repo, doc)
        val before = io.count
        val session = repo.openEpub(doc)
        if (io.count <= before) {
            session.close()
            error("Opening EPUB did not use the injected dispatcher")
        }
        return session
    }

    private suspend fun verifyCancelledOpen(repo: LibraryRepository, doc: LibraryDocument) = coroutineScope {
        launch(start = CoroutineStart.UNDISPATCHED) {
            currentCoroutineContext().cancel()
            val result = runCatching { repo.openEpub(doc) }
            result.getOrNull()?.close()
            check(result.exceptionOrNull() is kotlinx.coroutines.CancellationException)
        }.join()
    }

    private suspend fun verifySourceAnchor(
        session: EpubSession, target: EpubTarget, sha256: String, other: String,
    ): ReaderSourceAnchor.Epub {
        val anchor = session.source.anchor(target)
        check(anchor.edition.sha256 == sha256 && session.source.resolve(anchor) == target)
        check(runCatching { session.source.resolve(anchor.copy(edition = anchor.edition.copy(profileId = other))) }
            .isFailure)
        return anchor
    }

    private suspend fun exerciseFirstSession(
        first: EpubSession,
        target: EpubTarget,
        display: HybridAppearance,
    ): EpubTarget {
        val page = first.page(target, display)
        check(page.resource("GET", page.url, true)?.input?.use { it.read() >= 0 } == true)
        first.save(target)
        val saved = checkNotNull(first.state().target)
        check(saved.chapter == 0 && saved.progression > 0.0 && saved.progression < 1.0)
        val id = first.bookmark(target)
        check(first.bookmark(target) == id)
        first.display(display)
        val next = first.page(EpubTarget(1), display)
        check(page.resource("GET", page.url, true) == null)
        check(next.resource("GET", next.url, true)?.input?.use { it.read() >= 0 } == true)
        return saved
    }

    private suspend fun closeFromCancelledCaller(session: EpubSession) = coroutineScope {
        launch(start = CoroutineStart.UNDISPATCHED) {
            currentCoroutineContext().cancel()
            session.close()
        }.join()
    }

    private companion object {
        const val SHA_HEX_LENGTH = 64
        const val REVOKE_TIMEOUT_MS = 10_000L
        const val REVOKE_POLL_MS = 50L
    }
}

/** Delegates scheduling to real IO, but verifies the injected boundary is exercised. */
private class TrackingIo : CoroutineDispatcher() {
    private val calls = AtomicInteger()
    val count get() = calls.get()
    suspend fun <T> observed(action: suspend () -> T): T {
        val before = calls.get()
        return action().also { check(calls.get() > before) }
    }
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        calls.incrementAndGet()
        Dispatchers.IO.dispatch(context, block)
    }
}
