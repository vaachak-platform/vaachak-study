package org.vaachak.reader.study

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.StudyDatabase

/** Synthetic, temporary records in the dedicated debug app for full-shell visual qualification. */
internal class LibraryNativeFixture : AutoCloseable {
    private val registry = InstrumentationRegistry.getInstrumentation()
    private val db = StudyDatabase.open(registry.targetContext)
    private val repository = LibraryRepository(db, registry.targetContext, Dispatchers.IO)
    private val profile = runBlocking { db.profiles().observe().first().single { it.active } }
    private val entries = mutableListOf<LibraryDocument>()

    fun seed(): List<LibraryDocument> = runBlocking {
        for (file in listOf("text.pdf", "paper.pdf", "book.epub")) {
            val imported = repository.importStream(profile.id, file) {
                registry.context.assets.open("s02/$file")
            } as ImportResult.Added
            entries.add(imported.document)
        }
        entries.toList()
    }

    override fun close() {
        try {
            runBlocking {
                entries.forEach { document ->
                    if (db.library().find(profile.id, document.id) != null) repository.remove(profile.id, document.id)
                }
            }
        } finally {
            db.close()
        }
    }
}
