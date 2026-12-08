package org.vaachak.reader.study

import android.Manifest
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.EpubTarget
import org.vaachak.study.core.HybridAppearance
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.Profile
import org.vaachak.study.core.StudyDatabase

@RunWith(AndroidJUnit4::class)
class ProductionEpubContainmentTest {
    @Test fun productionClientRejectsSyntheticActiveContent() = runBlocking {
        withFixture("hybrid-links.epub", ::exercise)
    }

    @Test fun gracefulCloseFlushesLatestPosition() = runBlocking {
        withFixture("long.epub", ::exerciseGracefulClose)
    }

    @Test fun rendererTerminationRecoversAndResumeMeasured() = runBlocking {
        withFixture("long.epub") { repository, doc -> EpubRecoveryProbe(repository, doc).exercise() }
    }

    private suspend fun withFixture(name: String, action: suspend (LibraryRepository, LibraryDocument) -> Unit) {
        val registry = InstrumentationRegistry.getInstrumentation()
        val context = registry.targetContext
        check(context.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED)
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        val profile = UUID.randomUUID().toString()
        val repository = LibraryRepository(db, context, Dispatchers.IO)
        try {
            db.profiles().insert(Profile(profile, "Containment fixture", true))
            val doc = (repository.importStream(profile, name) {
                registry.context.assets.open("s024d/$name")
            } as ImportResult.Added).document
            try { action(repository, doc) } finally { repository.remove(profile, doc.id) }
        } finally { db.close() }
    }
    private suspend fun exercise(repository: LibraryRepository, doc: LibraryDocument) {
        val session = repository.openEpub(doc)
        try {
            val page = session.page(EpubTarget(1), HybridAppearance())
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                EpubContainmentProbe(scenario, page).exercise()
            }
            session.close()
            check(page.resource("GET", page.url, true) == null)
        } finally { session.close() }
    }

    private suspend fun exerciseGracefulClose(repository: LibraryRepository, doc: LibraryDocument) {
        val session = repository.openEpub(doc)
        try {
            withContext(Dispatchers.Main) {
                val reader = EpubReaderController(session, this)
                reader.initialize()
                reader.frame(checkNotNull(reader.page), TEST_PROGRESSION)
                check(!reader.saved && reader.closingTarget?.progression == TEST_PROGRESSION)
                check(finishEpubReader(reader, session))
            }
        } finally { session.close() }
        val reopened = repository.openEpub(doc)
        try {
            val saved = checkNotNull(reopened.state().target)
            check(saved.chapter == 0 && saved.progression > 0.0 && saved.progression < 1.0)
        } finally { reopened.close() }
    }

    private companion object { const val TEST_PROGRESSION = 0.75 }
}
