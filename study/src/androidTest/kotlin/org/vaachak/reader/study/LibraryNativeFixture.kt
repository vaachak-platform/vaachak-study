package org.vaachak.reader.study

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.StudyDatabase
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Synthetic, temporary records in the dedicated debug app for full-shell visual qualification. */
internal class LibraryNativeFixture : AutoCloseable {
    private val registry = InstrumentationRegistry.getInstrumentation()
    private val db = StudyDatabase.open(registry.targetContext)
    private var nextDate = LocalDate.parse("2026-12-06").atTime(LocalTime.NOON)
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val repository = LibraryRepository(db, registry.targetContext, Dispatchers.IO) { nextDate++ }
    private val profile = runBlocking { db.profiles().observe().first().single { it.active } }
    private val entries = mutableListOf<LibraryDocument>()

    fun seed(files: List<String> = listOf("text.pdf", "paper.pdf", "book.epub"),
        assetFolder: String = "s02"): List<LibraryDocument> = runBlocking {
        for (file in files) {
            val imported = repository.importStream(profile.id, file) {
                registry.context.assets.open("$assetFolder/$file")
            } as ImportResult.Added
            entries.add(imported.document)
        }
        entries.forEach { document ->
            check(db.library().find(profile.id, document.id) == document) { "Fixture date was not persisted" }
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
