package org.vaachak.study.core.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.LibraryRepository

@RunWith(AndroidJUnit4::class)
class TutorPlanSourceNativeTest {
    @Test fun removedSourceCannotCommitPreviouslyAvailablePreview() = runBlocking {
        VaultFixture().use { fixture ->
            withLinkedReading(fixture) { access, library, document ->
                val preview = access.previewTutorPlan(30, "UTC")
                val reading = preview.choices.single { it.kind == TutorTaskKind.READING }
                val before = tutorInputDigest(access.snapshot())
                library.remove(document.profileId, document.id)
                assertEquals(before, tutorInputDigest(access.snapshot()))
                // Model a successful earlier reader probe, followed by a committed Library removal.
                // The stale availability set must not authorize a new accepted plan.
                rejects<IllegalArgumentException> {
                    access.repository.tutorWithPlanSources(access.token, emptySet()) { unavailable ->
                        acceptPlan(preview, listOf(reading), access.clock(), unavailable, false)
                    }
                }
                assertNull(access.tutorPlanWorkspace().current)
                assertEquals(before, tutorInputDigest(access.snapshot()))
            }
        }
    }

    @Test fun removedSourceBlocksPreviouslyAcceptedTask() = runBlocking {
        VaultFixture().use { fixture ->
            withLinkedReading(fixture) { access, library, document ->
                val preview = access.previewTutorPlan(30, "UTC")
                val reading = preview.choices.single { it.kind == TutorTaskKind.READING }
                val plan = access.acceptTutorPlan(preview, listOf(reading), false)
                val before = tutorInputDigest(access.snapshot())
                library.remove(document.profileId, document.id)
                assertEquals(before, tutorInputDigest(access.snapshot()))
                // Bypass only the earlier source probe, not the protected transaction.
                rejects<IllegalArgumentException> {
                    access.repository.tutorWithPlanSources(access.token, emptySet()) { unavailable ->
                        planTask(plan, 0, access.clock(), unavailable)
                    }
                }
                rejects<IllegalArgumentException> { access.launchTutorPlanTask(plan, 0) }
                val saved = checkNotNull(access.tutorPlanWorkspace().current)
                assertEquals(plan.id, saved.ref.id)
                assertEquals(plan.revision, saved.ref.revision)
                assertEquals(TutorTaskStatus.BLOCKED, saved.tasks.single().status)
                assertEquals(before, tutorInputDigest(access.snapshot()))
            }
        }
    }

    private suspend fun withLinkedReading(fixture: VaultFixture,
        action: suspend (LearningSession, LibraryRepository, LibraryDocument) -> Unit) {
        val access = tutorNativeSession(fixture, fixture.initialize())
        val library = LibraryRepository(
            fixture.db, ApplicationProvider.getApplicationContext<Context>(), Dispatchers.IO
        )
        val document = (library.importStream(fixture.profile.toString(), "synthetic.pdf") {
            InstrumentationRegistry.getInstrumentation().context.assets.open("s02/text.pdf")
        } as ImportResult.Added).document
        try {
            val anchor = library.openPdf(document.profileId, document.id).use { it.anchor(1) }
            val subject = access.saveTutorSubject("Synthetic source curriculum")
            val objective = TutorObjective(UUID.randomUUID(), "Synthetic objective")
            access.saveTutorTopic(TutorTopic(subject.id, "Linked reading", 0,
                TutorTopicLinks(emptyList(), listOf(objective), emptyList()), anchor))
            action(access, library, document)
        } finally {
            if (fixture.db.library().find(document.profileId, document.id) != null) {
                library.remove(document.profileId, document.id)
            }
        }
    }
}
