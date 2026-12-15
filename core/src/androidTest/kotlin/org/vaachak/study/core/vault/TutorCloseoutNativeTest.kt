package org.vaachak.study.core.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.LibraryRepository

@RunWith(AndroidJUnit4::class)
class TutorCloseoutNativeTest {
    @Test fun changedEditionRejectsSelectedTocBatchWithoutWrites() = runBlocking {
        VaultFixture().use { f ->
            val access = tutorNativeSession(f, f.initialize())
            val library = library(f)
            val doc = (library.importStream(f.profile.toString(), "synthetic.epub") {
                InstrumentationRegistry.getInstrumentation().context.assets.open("s024d/long.epub")
            } as ImportResult.Added).document
            try {
                val subject = access.saveTutorSubject("Synthetic curriculum")
                val preview = selectedTopics(library, doc, subject)
                assertTrue(preview.all { access.resolve(checkNotNull(it.source)) is NotesSource.Available })
                val original = access.importTutorTopics(preview)
                assertEquals(2, original.size)
                val pending = preview.mapIndexed { index, topic ->
                    val links = TutorTopicLinks(emptyList(), listOf(TutorObjective(UUID.randomUUID(), "Pending")),
                        emptyList())
                    TutorTopic(subject.id, "Pending $index", index + preview.size, links, topic.source)
                }
                val before = fingerprints(f)
                replaceEditionMetadata(f, doc)
                original.forEach { assertEquals(NotesSource.Changed, access.tutorTopicSource(it)) }
                rejects<VaultReferenceUnavailable> { access.importTutorTopics(pending) }
                assertEquals(before, fingerprints(f))
                val saved = (access.tutorWorkspace() as TutorWorkspace.Browse).topics
                assertEquals(original.map { it.id }.toSet(), saved.map { it.id }.toSet())
                assertEquals(preview.map { it.source }.toSet(), saved.map { (it.content as TutorTopic).source }.toSet())
            } finally {
                if (f.db.library().find(doc.profileId, doc.id) != null) library.remove(doc.profileId, doc.id)
            }
        }
    }

    private suspend fun selectedTopics(library: LibraryRepository, doc: LibraryDocument,
                                       subject: TutorRef): List<TutorTopic> {
        val reader = library.openEpub(doc)
        return try {
            val entries = reader.authoredContents.take(2)
            assertEquals(2, entries.size)
            val rows = entries.mapIndexed { index, entry ->
                TutorTocSelection("Chapter $index", "Synthetic objective", reader.source.anchor(entry.target))
            }
            tutorTocTopics(subject.id, emptyList(), rows)
        } finally { reader.close() }
    }

    // Synthetic authenticated metadata replacement between preview and commit, not production relink.
    private suspend fun replaceEditionMetadata(f: VaultFixture, doc: LibraryDocument) {
        val changed = (if (doc.sha256.first() == '0') "1" else "0") + doc.sha256.drop(1)
        assertEquals(1, f.db.library().markRemoval(doc.profileId, doc.id))
        assertEquals(1, f.db.library().finishRemoval(doc.profileId, doc.id))
        f.db.library().insert(doc.copy(sha256 = changed))
        assertEquals(changed, f.db.library().find(doc.profileId, doc.id)?.sha256)
    }

    private suspend fun fingerprints(f: VaultFixture) = withContext(Dispatchers.IO) {
        f.db.learning().page(f.profile.toString(), LearningLimits.MAX_RECORDS).associate { row ->
            row.id to (row.revision to row.envelope.toList())
        }
    }

    @Test fun tutorRemainsExcludedUntilExamExpiryIsFinalized() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            var moment = ExamMoment(100_000, 200_000, 1)
            val access = LearningSession(LearningRepository(f.db, f.session, Dispatchers.IO),
                VaultLinkedNotes(f.db, f.session, f.repository, library(f)), token, examClock = ExamClock { moment })
            val question = access.question(QuestionDraft("Synthetic", QuestionType.SINGLE, "Synthetic prompt",
                QuestionChoices(listOf("A", "B"), setOf(0)), "Synthetic explanation")).questions.single()
            val subject = access.saveTutorSubject("Synthetic exam curriculum")
            val topic = access.saveTutorTopic(TutorTopic(subject.id, "Topic", 0,
                TutorTopicLinks(emptyList(), listOf(TutorObjective(UUID.randomUUID(), "Explain")),
                    listOf(question.ref()))))
            val exam = (access.startExam(null, ExamRules(1, 1, 0)) as ExamWorkspace.Active).view
            access.examAction(exam.id, exam.revision, ExamAction.Select(setOf(0)))
            rejects<IllegalArgumentException> { access.startTutorDiagnostic(topic) }
            moment = ExamMoment(moment.wall + ExamRules.MINUTE_MS, moment.elapsed + ExamRules.MINUTE_MS, moment.boot)
            val ready = access.examWorkspace() as ExamWorkspace.Ready
            assertEquals(exam.id, ready.submitted)
            assertEquals(ExamEnd.EXPIRED, (ready.snapshot.examHeaders().single().content as ExamHeader).end)
            assertEquals(setOf(0), (ready.snapshot.examItems(exam.id).single().content as ExamItem).selected)
            assertEquals(topic.id, (access.tutorWorkspace() as TutorWorkspace.Browse).topics.single().id)
            val diagnostic = access.startTutorDiagnostic(topic)
            assertTrue(diagnostic.correctChoices.isEmpty())
        }
    }

    @Test fun profileTransitionCancelsPendingTutorPublication() = runBlocking {
        VaultFixture().use { f ->
            f.initialize()
            withContext(Dispatchers.Main) { verifyTransition(f) }
        }
    }

    private suspend fun verifyTransition(f: VaultFixture) {
        val lifecycle = VaultLifecycle()
        lifecycle.foreground { VaultEligibility(f.active, true, true, false) }
        val learning = ProtectedNotesFactory(f.db, library(f), Dispatchers.IO).createLearning(lifecycle,
            ExamClock { ExamMoment(100_000, 200_000, 1) })
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var cleared = false
        var published = false
        assertTrue(learning.open(f.profile.toString()) { cleared = true })
        try {
            val seeded = CompletableDeferred<TutorRef>()
            learning.run({ saveTutorSubject("Synthetic pending curriculum") }, { seeded.complete(it) },
                { seeded.completeExceptionally(IllegalStateException(it.name)) })
            withTimeout(TIMEOUT_MS) { seeded.await() }
            learning.run({ val workspace = tutorWorkspace(); entered.complete(Unit); release.await(); workspace },
                { published = true }, { published = true })
            withTimeout(TIMEOUT_MS) { entered.await() }
            lifecycle.background()
            f.db.profiles().activate(f.other.toString())
            f.active = f.other
            release.complete(Unit)
            yield()
            assertTrue(cleared)
            assertFalse(published)
            assertFalse(learning.guarded { error("Expired lease") })
            lifecycle.foreground { VaultEligibility(f.active, true, true, false) }
            assertTrue(learning.open(f.other.toString()) {})
            val fresh = CompletableDeferred<TutorWorkspace>()
            learning.run({ tutorWorkspace() }, { fresh.complete(it) },
                { fresh.completeExceptionally(IllegalStateException(it.name)) })
            assertTrue((withTimeout(TIMEOUT_MS) { fresh.await() } as TutorWorkspace.Browse).subjects.isEmpty())
            assertFalse(published)
        } finally { release.complete(Unit); learning.close() }
    }

    private fun library(f: VaultFixture) = LibraryRepository(f.db,
        ApplicationProvider.getApplicationContext<Context>(), Dispatchers.IO)

    private companion object { const val TIMEOUT_MS = 30_000L }
}
