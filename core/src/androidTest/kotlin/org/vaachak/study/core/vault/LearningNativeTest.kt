package org.vaachak.study.core.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryRepository

@RunWith(AndroidJUnit4::class)
class LearningNativeTest {
    @Test fun encryptedScheduleReopenAndProfileIsolation() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val marker = "learning-private-${UUID.randomUUID()}"
            val access = access(f, token)
            val deck = access.deck(marker).decks.single()
            val card = access.card(deck.id, CardDraft(marker, "Synthetic answer")).cards.single()
            access.rate(card.id, card.revision, CardRating.GOOD)
            f.assertNoCanary(marker)
            f.reopen()
            val reopened = access(f, f.session.begin(f.profile))
            val saved = reopened.snapshot()
            assertEquals(marker, (saved.cards.single().content as LearningCard).draft.front)
            assertEquals(1, saved.reviews.size)
            assertTrue(saved.due(System.currentTimeMillis()).isEmpty())
            f.db.profiles().activate(f.other.toString())
            rejects<VaultSessionExpired> { reopened.snapshot() }
            f.active = f.other
            assertTrue(access(f, f.session.begin(f.other)).snapshot().entries.isEmpty())
        }
    }

    @Test fun duplicateBatchRollbackAndStaleRevision() = runBlocking {
        VaultFixture().use { f ->
            val access = access(f, f.initialize())
            val deck = access.deck("Synthetic deck").decks.single()
            val card = access.card(deck.id, CardDraft("Original", "A")).cards.single()
            rejects<IllegalArgumentException> {
                access.importCards(deck.id, listOf(CardDraft("New", "B"), CardDraft("original", "C")))
            }
            assertEquals(1, access.snapshot().cards.size)
            access.card(deck.id, CardDraft("Edited", "A"), card)
            rejects<VaultConflict> { access.rate(card.id, card.revision, CardRating.GOOD) }
            assertTrue(access.snapshot().reviews.isEmpty())
            f.session.invalidate()
            rejects<VaultSessionExpired> { access.snapshot() }
        }
    }

    @Test fun attemptSnapshotAndIdempotentSubmission() = runBlocking {
        VaultFixture().use { f ->
            val access = access(f, f.initialize())
            val draft = QuestionDraft("Topic", QuestionType.MULTIPLE, "Question",
                QuestionChoices(listOf("A", "B", "C"), setOf(0, 2)), "Synthetic explanation")
            val question = access.question(draft).questions.single()
            val round = access.practice(null, 1)
            access.question(QuestionDraft("Topic", QuestionType.SINGLE, "Edited",
                QuestionChoices(listOf("A", "B"), setOf(1)), "E"),
                question)
            val result = access.finish(round, listOf(setOf(0))).attempts
                .getValue(round.id).single().content as PracticeItem
            assertEquals("Question", result.question.prompt)
            assertEquals(false, result.correct)
            rejects<IllegalArgumentException> { access.finish(round, listOf(setOf(0))) }
            val retry = access.retry(round.id)
            val saved = access.finish(retry, listOf(setOf(0, 2)))
            assertEquals(true, (saved.attempts.getValue(retry.id).single().content as PracticeItem).correct)
            f.assertNoCanary("Synthetic explanation")
        }
    }

    @Test fun exactSourceAndMissingSourcePreserveCard() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val library = library(f)
            val access = access(f, token, library)
            val deck = access.deck("Deck").decks.single()
            val document = (library.importStream(f.profile.toString(), "synthetic.pdf") {
                InstrumentationRegistry.getInstrumentation().context.assets.open("s02/text.pdf")
            } as ImportResult.Added).document
            try {
                val anchor = library.openPdf(document.profileId, document.id).use { it.anchor(1) }
                val card = access.card(deck.id, CardDraft("Linked Q", "A", anchor)).cards.single()
                assertTrue(access.source(card.id, card.revision) is NotesSource.Available)
                library.remove(document.profileId, document.id)
                assertEquals(NotesSource.Missing, access.source(card.id, card.revision))
                assertEquals("Linked Q", (access.snapshot().cards.single().content as LearningCard).draft.front)
            } finally {
                if (f.db.library().find(document.profileId, document.id) != null) {
                    library.remove(document.profileId, document.id)
                }
            }
        }
    }

    private fun library(f: VaultFixture) = LibraryRepository(f.db,
        ApplicationProvider.getApplicationContext<Context>(), Dispatchers.IO)
    private fun access(f: VaultFixture, token: VaultSessionToken, library: LibraryRepository = library(f)) =
        LearningSession(LearningRepository(f.db, f.session, Dispatchers.IO),
            VaultLinkedNotes(f.db, f.session, f.repository, library), token)
}
