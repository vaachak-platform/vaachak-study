package org.vaachak.study.core.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.LibraryRepository

@RunWith(AndroidJUnit4::class)
class ProtectedLearningNativeTest {
    @Test fun realClockAndFactoryBridgeReopensEncryptedRecords() = runBlocking {
        VaultFixture().use { fixture ->
            fixture.initialize()
            val context = ApplicationProvider.getApplicationContext<Context>()
            val clock = AndroidExamClock(context)
            val before = clock.now()
            val after = clock.now()
            assertTrue(after.elapsed >= before.elapsed)
            assertEquals(before.boot, after.boot)
            assertTrue(before.wall > 0)
            withContext(Dispatchers.Main) {
                val lifecycle = VaultLifecycle()
                val factory = ProtectedNotesFactory(fixture.db, library(fixture), Dispatchers.IO)
                val learning = factory.createLearning(lifecycle, clock)
                var clears = 0
                val clear = { clears++; Unit }
                assertFalse(learning.open(fixture.profile.toString(), clear))
                assertFalse(learning.guarded { error("Unopened lease") })
                foreground(fixture, lifecycle)
                assertTrue(learning.open(fixture.profile.toString(), clear))
                val deck = success(learning) { deck("Protected synthetic deck") }.decks.single()
                success(learning) { card(deck.id, CardDraft("Synthetic front", "Synthetic back")) }
                assertEquals(1, success(learning) { snapshot() }.cards.size)
                learning.close()
                learning.close()
                assertEquals(1, clears)
                assertTrue(learning.open(fixture.profile.toString(), clear))
                assertEquals(deck.id, success(learning) { snapshot() }.decks.single().id)
                // A Notes lease must revoke the Learning lease before exposing private data.
                val notes = factory.create(lifecycle)
                assertTrue(notes.open(fixture.profile.toString()) {})
                assertEquals(2, clears)
                assertFalse(learning.guarded { error("Old lease") })
                notes.close()
            }
        }
    }

    @Test fun mappedFailuresDoNotPublishOrRevokeValidLease() = runBlocking {
        VaultFixture().use { fixture ->
            fixture.initialize()
            withContext(Dispatchers.Main) {
                val lifecycle = VaultLifecycle()
                foreground(fixture, lifecycle)
                val learning = bridge(fixture, lifecycle)
                assertTrue(learning.open(fixture.profile.toString()) {})
                try {
                    val deck = success(learning) { deck("Unique deck") }.decks.single()
                    assertEquals(NotesFailure.INVALID, failure(learning) { deck("Unique deck"); Unit })
                    assertEquals(NotesFailure.UNAVAILABLE, failure(learning) { delete(UUID.randomUUID(), 1); Unit })
                    assertEquals(NotesFailure.CONFLICT, failure(learning) { delete(deck.id, 2); Unit })
                    // Exercise the protected asynchronous failure boundary with synthetic worker errors.
                    assertEquals(NotesFailure.FAILED, failure(learning) { throw GeneralSecurityException("Synthetic") })
                    assertEquals(NotesFailure.FAILED, failure(learning) { throw IOException("Synthetic") })
                    assertEquals(deck.id, success(learning) { snapshot() }.decks.single().id)
                    assertTrue(learning.guarded {})
                } finally { learning.close() }
            }
        }
    }

    @Test fun backgroundCancelsPendingWorkAndClearsPublication() = runBlocking {
        VaultFixture().use { fixture ->
            fixture.initialize()
            withContext(Dispatchers.Main) {
                val lifecycle = VaultLifecycle()
                foreground(fixture, lifecycle)
                val learning = bridge(fixture, lifecycle)
                var cleared = false
                assertTrue(learning.open(fixture.profile.toString()) { cleared = true })
                val entered = CompletableDeferred<Unit>()
                val release = CompletableDeferred<Unit>()
                var published = false
                learning.run({ entered.complete(Unit); release.await() }, { published = true }, { published = true })
                withTimeout(TIMEOUT_MS) { entered.await() }
                lifecycle.background()
                release.complete(Unit)
                yield()
                assertTrue(cleared)
                assertFalse(published)
                assertFalse(learning.guarded { error("Closed lease") })
                learning.run<Unit>({ error("Closed action executed") }, { published = true }, { published = true })
                assertFalse(published)
            }
        }
    }

    @Test fun expiredWorkerRevokesCurrentLeaseWithoutReportingSuccess() = runBlocking {
        VaultFixture().use { fixture ->
            fixture.initialize()
            withContext(Dispatchers.Main) {
                val lifecycle = VaultLifecycle()
                foreground(fixture, lifecycle)
                val learning = bridge(fixture, lifecycle)
                val cleared = CompletableDeferred<Unit>()
                assertTrue(learning.open(fixture.profile.toString()) { cleared.complete(Unit) })
                var reported = false
                learning.run<Unit>({ throw VaultSessionExpired() }, { reported = true }, { reported = true })
                withTimeout(TIMEOUT_MS) { cleared.await() }
                assertFalse(reported)
                assertFalse(learning.guarded {})
                foreground(fixture, lifecycle)
                assertTrue(learning.open(fixture.profile.toString()) {})
                assertTrue(success(learning) { snapshot() }.entries.isEmpty())
                learning.close()
            }
        }
    }

    private fun foreground(fixture: VaultFixture, lifecycle: VaultLifecycle) {
        lifecycle.foreground { VaultEligibility(fixture.active, true, true, false) }
    }
    private fun library(fixture: VaultFixture) = LibraryRepository(fixture.db,
        ApplicationProvider.getApplicationContext<Context>(), Dispatchers.IO)
    private fun bridge(fixture: VaultFixture, lifecycle: VaultLifecycle) =
        ProtectedLearning(fixture.db, lifecycle, library(fixture), Dispatchers.IO,
            ExamClock { ExamMoment(100, 100, 1) })
    private suspend fun <T> success(access: ProtectedLearning, action: suspend LearningSession.() -> T): T {
        val result = CompletableDeferred<T>()
        access.run(action, { result.complete(it) }, { result.completeExceptionally(IllegalStateException(it.name)) })
        return withTimeout(TIMEOUT_MS) { result.await() }
    }
    private suspend fun failure(access: ProtectedLearning, action: suspend LearningSession.() -> Unit): NotesFailure {
        val result = CompletableDeferred<NotesFailure>()
        access.run(action, { result.completeExceptionally(IllegalStateException("Unexpected success")) },
            { result.complete(it) })
        return withTimeout(TIMEOUT_MS) { result.await() }
    }
    private companion object { const val TIMEOUT_MS = 30_000L }
}
